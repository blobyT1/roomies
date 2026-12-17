package ch.zhaw.roomies.service;

import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.config.SuperAdminFilter;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class HouseholdAccessService {
    private final RoomiesEnvironment environment;
    private final MemberRepository members;

    public boolean isReal() {
        return "REAL".equals(environment.getMode());
    }

    public void checkMembership(String householdId) {
        if (isReal()) {
            requireMember(householdId);
        }
    }

    public Member requireMember(String householdId) {
        Member actingMember = actingMember();
        if (actingMember != null) {
            requireSameHousehold(actingMember, householdId);
            return actingMember;
        }
        return requireMember(subject(), householdId);
    }

    public Member requireAdmin(String householdId) {
        return requireAdmin(subject(), householdId);
    }

    public Member requireAdmin(String verifiedSubject, String householdId) {
        Member member = requireMember(verifiedSubject, householdId);
        if (member.getRole() != MemberRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return member;
    }

    public void requireActingMember(String householdId, String requestedMemberId) {
        Member current = requireMember(householdId);
        if (requestedMemberId == null || !requestedMemberId.equals(current.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    public Member memberById(String memberId) {
        if (memberId == null || memberId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member ID is required.");
        }
        return members.findById(memberId)
                .filter(member -> member.getHouseholdId() != null && !member.getHouseholdId().isBlank())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public void requireSameHousehold(Member member, String householdId) {
        if (householdId == null || !Objects.equals(householdId, member.getHouseholdId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    public List<String> householdIds() {
        Member actingMember = actingMember();
        if (actingMember != null) {
            return List.of(actingMember.getHouseholdId());
        }
        return members.findByAuth0UserId(subject()).stream().filter(Member::isActive).map(Member::getHouseholdId)
                .filter(id -> id != null && !id.isBlank()).distinct().toList();
    }

    private Member actingMember() {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (isReal() && request != null && request.getAttribute(SuperAdminFilter.ACTING_MEMBER_ATTRIBUTE,
                RequestAttributes.SCOPE_REQUEST) instanceof Member member) {
            return member;
        }
        return null;
    }

    public List<Member> authorizedMembers(String householdId) {
        if (householdId != null) {
            requireMember(householdId);
            return members.findByHouseholdId(householdId);
        }
        List<String> ids = householdIds();
        return ids.isEmpty() ? List.of() : members.findByHouseholdIdIn(ids);
    }

    private Member requireMember(String verifiedSubject, String householdId) {
        if (householdId == null || householdId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Household ID is required.");
        }
        return members.findByAuth0UserIdAndHouseholdId(verifiedSubject, householdId)
                .filter(Member::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    private String subject() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt
                && jwt.isAuthenticated() && jwt.getToken().getSubject() != null
                && !jwt.getToken().getSubject().isBlank()) {
            return jwt.getToken().getSubject();
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
}
