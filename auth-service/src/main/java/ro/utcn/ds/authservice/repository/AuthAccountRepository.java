package ro.utcn.ds.authservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ro.utcn.ds.authservice.domain.AuthAccount;

import java.util.Optional;
import java.util.UUID;

public interface AuthAccountRepository extends JpaRepository<AuthAccount, UUID> {

    Optional<AuthAccount> findByUserId(UUID userId);

    Optional<AuthAccount> findByGoogleSubject(String googleSubject);

    boolean existsByUserId(UUID userId);

    /** Serializes session issuance, rotation and logout-all for a profile. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from AuthAccount account where account.userId = :userId")
    Optional<AuthAccount> findByUserIdForUpdate(@Param("userId") UUID userId);

    /** Locks an account before locking one of its refresh tokens. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from AuthAccount account where account.id = :id")
    Optional<AuthAccount> findByIdForUpdate(@Param("id") UUID id);
}
