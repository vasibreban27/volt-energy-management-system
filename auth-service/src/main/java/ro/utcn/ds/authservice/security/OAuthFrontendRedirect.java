package ro.utcn.ds.authservice.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import ro.utcn.ds.authservice.exception.ErrorMessages;

import java.net.URI;

/** Redirects browser OAuth responses only to the configured application origin. */
@Component
public class OAuthFrontendRedirect {
    private final String callbackUrl;

    public OAuthFrontendRedirect(@Value("${app.oauth2.frontend-base-url:http://localhost:5173}") String frontendBaseUrl) {
        URI uri = URI.create(frontendBaseUrl);
        if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                || uri.getHost() == null || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !(uri.getPath().isEmpty() || "/".equals(uri.getPath()))) {
            throw new IllegalArgumentException("app.oauth2.frontend-base-url must be an HTTP(S) origin");
        }
        callbackUrl = frontendBaseUrl.replaceAll("/+$", "") + "/auth/google/callback";
    }

    public boolean isWebFlow(HttpServletRequest request) {
        var session = request.getSession(false);
        return session != null && Boolean.TRUE.equals(session.getAttribute(GoogleAuthorizationRequestResolver.WEB_FLOW));
    }

    public void success(HttpServletResponse response) {
        redirect(response, callbackUrl);
    }

    public void failure(HttpServletResponse response, HttpStatus status, String message) {
        String error;
        if (status == HttpStatus.CONFLICT) error = "email_conflict";
        else if (status == HttpStatus.GATEWAY_TIMEOUT) error = "service_timeout";
        else if (status == HttpStatus.SERVICE_UNAVAILABLE) error = "service_unavailable";
        else if (ErrorMessages.GOOGLE_EMAIL_NOT_VERIFIED.equals(message)) error = "email_not_verified";
        else if (ErrorMessages.GOOGLE_PROFILE_INCOMPLETE.equals(message)) error = "profile_incomplete";
        else error = "authentication_failed";
        redirect(response, callbackUrl + "?error=" + error);
    }

    private void redirect(HttpServletResponse response, String location) {
        response.setStatus(HttpStatus.SEE_OTHER.value());
        response.setHeader("Location", location);
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
    }
}
