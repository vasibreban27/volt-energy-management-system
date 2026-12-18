package ro.utcn.ds.authservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.utcn.ds.authservice.domain.AccountDeletion;
import ro.utcn.ds.authservice.domain.enums.DeletionStep;
import ro.utcn.ds.authservice.dto.response.AccountDeletionResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.repository.AccountDeletionRepository;
import ro.utcn.ds.authservice.repository.AuthAccountRepository;
import ro.utcn.ds.authservice.repository.RefreshTokenRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccountDeletionService {
    private final AccountDeletionRepository deletions;
    private final AuthAccountRepository accounts;
    private final RefreshTokenRepository refreshTokens;
    private final AccountLifecycle lifecycle;

    @Transactional
    public AccountDeletionResponse request(UUID userId) {
        lifecycle.lock(userId);
        Instant now = Instant.now();
        deletions.createIfAbsent(userId, now);
        AccountDeletion deletion = deletions.findByUserIdForUpdate(userId).orElseThrow();
        if (deletion.getStep() != DeletionStep.COMPLETED) {
            accounts.findByUserIdForUpdate(userId).ifPresent(account -> {
                account.setEnabled(false);
                accounts.saveAndFlush(account);
                refreshTokens.revokeAllByAccountId(account.getId(), now);
            });
        }
        return AccountDeletionResponse.from(deletion);
    }

    public AccountDeletionResponse get(UUID userId) {
        return deletions.findById(userId).map(AccountDeletionResponse::from)
                .orElseThrow(() -> new BusinessException("Deletion request not found.", HttpStatus.NOT_FOUND));
    }

    public List<AccountDeletionResponse> pending() {
        return deletions.findByStepNotOrderByCreatedAtAsc(DeletionStep.COMPLETED).stream()
                .map(AccountDeletionResponse::from).toList();
    }
}
