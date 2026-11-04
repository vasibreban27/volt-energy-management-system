package ro.utcn.ds.authservice.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class OAuthFrontendRedirectTest {
    @ParameterizedTest
    @ValueSource(strings = {"https://example.com/path", "https://example.com?next=evil", "https://example.com#evil", "https://user@example.com", "javascript:alert(1)", "//example.com"})
    void rejectsInvalidConfiguredOrigins(String url) {
        assertThatIllegalArgumentException().isThrownBy(() -> new OAuthFrontendRedirect(url));
    }

    @Test
    void browserCannotSupplyItsOwnRedirectDestination() {
        var redirect = new OAuthFrontendRedirect("http://localhost:5173/");
        var request = new MockHttpServletRequest();
        request.setParameter("redirect_uri", "https://attacker.example");
        request.setParameter("flow", "web");
        assertThat(redirect.isWebFlow(request)).isFalse();
        request.getSession().setAttribute(GoogleAuthorizationRequestResolver.WEB_FLOW, true);
        assertThat(redirect.isWebFlow(request)).isTrue();
        var response = new MockHttpServletResponse();
        redirect.success(response);
        assertThat(response.getStatus()).isEqualTo(303);
        assertThat(response.getHeader("Location")).isEqualTo("http://localhost:5173/auth/google/callback");
    }

    @Test
    void upstreamTimeoutHasItsOwnBrowserErrorCode() {
        var response = new MockHttpServletResponse();
        new OAuthFrontendRedirect("http://localhost:5173").failure(response,
                org.springframework.http.HttpStatus.GATEWAY_TIMEOUT,
                ro.utcn.ds.authservice.exception.ErrorMessages.USER_SERVICE_TIMEOUT);
        assertThat(response.getHeader("Location"))
                .isEqualTo("http://localhost:5173/auth/google/callback?error=service_timeout");
    }
}
