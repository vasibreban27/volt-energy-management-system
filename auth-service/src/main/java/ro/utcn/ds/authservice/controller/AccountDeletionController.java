package ro.utcn.ds.authservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import ro.utcn.ds.authservice.domain.enums.DeletionStep;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.response.AccountDeletionResponse;
import ro.utcn.ds.authservice.helper.AuthCookieHelper;
import ro.utcn.ds.authservice.service.AccountDeletionService;
import ro.utcn.ds.authservice.service.AuthService;
import ro.utcn.ds.authservice.exception.BusinessException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Account deletion")
@RequiredArgsConstructor
public class AccountDeletionController {
    private final AccountDeletionService deletions;
    private final AuthCookieHelper cookies;
    private final AuthService authService;

    @Operation(summary = "Request durable account deletion", description = "Returns 202 while cleanup is pending, or 200 if already completed. Repeated requests are safe.")
    @DeleteMapping("/users/{userId}")
    public ResponseEntity<AccountDeletionResponse> delete(@PathVariable UUID userId, Authentication authentication) {
        requireAdministrator(authentication);
        var deletion = deletions.request(userId);
        var response = ResponseEntity.status(deletion.step() == DeletionStep.COMPLETED ? HttpStatus.OK : HttpStatus.ACCEPTED)
                .cacheControl(CacheControl.noStore());
        if (userId.toString().equals(authentication.getName())) response.headers(cookies.clearedSessionHeaders());
        return response.body(deletion);
    }

    @Operation(summary = "Read account deletion progress")
    @GetMapping("/users/{userId}/deletion")
    public ResponseEntity<AccountDeletionResponse> status(@PathVariable UUID userId, Authentication authentication) {
        requireAdministrator(authentication);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(deletions.get(userId));
    }

    @Operation(summary = "List pending account deletions")
    @GetMapping("/user-deletions")
    public ResponseEntity<List<AccountDeletionResponse>> pending(Authentication authentication) {
        requireAdministrator(authentication);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(deletions.pending());
    }

    private void requireAdministrator(Authentication authentication) {
        if (authService.getCurrentUser(UUID.fromString(authentication.getName())).role() != Role.ADMIN) {
            throw new BusinessException("Administrator role required.", HttpStatus.FORBIDDEN);
        }
    }
}
