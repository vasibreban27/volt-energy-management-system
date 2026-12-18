package ro.utcn.ds.customersupport;

import ro.utcn.ds.customersupport.client.GeminiClient;
import ro.utcn.ds.customersupport.messaging.SupportPublisher;
import ro.utcn.ds.customersupport.repository.SupportRepository;
import ro.utcn.ds.customersupport.service.RuleEngine;
import ro.utcn.ds.customersupport.service.SupportWorker;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "SUPPORT_TEST_DB_URL", matches = ".+")
class SupportDatabaseIntegrationTest {
    private static JdbcTemplate jdbc;
    private static SupportRepository repository;

    @BeforeAll
    static void database() {
        var source = new DriverManagerDataSource(System.getenv("SUPPORT_TEST_DB_URL"),
                System.getenv("SUPPORT_TEST_DB_USER"), System.getenv("SUPPORT_TEST_DB_PASSWORD"));
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        jdbc = new JdbcTemplate(source);
        repository = new SupportRepository(jdbc);
    }

    @BeforeEach
    void clear() {
        jdbc.update("DELETE FROM support_messages");
    }

    @Test
    void ruleReplyIsImmediateAndHistoryIsPrivate() {
        UUID owner = UUID.randomUUID();
        var rule = new RuleEngine().match("Unde văd istoricul?").orElseThrow();
        var answer = repository.create(owner, "Unde văd istoricul?", rule.answer());
        assertEquals("ANSWERED", answer.status());
        assertEquals("RULE", answer.source());
        assertEquals(rule.answer(), answer.answer());
        assertEquals(1, repository.recent(owner).size());
        assertTrue(repository.recent(UUID.randomUUID()).isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM support_messages WHERE published_at IS NULL AND source <> 'RULE'", Integer.class));
    }

    @Test
    void aiRequestMovesThroughPendingOutboxAndPublication() throws Exception {
        UUID owner = UUID.randomUUID();
        var pending = repository.create(owner, "De ce variază tensiunea?", null);
        assertEquals("PENDING", pending.status());
        GeminiClient gemini = mock(GeminiClient.class);
        when(gemini.answer(pending.question())).thenReturn("Verifică alimentarea dispozitivului.");
        new SupportWorker(jdbc, gemini).processPending();
        var answered = repository.recent(owner).getFirst();
        assertEquals("ANSWERED", answered.status());
        assertEquals("AI", answered.source());
        assertEquals("Verifică alimentarea dispozitivului.", answered.answer());

        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        doAnswer(invocation -> {
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).convertAndSend(eq("support.events"), eq("support.reply"), anyString(), any(CorrelationData.class));
        new SupportPublisher(jdbc, rabbit, new JsonMapper()).publishPending();
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM support_messages WHERE published_at IS NOT NULL", Integer.class));
        verify(rabbit, times(1)).convertAndSend(eq("support.events"), eq("support.reply"), anyString(), any(CorrelationData.class));
    }

    @Test
    void workerServesTheOldestQuestionOfEachUserFirst() throws Exception {
        UUID busy = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        for (int i = 0; i < 6; i++) repository.create(busy, "Întrebarea " + i, null);
        repository.create(other, "Întrebarea altui client", null);
        GeminiClient gemini = mock(GeminiClient.class);
        when(gemini.answer(anyString())).thenReturn("Răspuns");
        new SupportWorker(jdbc, gemini).processPending();
        // One question per user per batch: the second user does not wait behind all six.
        verify(gemini).answer("Întrebarea altui client");
        verify(gemini).answer("Întrebarea 0");
        verify(gemini, times(2)).answer(anyString());
    }

    @Test
    void temporaryProviderFailureIsRetriedLaterInsteadOfStoredAsUnavailable() throws Exception {
        UUID owner = UUID.randomUUID();
        repository.create(owner, "Întrebare fără regulă", null);
        GeminiClient gemini = mock(GeminiClient.class);
        when(gemini.answer(anyString())).thenThrow(new GeminiClient.TemporaryFailure("HTTP 503", null));
        var worker = new SupportWorker(jdbc, gemini);
        worker.processPending();
        assertEquals("PENDING", repository.recent(owner).getFirst().status());
        // Make the retry due immediately, then exhaust the attempts.
        for (int attempt = 2; attempt <= 3; attempt++) {
            jdbc.update("UPDATE support_messages SET next_attempt_at = CURRENT_TIMESTAMP - interval '1 second'");
            worker.processPending();
        }
        var result = repository.recent(owner).getFirst();
        assertEquals("ANSWERED", result.status());
        assertEquals("UNAVAILABLE", result.source());
        verify(gemini, times(3)).answer(anyString());
    }

    @Test
    void openAndHourlyCountsOnlyIncludeAiQuestions() {
        UUID owner = UUID.randomUUID();
        repository.create(owner, "Unde văd istoricul?", "Din pagina Consum.");
        repository.create(owner, "Întrebare 1", null);
        repository.create(owner, "Întrebare 2", null);
        assertEquals(2, repository.countOpen(owner));
        assertEquals(2, repository.countAiQuestionsSince(owner, java.time.Instant.now().minusSeconds(3600)));
        assertEquals(0, repository.countOpen(UUID.randomUUID()));
    }

    @Test
    void unavailableProviderStillFinishesAndCanBeDelivered() {
        UUID owner = UUID.randomUUID();
        repository.create(owner, "Întrebare fără regulă", null);
        GeminiClient gemini = mock(GeminiClient.class);
        try { when(gemini.answer(anyString())).thenThrow(new IllegalStateException("quota")); }
        catch (Exception exception) { throw new RuntimeException(exception); }
        new SupportWorker(jdbc, gemini).processPending();
        var result = repository.recent(owner).getFirst();
        assertEquals("UNAVAILABLE", result.source());
        assertNotNull(result.answer());
        assertEquals("ANSWERED", result.status());
    }
}
