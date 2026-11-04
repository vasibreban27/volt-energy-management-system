package ro.utcn.ds.authservice.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import ro.utcn.ds.authservice.dto.response.AuthResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.exception.ErrorMessages;
import ro.utcn.ds.authservice.helper.AuthCookieHelper;
import ro.utcn.ds.authservice.service.AuthService;
import ro.utcn.ds.authservice.service.GoogleAuthService;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/** Converts a verified Google login into application cookies and clears OAuth state. */
@Slf4j
@Component
@RequiredArgsConstructor
public class GoogleAuthenticationHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    private final GoogleAuthService googleAuthService;
    private final AuthCookieHelper authCookieHelper;
    private final SecuritySupport securitySupport;
    private final ObjectMapper objectMapper;
    private final OAuthFrontendRedirect frontendRedirect;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        AuthService.Session session;
        boolean webFlow = frontendRedirect.isWebFlow(request);
        try {
            if (!(authentication instanceof OAuth2AuthenticationToken oauth)
                    || !"google".equals(oauth.getAuthorizedClientRegistrationId())
                    || !(oauth.getPrincipal() instanceof OidcUser user)) {
                throw new BusinessException(ErrorMessages.GOOGLE_AUTHENTICATION_FAILED, HttpStatus.UNAUTHORIZED);
            }
            session = googleAuthService.login(user.getIdToken());
        } catch (BusinessException exception) {
            clearOAuthState(request, response);
            if (webFlow) frontendRedirect.failure(response, exception.getStatus(), exception.getMessage());
            else securitySupport.writeError(request, response, exception.getStatus(), exception.getMessage());
            return;
        } catch (RuntimeException exception) {
            // Provider exception messages may contain authorization codes or tokens.
            log.error("Google session creation failed: exception={}", exception.getClass().getSimpleName());
            clearOAuthState(request, response);
            if (webFlow) frontendRedirect.failure(response, HttpStatus.INTERNAL_SERVER_ERROR, ErrorMessages.INTERNAL_ERROR);
            else securitySupport.writeError(request, response, HttpStatus.INTERNAL_SERVER_ERROR, ErrorMessages.INTERNAL_ERROR);
            return;
        }
        clearOAuthState(request, response);
        authCookieHelper.sessionHeaders(session).forEach((name, values) ->
                values.forEach(value -> response.addHeader(name, value)));
        if (webFlow) {
            frontendRedirect.success(response);
            return;
        }
        response.setStatus(HttpStatus.OK.value());
        response.setContentType("application/json");
        objectMapper.writeValue(response.getOutputStream(), new AuthResponse(session.user(), session.expiresIn()));
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        boolean webFlow = frontendRedirect.isWebFlow(request);
        clearOAuthState(request, response);
        if (webFlow) frontendRedirect.failure(response, HttpStatus.UNAUTHORIZED, ErrorMessages.GOOGLE_AUTHENTICATION_FAILED);
        else securitySupport.writeError(request, response, HttpStatus.UNAUTHORIZED, ErrorMessages.GOOGLE_AUTHENTICATION_FAILED);
    }

    private void clearOAuthState(HttpServletRequest request, HttpServletResponse response) {
        authCookieHelper.clearOAuthSession(request, response);
        securitySupport.csrfTokenRepository().saveToken(null, request, response);
        SecurityContextHolder.clearContext();
    }
}
