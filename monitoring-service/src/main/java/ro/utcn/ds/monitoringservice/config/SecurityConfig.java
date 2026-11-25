package ro.utcn.ds.monitoringservice.config;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import ro.utcn.ds.monitoringservice.security.SecuritySupport;
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, BearerTokenResolver resolver,
            JwtAuthenticationConverter converter, SecuritySupport support) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable) // read-only API; re-enable if mutating endpoints are added
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll()
                                          .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.bearerTokenResolver(resolver)
                                       .jwt(j -> j.jwtAuthenticationConverter(converter))
                                       .authenticationEntryPoint(support))
            .exceptionHandling(e -> e.authenticationEntryPoint(support)
                                     .accessDeniedHandler(support));
        return http.build();
    }
}
