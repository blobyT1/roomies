package ch.zhaw.roomies.config;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, RoomiesEnvironment environment) throws Exception {
        AuthorizationManager<RequestAuthorizationContext> verifiedUser = (authentication, context) ->
                new AuthorizationDecision(authentication.get() instanceof JwtAuthenticationToken jwt
                        && jwt.isAuthenticated() && environment.allowsSubject(jwt.getToken().getSubject()));

        http
                // API credentials are Bearer headers, not automatically submitted cookies.
                .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> {
                    // The original request has already passed authorization on error dispatch.
                    authorize.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    if ("REAL".equals(environment.getMode())) {
                        authorize.requestMatchers(
                                pathPattern(HttpMethod.POST, "/api/onboarding/households"),
                                pathPattern(HttpMethod.POST, "/api/onboarding/join"),
                                pathPattern(HttpMethod.GET, "/api/onboarding/memberships"),
                                pathPattern(HttpMethod.POST, "/api/onboarding/households/{id}/join-code/rotate"))
                                .access(verifiedUser);
                        authorize.anyRequest().denyAll();
                    } else {
                        authorize.requestMatchers(pathPattern("/api/onboarding/**")).denyAll();
                        authorize.anyRequest().access(verifiedUser);
                    }
                })
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
