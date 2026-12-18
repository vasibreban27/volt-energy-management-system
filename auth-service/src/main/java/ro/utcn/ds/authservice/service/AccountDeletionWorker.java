package ro.utcn.ds.authservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.account-deletion.worker-enabled", havingValue = "true", matchIfMissing = true)
public class AccountDeletionWorker {
    private final AccountDeletionProcessor processor;

    @Scheduled(fixedDelayString = "${app.account-deletion.poll-interval}")
    public void processPending() {
        try {
            for (int count = 0; count < 20; count++) {
                if (!processor.processNext()) return;
            }
        } catch (RuntimeException exception) {
            log.error("Account deletion worker failed: exception={}", exception.getClass().getSimpleName());
        }
    }
}
