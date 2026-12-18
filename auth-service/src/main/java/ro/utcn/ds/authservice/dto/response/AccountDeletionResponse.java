package ro.utcn.ds.authservice.dto.response;

import ro.utcn.ds.authservice.domain.AccountDeletion;
import ro.utcn.ds.authservice.domain.enums.DeletionStep;

import java.time.Instant;
import java.util.UUID;

public record AccountDeletionResponse(UUID userId, DeletionStep step, int attempts,
                                      Instant nextAttemptAt, String lastError,
                                      Instant createdAt, Instant completedAt) {
    public static AccountDeletionResponse from(AccountDeletion deletion) {
        return new AccountDeletionResponse(deletion.getUserId(), deletion.getStep(), deletion.getAttempts(),
                deletion.getNextAttemptAt(), deletion.getLastError(), deletion.getCreatedAt(), deletion.getCompletedAt());
    }
}
