package ro.utcn.ds.authservice.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ro.utcn.ds.authservice.domain.RefreshToken;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository
        extends JpaRepository<RefreshToken, UUID> {

    /** Finds only the account ID, avoiding stale token state before acquiring its lock. */
    @Query("select token.account.id from RefreshToken token where token.tokenHash = :tokenHash")
    Optional<UUID> findAccountIdByTokenHash(@Param("tokenHash") String tokenHash);

    /** Revokes every active refresh token for an account inside a write transaction. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RefreshToken token set token.revokedAt = :revokedAt
            where token.account.id = :accountId and token.revokedAt is null
            """)
    int revokeAllByAccountId(@Param("accountId") UUID accountId,
                             @Param("revokedAt") Instant revokedAt);

    /**
     * Locks the token row until the caller's transaction completes.
     * Includes revoked and expired tokens so reuse can be detected.
     * Must be called inside a writable transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select token
            from RefreshToken token
            where token.tokenHash = :tokenHash
            """)
    Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    /**
     * Revokes all non-revoked tokens in a refresh-token family.
     * Must be called inside a writable transaction.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RefreshToken token
            set token.revokedAt = :revokedAt
            where token.familyId = :familyId
              and token.revokedAt is null
            """)
    int revokeFamily(
            @Param("familyId") UUID familyId,
            @Param("revokedAt") Instant revokedAt
    );
}
