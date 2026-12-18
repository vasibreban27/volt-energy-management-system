package ro.utcn.ds.customersupport.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ro.utcn.ds.customersupport.domain.SupportMessage;
import ro.utcn.ds.customersupport.repository.SupportRepository;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
public class SupportService {
    private final RuleEngine rules;
    private final SupportRepository repository;
    private final Clock clock;
    private final int maxOpenQuestions;
    private final int maxAiQuestionsPerHour;

    public SupportService(RuleEngine rules, SupportRepository repository, Clock clock,
                          @Value("${app.support.max-open-questions:3}") int maxOpenQuestions,
                          @Value("${app.support.max-ai-questions-per-hour:20}") int maxAiQuestionsPerHour) {
        this.rules = rules;
        this.repository = repository;
        this.clock = clock;
        this.maxOpenQuestions = maxOpenQuestions;
        this.maxAiQuestionsPerHour = maxAiQuestionsPerHour;
    }

    public SupportMessage ask(UUID userId, String question) {
        String ruleAnswer = rules.match(question).map(RuleEngine.Rule::answer).orElse(null);
        if (ruleAnswer == null) requireAiBudget(userId);
        return repository.create(userId, question, ruleAnswer);
    }

    /**
     * Every question without a local rule becomes a paid provider call, so each user gets a small
     * number of open questions and an hourly budget. Rule answers are free and never limited.
     */
    private void requireAiBudget(UUID userId) {
        if (repository.countOpen(userId) >= maxOpenQuestions) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Wait for the answers to your previous questions before asking another one.");
        }
        if (repository.countAiQuestionsSince(userId, clock.instant().minus(Duration.ofHours(1))) >= maxAiQuestionsPerHour) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "The hourly limit for assistant questions has been reached.");
        }
    }

    public List<SupportMessage> history(UUID userId) {
        return repository.recent(userId);
    }
}
