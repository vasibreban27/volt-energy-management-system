package ro.utcn.ds.authservice.service;

import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import ro.utcn.ds.authservice.exception.BusinessException;

/** Resolves Google identities and issues the same application sessions as local login. */
public interface GoogleAuthService {

    /**
     * Authenticates an existing Google identity or registers a new CLIENT profile.
     * The caller must supply an ID token already validated by Spring's OIDC provider.
     * Emails belonging to other accounts are never linked automatically.
     * @param idToken the verified Google ID token containing sub and profile claims
     * @return application JWT and refresh token for HttpOnly cookie delivery
     * @throws BusinessException if identity/profile validation fails, an account is
     *                           disabled, an email conflicts or user-service is unavailable
     */
    AuthService.Session login(OidcIdToken idToken);
}
