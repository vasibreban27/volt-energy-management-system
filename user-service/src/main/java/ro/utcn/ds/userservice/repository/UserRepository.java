package ro.utcn.ds.userservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ro.utcn.ds.userservice.domain.User;

import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
    boolean existsByUsernameAndIdNot(String username, UUID id);
    boolean existsByEmailAndIdNot(String email, UUID id);
}
