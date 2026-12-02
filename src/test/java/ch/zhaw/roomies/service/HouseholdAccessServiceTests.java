package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.repository.MemberRepository;

@ExtendWith(MockitoExtension.class)
class HouseholdAccessServiceTests {
    private final String subject = "auth0|test-user";
    @Mock private MemberRepository members;
    private HouseholdAccessService access;

    @BeforeEach
    void setUp() {
        access = new HouseholdAccessService(new RoomiesEnvironment("REAL", "RoomiesReal", ""), members);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @EnumSource(MemberRole.class)
    void requireMemberReturnsActiveMembershipForEitherHouseholdRole(MemberRole role) {
        authenticate(subject);
        Member member = member("anna", "wg", role, MemberStatus.ACTIVE);
        when(members.findByAuth0UserIdAndHouseholdId(subject, "wg")).thenReturn(Optional.of(member));

        assertSame(member, access.requireMember("wg"));
    }

    @Test
    void requireMemberForbidsMissingMembershipInTheRequestedHousehold() {
        authenticate(subject);

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class, () -> access.requireMember("other-wg")).getStatusCode());
        verify(members).findByAuth0UserIdAndHouseholdId(subject, "other-wg");
    }

    @Test
    void requireMemberForbidsAnInactiveMembership() {
        authenticate(subject);
        Member inactive = member("anna", "wg", MemberRole.MEMBER, MemberStatus.INACTIVE);
        when(members.findByAuth0UserIdAndHouseholdId(subject, "wg")).thenReturn(Optional.of(inactive));

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class, () -> access.requireMember("wg")).getStatusCode());
    }

    @Test
    void requireAdminUsesTheRoleFromTheHouseholdMembership() {
        authenticate(subject);
        Member admin = member("anna", "wg", MemberRole.ADMIN, MemberStatus.ACTIVE);
        when(members.findByAuth0UserIdAndHouseholdId(subject, "wg")).thenReturn(Optional.of(admin));

        assertSame(admin, access.requireAdmin("wg"));
    }

    @Test
    void requireAdminRejectsMemberEvenWithAnAdminAuthorityInTheToken() {
        authenticate(subject, new SimpleGrantedAuthority("ROLE_ADMIN"));
        Member member = member("anna", "wg", MemberRole.MEMBER, MemberStatus.ACTIVE);
        when(members.findByAuth0UserIdAndHouseholdId(subject, "wg")).thenReturn(Optional.of(member));

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class, () -> access.requireAdmin("wg")).getStatusCode());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"luca", "member-in-other-household"})
    void requireActingMemberForbidsAnotherOrMissingMemberId(String actorId) {
        authenticate(subject);
        Member admin = member("anna", "wg", MemberRole.ADMIN, MemberStatus.ACTIVE);
        when(members.findByAuth0UserIdAndHouseholdId(subject, "wg")).thenReturn(Optional.of(admin));

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> access.requireActingMember("wg", actorId)).getStatusCode());
    }

    @Test
    void requireSameHouseholdForbidsAccessToAForeignMember() {
        Member foreign = member("luca", "other-wg", MemberRole.MEMBER, MemberStatus.ACTIVE);

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> access.requireSameHousehold(foreign, "wg")).getStatusCode());
    }

    @Test
    void authorizedMembersLoadsAllActiveHouseholdsAndKeepsTheirHistoricalMembersVisible() {
        authenticate(subject);
        Member first = member("anna", "wg", MemberRole.MEMBER, MemberStatus.ACTIVE);
        Member second = member("anna-second", "second-wg", MemberRole.ADMIN, MemberStatus.ACTIVE);
        Member oldMembership = member("anna-old", "old-wg", MemberRole.MEMBER, MemberStatus.INACTIVE);
        Member formerRoommate = member("luca", "wg", MemberRole.MEMBER, MemberStatus.INACTIVE);
        when(members.findByAuth0UserId(subject)).thenReturn(List.of(first, second, oldMembership));
        when(members.findByHouseholdIdIn(List.of("wg", "second-wg")))
                .thenReturn(List.of(first, second, formerRoommate));

        assertEquals(List.of(first, second, formerRoommate), access.authorizedMembers(null));
        verify(members, never()).findAll();
    }

    @Test
    void authorizedMembersWithoutActiveMembershipsReturnsEmpty() {
        authenticate(subject);
        Member oldMembership = member("anna-old", "old-wg", MemberRole.MEMBER, MemberStatus.INACTIVE);
        when(members.findByAuth0UserId(subject)).thenReturn(List.of(oldMembership));

        assertTrue(access.authorizedMembers(null).isEmpty());
        verify(members).findByAuth0UserId(subject);
        verifyNoMoreInteractions(members);
    }

    @Test
    void requireMemberWithoutAuthenticationIsUnauthorized() {
        assertEquals(HttpStatus.UNAUTHORIZED,
                assertThrows(ResponseStatusException.class, () -> access.requireMember("wg")).getStatusCode());
        verifyNoInteractions(members);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    void requireMemberWithMissingOrBlankJwtSubjectIsUnauthorized(String tokenSubject) {
        authenticate(tokenSubject);

        assertEquals(HttpStatus.UNAUTHORIZED,
                assertThrows(ResponseStatusException.class, () -> access.requireMember("wg")).getStatusCode());
        verifyNoInteractions(members);
    }

    @Test
    void demoCheckMembershipDoesNotLookUpAnAuth0LinkedMember() {
        var demo = new HouseholdAccessService(new RoomiesEnvironment("DEMO", "Roomies", "auth0|demo-owner"), members);

        assertDoesNotThrow(() -> demo.checkMembership("demo-wg"));
        verifyNoInteractions(members);
    }

    private void authenticate(String tokenSubject, SimpleGrantedAuthority... authorities) {
        var token = Jwt.withTokenValue("test-token").header("alg", "RS256").claim("scope", "roomies");
        if (tokenSubject != null) {
            token.subject(tokenSubject);
        }
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new JwtAuthenticationToken(token.build(), List.of(authorities)));
        SecurityContextHolder.setContext(context);
    }

    private Member member(String id, String householdId, MemberRole role, MemberStatus status) {
        Member member = Member.linkedToAuth0(id, id + "@example.org", householdId, subject, role);
        setField(member, "id", id);
        setField(member, "status", status);
        return member;
    }
}
