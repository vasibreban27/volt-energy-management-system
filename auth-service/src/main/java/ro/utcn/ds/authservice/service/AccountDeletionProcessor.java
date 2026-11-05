package ro.utcn.ds.authservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.utcn.ds.authservice.client.DeviceServiceClient;
import ro.utcn.ds.authservice.client.UserServiceClient;
import ro.utcn.ds.authservice.domain.AccountDeletion;
import ro.utcn.ds.authservice.domain.enums.DeletionStep;
import ro.utcn.ds.authservice.repository.AccountDeletionRepository;
import ro.utcn.ds.authservice.repository.AuthAccountRepository;

import java.time.Duration;
import java.time.Instant;

@Slf4j
@Service
public class AccountDeletionProcessor {
    private final AccountDeletionRepository deletions;
    private final AuthAccountRepository accounts;
    private final DeviceServiceClient devices;
    private final UserServiceClient users;
    private final Duration retryDelay;
    private final Duration maxRetryDelay;

    public AccountDeletionProcessor(AccountDeletionRepository deletions, AuthAccountRepository accounts,
                                     DeviceServiceClient devices, UserServiceClient users,
                                     @Value("${app.account-deletion.retry-delay}") Duration retryDelay,
                                     @Value("${app.account-deletion.max-retry-delay}") Duration maxRetryDelay) {
        if (retryDelay.isZero() || retryDelay.isNegative() || maxRetryDelay.compareTo(retryDelay) < 0) {
            throw new IllegalArgumentException("Invalid account deletion retry intervals.");
        }
        this.deletions = deletions;
        this.accounts = accounts;
        this.devices = devices;
        this.users = users;
        this.retryDelay = retryDelay;
        this.maxRetryDelay = maxRetryDelay;
    }

    @Transactional
    public boolean processNext() {
        AccountDeletion deletion = deletions.findNextDueForUpdate(Instant.now()).orElse(null);
        if (deletion == null) return false;
        deletion.setAttempts(deletion.getAttempts() + 1);
        try {
            execute(deletion);
            deletion.setLastError(null);
            deletion.setNextAttemptAt(null);
            deletion.setCompletedAt(Instant.now());
            log.info("Account deletion completed: userId={}", deletion.getUserId());
        } catch (RuntimeException exception) {
            long multiplier = 1L << Math.min(deletion.getAttempts() - 1, 10);
            Duration delay = retryDelay.multipliedBy(multiplier);
            if (delay.compareTo(maxRetryDelay) > 0) delay = maxRetryDelay;
            deletion.setNextAttemptAt(Instant.now().plus(delay));
            deletion.setLastError(deletion.getStep().name() + "_CLEANUP_FAILED");
            log.warn("Account deletion will retry: userId={}, step={}, exception={}",
                    deletion.getUserId(), deletion.getStep(), exception.getClass().getSimpleName());
        }
        return true;
    }

    private void execute(AccountDeletion deletion) {
        if (deletion.getStep() == DeletionStep.DEVICES) {
            devices.releaseDevices(deletion.getUserId());
            deletion.setStep(DeletionStep.PROFILE);
        }
        if (deletion.getStep() == DeletionStep.PROFILE) {
            users.deleteUser(deletion.getUserId());
            deletion.setStep(DeletionStep.CREDENTIALS);
        }
        if (deletion.getStep() == DeletionStep.CREDENTIALS) {
            accounts.findByUserIdForUpdate(deletion.getUserId()).ifPresent(accounts::delete);
            accounts.flush();
            deletion.setStep(DeletionStep.COMPLETED);
        }
    }
}
