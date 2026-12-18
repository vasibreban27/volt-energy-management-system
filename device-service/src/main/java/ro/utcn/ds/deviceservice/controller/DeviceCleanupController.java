package ro.utcn.ds.deviceservice.controller;

import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ro.utcn.ds.deviceservice.service.DeviceOwnershipService;

import java.util.UUID;

@Hidden
@RestController
@RequestMapping("/internal/users")
@RequiredArgsConstructor
public class DeviceCleanupController {
    private final DeviceOwnershipService ownership;

    @DeleteMapping("/{userId}/devices")
    @PreAuthorize("hasRole('SERVICE')")
    public ResponseEntity<Void> release(@PathVariable UUID userId) {
        ownership.releaseDeletedUser(userId);
        return ResponseEntity.noContent().build();
    }
}
