package ro.utcn.ds.userservice.repository;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import ro.utcn.ds.userservice.domain.User;
import ro.utcn.ds.userservice.exception.BusinessException;

import java.util.Locale;

public final class UserSpecifications {
    private UserSpecifications() {}

    public static Specification<User> matching(String search) {
        String term = search.trim().toLowerCase(Locale.ROOT);
        if (term.length() > 100) {
            throw new BusinessException("Search must not exceed 100 characters.", HttpStatus.BAD_REQUEST);
        }
        String pattern = "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, builder) -> builder.or(
                builder.like(builder.lower(root.get("username")), pattern, '\\'),
                builder.like(builder.lower(root.get("email")), pattern, '\\'),
                builder.like(builder.lower(root.get("firstName")), pattern, '\\'),
                builder.like(builder.lower(root.get("lastName")), pattern, '\\'),
                builder.like(builder.lower(builder.concat(builder.concat(root.get("firstName"), " "), root.get("lastName"))), pattern, '\\')
        );
    }
}
