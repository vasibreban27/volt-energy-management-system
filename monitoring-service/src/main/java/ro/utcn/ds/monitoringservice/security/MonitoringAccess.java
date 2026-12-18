package ro.utcn.ds.monitoringservice.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import ro.utcn.ds.monitoringservice.domain.MonitoredDevice;

@Component
public class MonitoringAccess {
    public void requireCanRead(MonitoredDevice device) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required");
        }
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (!admin && (device.getUserId() == null
                || !device.getUserId().toString().equals(authentication.getName()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found");
        }
    }
}
