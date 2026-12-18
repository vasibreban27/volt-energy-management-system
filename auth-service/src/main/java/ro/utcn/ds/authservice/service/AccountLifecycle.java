package ro.utcn.ds.authservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.repository.AccountDeletionRepository;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class AccountLifecycle {
    private final JdbcTemplate jdbc;
    private final AccountDeletionRepository deletions;

    public void lock(UUID userId) {
        // Also serializes deletion with account creation when no account row exists yet.
        long key = userId.getMostSignificantBits() ^ userId.getLeastSignificantBits();
        jdbc.queryForObject("select pg_advisory_xact_lock(?)", (row, index) -> Boolean.TRUE, key);
    }

    public void requireCreatable(UUID userId) {
        lock(userId);
        if (deletions.existsById(userId)) {
            throw new BusinessException("Account deletion is in progress or already completed.", HttpStatus.CONFLICT);
        }
    }
}
