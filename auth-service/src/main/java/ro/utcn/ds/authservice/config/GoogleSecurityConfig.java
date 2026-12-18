package ro.utcn.ds.authservice.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import ro.utcn.ds.authservice.security.GoogleAuthenticationHandler;
import ro.utcn.ds.authservice.security.GoogleAuthorizationRequestResolver;
import ro.utcn.ds.authservice.security.SecuritySupport;

/** Isolates the temporary OAuth handshake from the stateless application API. */
@Configuration(proxyBeanMethods = false)
@Profile("google")
@RequiredArgsConstructor
public class GoogleSecurityConfig {

    private final SecuritySupport securitySupport;
    private final GoogleAuthenticationHandler googleAuthenticationHandler;
    private final GoogleAuthorizationRequestResolver googleAuthorizationRequestResolver;

    @Bean
    @Order(1)
    public SecurityFilterChain googleSecurityFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/oauth2/authorization/google", "/login/oauth2/code/google")
                .cors(cors -> cors.configurationSource(securitySupport.corsConfigurationSource()))
                .csrf(csrf -> csrf.csrfTokenRepository(securitySupport.csrfTokenRepository())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .securityContext(context -> context.securityContextRepository(new NullSecurityContextRepository()))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(securitySupport)
                        .accessDeniedHandler(securitySupport))
                .oauth2Login(oauth -> oauth
                        .authorizationEndpoint(endpoint -> endpoint
                                .authorizationRequestResolver(googleAuthorizationRequestResolver))
                        .authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
                        .successHandler(googleAuthenticationHandler)
                        .failureHandler(googleAuthenticationHandler));
        return http.build();
    }
}
