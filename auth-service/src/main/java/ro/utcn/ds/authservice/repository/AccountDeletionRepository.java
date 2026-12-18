package ro.utcn.ds.authservice.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ro.utcn.ds.authservice.domain.AccountDeletion;
import ro.utcn.ds.authservice.domain.enums.DeletionStep;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountDeletionRepository extends JpaRepository<AccountDeletion, UUID> {
    @Modifying
    @Query(value = """
            INSERT INTO account_deletions (user_id, step, attempts, next_attempt_at, created_at)
            VALUES (:id, 'DEVICES', 0, :now, :now) ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    void createIfAbsent(@Param("id") UUID id, @Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select deletion from AccountDeletion deletion where deletion.userId = :id")
    Optional<AccountDeletion> findByUserIdForUpdate(@Param("id") UUID id);

    // Each worker claims a different operation, including when multiple instances run.
    @Query(value = """
            SELECT * FROM account_deletions
            WHERE step <> 'COMPLETED' AND next_attempt_at <= :now
            ORDER BY next_attempt_at, created_at LIMIT 1 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<AccountDeletion> findNextDueForUpdate(@Param("now") Instant now);

    List<AccountDeletion> findByStepNotOrderByCreatedAtAsc(DeletionStep step);
}
