package ro.utcn.ds.monitoringservice.demo;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@Profile("messaging")
@RequiredArgsConstructor
@RequestMapping("/api/consumption/devices/{deviceId}/simulated-overconsumption")
public class OverconsumptionSimulationController {
    private final OverconsumptionSimulation simulation;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OverconsumptionSimulation.Result simulate(@PathVariable UUID deviceId, Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (!admin) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only administrators can simulate readings");
        return simulation.simulate(deviceId);
    }
}
