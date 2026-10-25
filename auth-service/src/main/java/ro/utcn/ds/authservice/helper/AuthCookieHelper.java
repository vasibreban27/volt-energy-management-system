package ro.utcn.ds.authservice.helper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import ro.utcn.ds.authservice.service.AuthService;

import java.time.Duration;

@Component
public class AuthCookieHelper {

    @Value("${app.cookies.secure}")
    private boolean secure;

    @Value("${app.jwt.refresh-token-ttl}")
    private Duration refreshTokenTtl;

    @Value("${server.servlet.session.cookie.name:JSESSIONID}")
    private String oauthSessionCookieName;

    public HttpHeaders sessionHeaders(AuthService.Session session) {
        HttpHeaders headers = noStoreHeaders();
        headers.add(HttpHeaders.SET_COOKIE, cookie("access_token", session.accessToken(), "/", session.expiresIn()));
        headers.add(HttpHeaders.SET_COOKIE, cookie("refresh_token", session.refreshToken(),
                "/api/auth", refreshTokenTtl.toSeconds()));
        return headers;
    }

    public HttpHeaders clearedSessionHeaders() {
        HttpHeaders headers = noStoreHeaders();
        headers.add(HttpHeaders.SET_COOKIE, cookie("access_token", "", "/", 0));
        headers.add(HttpHeaders.SET_COOKIE, cookie("refresh_token", "", "/api/auth", 0));
        return headers;
    }

    public void clearOAuthSession(HttpServletRequest request, HttpServletResponse response) {
        var session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        String path = request.getContextPath().isEmpty() ? "/" : request.getContextPath();
        // Tomcat may have queued a renewed session cookie during session fixation protection.
        // Send only its deletion, preserving all unrelated cookies in the response.
        var retainedCookies = response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(header -> !header.startsWith(oauthSessionCookieName + "="))
                .toList();
        response.setHeader(HttpHeaders.SET_COOKIE, cookie(oauthSessionCookieName, "", path, 0));
        retainedCookies.forEach(header -> response.addHeader(HttpHeaders.SET_COOKIE, header));
    }

    private HttpHeaders noStoreHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl("no-store");
        return headers;
    }

    private String cookie(String name, String value, String path, long maxAge) {
        return ResponseCookie.from(name, value).httpOnly(true).secure(secure)
                .sameSite("Lax").path(path).maxAge(maxAge).build().toString();
    }
}
