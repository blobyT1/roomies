package ch.zhaw.roomies.config;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

import jakarta.servlet.DispatcherType;

import org.springframework.beans.factory.ObjectProvider;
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
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import ch.zhaw.roomies.repository.MemberRepository;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, RoomiesEnvironment environment,
            ObjectProvider<MemberRepository> members) throws Exception {
        AuthorizationManager<RequestAuthorizationContext> verifiedUser = (authentication, context) ->
                new AuthorizationDecision(authentication.get() instanceof JwtAuthenticationToken jwt
                        && jwt.isAuthenticated() && environment.allowsSubject(jwt.getToken().getSubject()));
        AuthorizationManager<RequestAuthorizationContext> superAdmin = (authentication, context) ->
                new AuthorizationDecision(authentication.get() instanceof JwtAuthenticationToken jwt
                        && jwt.isAuthenticated() && environment.isSuperAdmin(jwt.getToken().getSubject()));

        http
                // API credentials are Bearer headers, not automatically submitted cookies.
                .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> {
                    // The original request has already passed authorization on error dispatch.
                    authorize.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    if ("REAL".equals(environment.getMode())) {
                        authorize.requestMatchers(
                                pathPattern(HttpMethod.GET, "/api/super-admin/households"),
                                pathPattern(HttpMethod.GET, "/api/super-admin/households/{id}/members"))
                                .access(superAdmin);
                        authorize.requestMatchers(
                                pathPattern(HttpMethod.POST, "/api/onboarding/households"),
                                pathPattern(HttpMethod.POST, "/api/onboarding/join"),
                                pathPattern(HttpMethod.GET, "/api/onboarding/memberships"),
                                pathPattern(HttpMethod.POST, "/api/onboarding/households/{id}/join-code/rotate"))
                                .access(verifiedUser);
                        authorize.requestMatchers(
                                pathPattern(HttpMethod.GET, "/api/households"),
                                pathPattern(HttpMethod.GET, "/api/households/{id}"),
                                pathPattern(HttpMethod.GET, "/api/households/{id}/weather"),
                                pathPattern(HttpMethod.GET, "/api/members"),
                                pathPattern(HttpMethod.GET, "/api/members/{id}"),
                                pathPattern(HttpMethod.GET, "/api/roomie-scores"),
                                pathPattern(HttpMethod.GET, "/api/roomie-scores/breakdown"),
                                pathPattern(HttpMethod.PUT, "/api/members/{id}/deactivate"),
                                pathPattern(HttpMethod.GET, "/api/chores"),
                                pathPattern(HttpMethod.GET, "/api/chores/paged"),
                                pathPattern(HttpMethod.POST, "/api/chores"),
                                pathPattern(HttpMethod.POST, "/api/ai/chores/suggest-title"),
                                pathPattern(HttpMethod.POST, "/api/ai/chat"),
                                pathPattern(HttpMethod.POST, "/api/ai/drafts"),
                                pathPattern(HttpMethod.GET, "/api/chores/{id}"),
                                pathPattern(HttpMethod.GET, "/api/chores/aggregation/status"),
                                pathPattern(HttpMethod.PUT, "/api/chores/{id}/assign"),
                                pathPattern(HttpMethod.PUT, "/api/chores/{id}/complete"),
                                pathPattern(HttpMethod.GET, "/api/chore-rotations"),
                                pathPattern(HttpMethod.POST, "/api/chore-rotations"),
                                pathPattern(HttpMethod.GET, "/api/shopping-items"),
                                pathPattern(HttpMethod.GET, "/api/shopping-items/paged"),
                                pathPattern(HttpMethod.POST, "/api/shopping-items"),
                                pathPattern(HttpMethod.GET, "/api/shopping-items/{id}"),
                                pathPattern(HttpMethod.PUT, "/api/shopping-items/{id}/buy"),
                                pathPattern(HttpMethod.GET, "/api/expenses"),
                                pathPattern(HttpMethod.GET, "/api/expenses/paged"),
                                pathPattern(HttpMethod.POST, "/api/expenses"),
                                pathPattern(HttpMethod.GET, "/api/expenses/{id}"),
                                pathPattern(HttpMethod.GET, "/api/expense-shares"),
                                pathPattern(HttpMethod.GET, "/api/expense-shares/{id}"),
                                pathPattern(HttpMethod.GET, "/api/expense-shares/aggregation/payments"),
                                pathPattern(HttpMethod.PUT, "/api/expense-shares/{id}/pay"))
                                .access(verifiedUser);
                        authorize.anyRequest().denyAll();
                    } else {
                        authorize.requestMatchers(pathPattern("/api/onboarding/**"), pathPattern("/api/super-admin/**"),
                                pathPattern(HttpMethod.PUT, "/api/members/{id}/deactivate")).denyAll();
                        authorize.anyRequest().access(verifiedUser);
                    }
                })
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(Customizer.withDefaults()))
                .addFilterAfter(new SuperAdminFilter(environment, members), AuthorizationFilter.class);
        return http.build();
    }
}
