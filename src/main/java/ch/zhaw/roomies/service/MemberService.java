package ch.zhaw.roomies.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MemberService {
    private final MemberRepository memberRepository;
    private final HouseholdRepository householdRepository;
    private final HouseholdAccessService access;
    private final MemberEligibility eligibility;
    private final ChoreRepository chores;
    private final ChoreRotationService rotations;
    private final Clock choreRotationClock;

    public void deactivateMember(String id) {
        if (!eligibility.isReal()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        eligibility.execute(() -> {
            Member target = access.memberById(id);
            Member admin = access.requireAdmin(target.getHouseholdId());
            if (id.equals(admin.getId()) || target.getRole() != MemberRole.MEMBER) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
            if (!target.isActive()
                    || memberRepository.deactivateActiveMember(target.getId(), LocalDateTime.now(choreRotationClock)) == 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Member is already inactive.");
            }
            chores.reopenAssignedOneTimeChores(target.getHouseholdId(), target.getId());
            rotations.handleInactiveMember(target.getHouseholdId(), target.getId());
            return null;
        });
    }

    public Optional<Member> createMember(String name, String email, String householdId) {
        if (!householdRepository.existsById(householdId)) {
            return Optional.empty();
        }

        Member member = new Member(name, email, householdId);
        Member savedMember = memberRepository.save(member);
        return Optional.of(savedMember);
    }
}
