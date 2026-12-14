package ro.utcn.ds.customersupport;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/support/messages")
@RequiredArgsConstructor
public class SupportController {
    public record NewMessage(@NotBlank @Size(min = 2, max = 1000) String question) {}

    private final RuleEngine rules;
    private final SupportRepository repository;

    @PostMapping
    public ResponseEntity<SupportMessage> ask(@Valid @RequestBody NewMessage request, Authentication authentication) {
        UUID userId = UUID.fromString(authentication.getName());
        String question = request.question().trim();
        RuleEngine.Rule rule = rules.match(question).orElse(null);
        SupportMessage message = repository.create(userId, question, rule);
        return ResponseEntity.status(rule == null ? HttpStatus.ACCEPTED : HttpStatus.OK).body(message);
    }

    @GetMapping
    public List<SupportMessage> history(Authentication authentication) {
        return repository.recent(UUID.fromString(authentication.getName()));
    }
}
