package ch.zhaw.roomies.config;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

import java.io.IOException;
import java.util.Collections;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class SuperAdminFilter extends OncePerRequestFilter {
    public static final String ACTING_MEMBER_HEADER = "X-Roomies-Acting-Member";
    public static final String ACTING_MEMBER_ATTRIBUTE = "ch.zhaw.roomies.superAdminMember";
    private static final Pattern MEMBER_ID = Pattern.compile("[A-Za-z0-9_-]{1,128}");
    private static final RequestMatcher DIRECTORY = pathPattern("/api/super-admin/**");
    private static final RequestMatcher ONBOARDING = pathPattern("/api/onboarding/**");
    private static final RequestMatcher MEMBERSHIPS = pathPattern(HttpMethod.GET, "/api/onboarding/memberships");
    private static final RequestMatcher DEACTIVATE = pathPattern(HttpMethod.PUT, "/api/members/{id}/deactivate");

    private final RoomiesEnvironment environment;
    private final ObjectProvider<MemberRepository> members;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String memberId = request.getHeader(ACTING_MEMBER_HEADER);
        boolean directory = DIRECTORY.matches(request);
        if (memberId == null && !directory) {
            chain.doFilter(request, response);
            return;
        }

        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt)
                || !jwt.isAuthenticated() || !environment.isSuperAdmin(jwt.getToken().getSubject())) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        Member actingMember = null;
        if (memberId != null) {
            if (directory || DEACTIVATE.matches(request) || (ONBOARDING.matches(request) && !MEMBERSHIPS.matches(request))) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            if (!MEMBER_ID.matcher(memberId).matches()
                    || Collections.list(request.getHeaders(ACTING_MEMBER_HEADER)).size() != 1) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST);
                return;
            }
            actingMember = members.getObject().findById(memberId).filter(Member::isActive)
                    .filter(member -> member.getHouseholdId() != null && !member.getHouseholdId().isBlank())
                    .orElse(null);
            if (actingMember == null) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            request.setAttribute(ACTING_MEMBER_ATTRIBUTE, actingMember);
        }

        int status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
        try {
            chain.doFilter(request, response);
            status = response.getStatus();
        } finally {
            log.info("Super-admin request subject={} memberId={} householdId={} method={} path={} status={}",
                    jwt.getToken().getSubject(), memberId,
                    actingMember == null ? null : safeLogValue(actingMember.getHouseholdId()),
                    request.getMethod(), safeLogValue(request.getRequestURI()), status);
            request.removeAttribute(ACTING_MEMBER_ATTRIBUTE);
        }
    }

    private static String safeLogValue(String value) {
        return value.replaceAll("[\\p{Cntrl}\\u2028\\u2029]", "_");
    }
}
