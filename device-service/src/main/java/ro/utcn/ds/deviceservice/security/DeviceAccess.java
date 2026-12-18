package ro.utcn.ds.deviceservice.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import ro.utcn.ds.deviceservice.domain.Device;
import ro.utcn.ds.deviceservice.exception.BusinessException;
import ro.utcn.ds.deviceservice.exception.ErrorMessages;

import java.util.UUID;

@Component
public class DeviceAccess {

    public UUID visibleUserId(UUID requestedUserId) {
        if (isAdmin()) return requestedUserId;
        UUID userId = currentUserId();
        if (requestedUserId != null && !requestedUserId.equals(userId)) {
            throw new AccessDeniedException("Cannot access another user's devices.");
        }
        return userId;
    }

    public void requireOwner(Device device) {
        if (!isAdmin() && !currentUserId().equals(device.getUserId())) {
            throw new BusinessException(ErrorMessages.DEVICE_NOT_FOUND, HttpStatus.NOT_FOUND);
        }
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
    }

    private UUID currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities().stream()
                .noneMatch(authority -> authority.getAuthority().equals("ROLE_CLIENT"))) {
            throw new AccessDeniedException("Client authentication is required.");
        }
        return UUID.fromString(authentication.getName());
    }
}
