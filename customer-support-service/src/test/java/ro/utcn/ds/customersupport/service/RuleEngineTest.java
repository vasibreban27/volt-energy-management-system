package ro.utcn.ds.customersupport.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class RuleEngineTest {
    private final RuleEngine rules = new RuleEngine();

    @Test
    void definesAtLeastTenDistinctRulesAndLeavesUnknownQuestionsForAi() {
        assertTrue(rules.rules().size() >= 10);
        assertEquals(rules.rules().size(), rules.rules().stream().map(RuleEngine.Rule::id).distinct().count());
        assertTrue(rules.match("De ce fluctuează tensiunea în rețeaua mea?").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
        "Am uitat parola, password", "Cum mă autentific?, login",
        "Cum îmi creez cont nou?, register", "Cum schimb profilul?, profile",
        "Cum adaug dispozitiv nou?, add_device", "Cum fac o asociere?, assign_device",
        "Unde văd dispozitivele mele?, my_devices", "Unde este istoricul?, consumption",
        "Care este pragul configurat?, threshold", "De ce nu primesc notificare?, alerts",
        "Cum mă deconectez?, logout"
    })
    void answersCommonQuestionsDirectly(String question, String ruleId) {
        assertEquals(ruleId, rules.match(question).orElseThrow().id());
        assertFalse(rules.match(question).orElseThrow().answer().isBlank());
    }
}
