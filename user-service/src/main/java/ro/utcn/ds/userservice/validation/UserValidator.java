package ro.utcn.ds.userservice.validation;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import ro.utcn.ds.userservice.exception.BusinessException;
import ro.utcn.ds.userservice.exception.ErrorMessages;
import ro.utcn.ds.userservice.repository.UserRepository;

import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class UserValidator {

    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "username",
            "firstName",
            "lastName",
            "email",
            "role"
    );

    private final UserRepository userRepository;

    public void validateUniqueness(String username, String email, UUID excludedUserId) {
        boolean usernameExists = excludedUserId == null
                ? userRepository.existsByUsernameIgnoreCase(username)
                : userRepository.existsByUsernameIgnoreCaseAndIdNot(username, excludedUserId);

        if (usernameExists) {
            throw new BusinessException(
                    ErrorMessages.USERNAME_ALREADY_EXISTS,
                    HttpStatus.CONFLICT
            );
        }

        boolean emailExists = excludedUserId == null
                ? userRepository.existsByEmailIgnoreCase(email)
                : userRepository.existsByEmailIgnoreCaseAndIdNot(email, excludedUserId);

        if (emailExists) {
            throw new BusinessException(
                    ErrorMessages.EMAIL_ALREADY_EXISTS,
                    HttpStatus.CONFLICT
            );
        }
    }

    public void validatePageable(Pageable pageable) {
        if (pageable == null
                || pageable.isUnpaged()
                || pageable.getPageSize() < 1
                || pageable.getPageSize() > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    ErrorMessages.INVALID_PAGE_SIZE,
                    HttpStatus.BAD_REQUEST
            );
        }

        for (Sort.Order order : pageable.getSort()) {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new BusinessException(
                        ErrorMessages.INVALID_SORT_FIELD.formatted(order.getProperty()),
                        HttpStatus.BAD_REQUEST
                );
            }
        }
    }
}