package ro.utcn.ds.customersupport.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ro.utcn.ds.customersupport.domain.SupportMessage;
import ro.utcn.ds.customersupport.repository.SupportRepository;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SupportService {
    private final RuleEngine rules;
    private final SupportRepository repository;

    public SupportMessage ask(UUID userId, String question) {
        String ruleAnswer = rules.match(question).map(RuleEngine.Rule::answer).orElse(null);
        return repository.create(userId, question, ruleAnswer);
    }

    public List<SupportMessage> history(UUID userId) {
        return repository.recent(userId);
    }
}
