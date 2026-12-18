package ro.utcn.ds.customersupport.controller;

import ro.utcn.ds.customersupport.repository.ChatStore;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/support/conversations")
@RequiredArgsConstructor
public class ChatController {
    private final ChatStore store;

    @GetMapping
    public List<ChatStore.Conversation> conversations(JwtAuthenticationToken authentication) {
        return store.conversations(UUID.fromString(authentication.getName()), admin(authentication));
    }

    @GetMapping("/{id}/messages")
    public List<ChatStore.Message> messages(@PathVariable UUID id, JwtAuthenticationToken authentication) {
        try {
            return store.messages(id, UUID.fromString(authentication.getName()), admin(authentication));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found");
        }
    }

    private boolean admin(JwtAuthenticationToken authentication) {
        return "ADMIN".equals(authentication.getToken().getClaimAsString("role"));
    }
}
