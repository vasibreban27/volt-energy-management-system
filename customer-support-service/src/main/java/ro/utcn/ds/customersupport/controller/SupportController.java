package ro.utcn.ds.customersupport.controller;

import ro.utcn.ds.customersupport.domain.SupportMessage;
import ro.utcn.ds.customersupport.service.SupportService;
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
    public record NewMessage(@NotBlank @Size(min = 2, max = 1000) String question) {
        public NewMessage {
            if (question != null) {
                question = question.strip();
            }
        }
    }

    private final SupportService support;

    @PostMapping
    public ResponseEntity<SupportMessage> ask(@Valid @RequestBody NewMessage request, Authentication authentication) {
        UUID userId = UUID.fromString(authentication.getName());
        SupportMessage message = support.ask(userId, request.question());
        HttpStatus status = "PENDING".equals(message.status()) ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(message);
    }

    @GetMapping
    public List<SupportMessage> history(Authentication authentication) {
        return support.history(UUID.fromString(authentication.getName()));
    }
}
