package ro.utcn.ds.deviceservice.repository;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import ro.utcn.ds.deviceservice.domain.Device;
import ro.utcn.ds.deviceservice.exception.BusinessException;

import java.util.Locale;
import java.util.UUID;

public final class DeviceSpecifications {
    private DeviceSpecifications() {}

    public static Specification<Device> matching(UUID userId, String search) {
        String term = search.trim().toLowerCase(Locale.ROOT);
        if (term.length() > 100) {
            throw new BusinessException("Search must not exceed 100 characters.", HttpStatus.BAD_REQUEST);
        }
        String pattern = "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, builder) -> builder.and(
                userId == null ? builder.conjunction() : builder.equal(root.get("userId"), userId),
                builder.or(
                        builder.like(builder.lower(root.get("name")), pattern, '\\'),
                        builder.like(builder.lower(root.get("description")), pattern, '\\'),
                        builder.like(builder.lower(root.get("address")), pattern, '\\')
                )
        );
    }
}
