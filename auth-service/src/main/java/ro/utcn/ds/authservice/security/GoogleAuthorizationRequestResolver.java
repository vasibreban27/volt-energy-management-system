package ro.utcn.ds.authservice.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;

/** Saves the requested response mode inside the server-side OAuth state session. */
@Component
@Profile("google")
public class GoogleAuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver {
    public static final String WEB_FLOW = GoogleAuthorizationRequestResolver.class.getName() + ".WEB_FLOW";
    private final OAuth2AuthorizationRequestResolver delegate;

    public GoogleAuthorizationRequestResolver(ClientRegistrationRepository registrations) {
        delegate = new DefaultOAuth2AuthorizationRequestResolver(registrations, "/oauth2/authorization");
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return rememberMode(request, delegate.resolve(request));
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
        return rememberMode(request, delegate.resolve(request, registrationId));
    }

    private OAuth2AuthorizationRequest rememberMode(HttpServletRequest request, OAuth2AuthorizationRequest authorization) {
        if (authorization != null) {
            // A fixed marker selects the web UI. No caller-controlled redirect URL is accepted.
            request.getSession().setAttribute(WEB_FLOW, "web".equals(request.getParameter("flow")));
        }
        return authorization;
    }
}
