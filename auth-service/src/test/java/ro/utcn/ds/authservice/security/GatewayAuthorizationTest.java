package ro.utcn.ds.authservice.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.response.AuthUserResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.service.AuthService;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GatewayAuthorizationTest {

    private static final UUID USER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private AuthService authService;
    private GatewayAuthorization gateway;

    @BeforeEach
    void setup() {
        authService = mock(AuthService.class);
        gateway = new GatewayAuthorization(authService);
    }

    @ParameterizedTest
    @CsvSource({
            "CLIENT,GET,/api/users/me,true", "CLIENT,PUT,/api/users/me,true",
            "ADMIN,GET,/api/users/me,true", "ADMIN,PUT,/api/users/me,true",
            "CLIENT,DELETE,/api/users/me,false", "CLIENT,POST,/api/users/me,false",
            "CLIENT,GET,/api/devices,true", "CLIENT,POST,/api/devices,false",
            "CLIENT,GET,/api/consumption/daily?deviceId=10000000-0000-4000-8000-000000000001&date=2026-11-23,true",
            "CLIENT,GET,/api/consumption/alerts,true",
            "CLIENT,GET,/ws/alerts,true", "CLIENT,GET,/ws/support,true",
            "CLIENT,GET,/ws/chat,true", "ADMIN,GET,/ws/chat,true",
            "CLIENT,GET,/api/support/messages,true", "CLIENT,POST,/api/support/messages,true",
            "CLIENT,GET,/api/support/conversations,true",
            "CLIENT,GET,/api/support/conversations/10000000-0000-4000-8000-000000000001/messages,true",
            "CLIENT,DELETE,/api/support/messages,false", "CLIENT,POST,/ws/support,false",
            "CLIENT,POST,/api/consumption/daily,false",
            "CLIENT,GET,/api/devices/10000000-0000-4000-8000-000000000001,true",
            "CLIENT,PUT,/api/devices/10000000-0000-4000-8000-000000000001,true",
            "CLIENT,DELETE,/api/devices/10000000-0000-4000-8000-000000000001,false",
            "CLIENT,PUT,/api/devices/10000000-0000-4000-8000-000000000001/user,false",
            "CLIENT,DELETE,/api/devices/10000000-0000-4000-8000-000000000001/user,false",
            "CLIENT,GET,/api/users,false", "CLIENT,POST,/api/auth/admin/users,false",
            "CLIENT,GET,/api/users/10000000-0000-4000-8000-000000000001,true",
            "CLIENT,GET,/api/users/10000000-0000-4000-8000-000000000002,false",
            "CLIENT,PUT,/api/users/10000000-0000-4000-8000-000000000001,false",
            "ADMIN,GET,/api/users,true", "ADMIN,POST,/api/auth/admin/users,true",
            "ADMIN,GET,/api/consumption/daily?deviceId=10000000-0000-4000-8000-000000000001&date=2026-11-23,true",
            "ADMIN,POST,/api/consumption/daily,false",
            "ADMIN,POST,/api/devices,true",
            "ADMIN,DELETE,/api/devices/10000000-0000-4000-8000-000000000001,true",
            "ADMIN,PUT,/api/devices/10000000-0000-4000-8000-000000000001/user,true",
            "ADMIN,DELETE,/api/users/10000000-0000-4000-8000-000000000001,false",
            "ADMIN,DELETE,/api/auth/admin/users/10000000-0000-4000-8000-000000000001,true",
            "CLIENT,DELETE,/api/auth/admin/users/10000000-0000-4000-8000-000000000001,false",
            "ADMIN,GET,/api/auth/admin/user-deletions,true",
            "CLIENT,GET,/api/auth/admin/user-deletions,false",
            "ADMIN,GET,/api/auth/admin/users/10000000-0000-4000-8000-000000000001/deletion,true",
            "ADMIN,GET,/api/users/by-email?email=x,false", "ADMIN,GET,/api/auth/authorize,false",
            "ADMIN,POST,/api/consumption/devices/10000000-0000-4000-8000-000000000001/simulated-overconsumption,true",
            "CLIENT,POST,/api/consumption/devices/10000000-0000-4000-8000-000000000001/simulated-overconsumption,false",
            "ADMIN,GET,/api/consumption/devices/10000000-0000-4000-8000-000000000001/simulated-overconsumption,false",
            "ADMIN,POST,/api/consumption/devices/not-a-uuid/simulated-overconsumption,false",
            "ADMIN,PATCH,/api/users,false", "ADMIN,GET,/api/unknown,false"
    })
    void enforcesRouteAndRoleRules(Role role, String method, String path, boolean allowed) {
        when(authService.getCurrentUser(USER)).thenReturn(new AuthUserResponse(USER, "user", "Test", "User", "u@example.ro", role));
        var authentication = new UsernamePasswordAuthenticationToken(USER.toString(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name())));
        if (allowed) {
            assertThatCode(() -> gateway.authorize(method, path, authentication)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> gateway.authorize(method, path, authentication))
                    .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getStatus().value()).isEqualTo(403));
        }
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/auth/csrf", "POST,/api/auth/login", "POST,/api/auth/register",
            "POST,/api/auth/refresh", "POST,/api/auth/logout", "OPTIONS,/api/devices"})
    void publicRequestsDoNotRequireAnAccessToken(String method, String path) {
        assertThatCode(() -> gateway.authorize(method, path, null)).doesNotThrowAnyException();
        verifyNoInteractions(authService);
    }

    @ParameterizedTest
    @CsvSource({"ADMIN,CLIENT", "CLIENT,ADMIN"})
    void rejectsTokensWhoseRoleNoLongerMatchesTheAccount(Role tokenRole, Role currentRole) {
        when(authService.getCurrentUser(USER)).thenReturn(new AuthUserResponse(USER, "user", "Test", "User", "u@example.ro", currentRole));
        var authentication = new UsernamePasswordAuthenticationToken(USER.toString(), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + tokenRole.name())));
        assertThatThrownBy(() -> gateway.authorize("PUT", "/api/devices/10000000-0000-4000-8000-000000000001", authentication))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getStatus().value()).isEqualTo(401));
    }

    @Test
    void missingAuthenticationAndAmbiguousPathsFailClosed() {
        assertThatThrownBy(() -> gateway.authorize("GET", "/api/devices", null))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getStatus().value()).isEqualTo(401));
        for (String path : List.of("https://evil.test/api/users", "//evil.test/api/users", "/api/devices/../users", "/api/%75sers")) {
            assertThatThrownBy(() -> gateway.authorize("GET", path, null))
                    .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getStatus().value()).isEqualTo(400));
        }
    }
}
