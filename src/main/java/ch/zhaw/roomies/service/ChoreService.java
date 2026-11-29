package ch.zhaw.roomies.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.ChoreStatusAggregationDTO;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChoreService {
    private final ChoreRepository choreRepository;
    private final HouseholdRepository householdRepository;
    private final MemberRepository memberRepository;
    private final ChoreRotationService choreRotationService;
    private final MemberEligibility eligibility;
    private final Clock choreRotationClock;

    public Optional<List<ChoreStatusAggregationDTO>> getStatusAggregation(String householdId) {
        if (householdId == null || householdId.isBlank()) {
            throw new IllegalArgumentException("HouseholdId is required.");
        }

        if (!householdRepository.existsById(householdId)) {
            return Optional.empty();
        }

        return Optional.of(choreRepository.aggregateStatusByHouseholdId(householdId));
    }

    public Optional<Chore> createChore(String title, Integer points, LocalDate deadline,
            String householdId, String notes) {
        if (title == null || title.isBlank() || !Chore.isAllowedPoints(points)
                || deadline == null || householdId == null || householdId.isBlank()) {
            throw new IllegalArgumentException("Title, deadline, householdId and points (1, 3, 5, 10 or 15) are required.");
        }

        if (!householdRepository.existsById(householdId)) {
            return Optional.empty();
        }

        Chore chore = new Chore(title, points, deadline, householdId);
        chore.setNotes(notes == null ? "" : notes);
        return Optional.of(choreRepository.save(chore));
    }

    public Optional<Chore> assignChore(String id, String memberId) {
        return eligibility.execute(() -> assign(id, memberId));
    }

    private Optional<Chore> assign(String id, String memberId) {
        if (memberId == null || memberId.isBlank()) {
            throw new IllegalArgumentException("MemberId is required.");
        }

        Optional<Chore> choreResult = choreRepository.findById(id);
        if (choreResult.isEmpty()) {
            return Optional.empty();
        }

        Optional<Member> memberResult = memberRepository.findById(memberId);
        if (memberResult.isEmpty()) {
            return Optional.empty();
        }

        Chore chore = choreResult.get();
        Member member = memberResult.get();
        if (chore.getStatus() != ChoreStatus.OPEN
                || !chore.getHouseholdId().equals(member.getHouseholdId())) {
            throw new IllegalArgumentException("Only open chores can be assigned to a member of the same household.");
        }

        if (eligibility.isReal() && chore.getRotationId() != null) {
            throw new IllegalArgumentException("Recurring chores are assigned by their rotation.");
        }
        eligibility.lockActive(member.getId());
        chore.setAssignedMemberId(memberId);
        chore.setStatus(ChoreStatus.ASSIGNED);
        return Optional.of(choreRepository.save(chore));
    }

    public Optional<Chore> completeChore(String id, String memberId) {
        return eligibility.execute(() -> complete(id, memberId));
    }

    private Optional<Chore> complete(String id, String memberId) {
        if (memberId == null || memberId.isBlank()) {
            throw new IllegalArgumentException("MemberId is required.");
        }

        Optional<Chore> choreResult = choreRepository.findById(id);
        if (choreResult.isEmpty()) {
            return Optional.empty();
        }

        Optional<Member> memberResult = memberRepository.findById(memberId);
        if (memberResult.isEmpty()) {
            return Optional.empty();
        }

        Chore chore = choreResult.get();
        Member member = memberResult.get();
        if (chore.getStatus() != ChoreStatus.ASSIGNED
                || !memberId.equals(chore.getAssignedMemberId())
                || !chore.getHouseholdId().equals(member.getHouseholdId())) {
            throw new IllegalArgumentException("Only the assigned member of the same household can complete an assigned chore.");
        }

        eligibility.lockActive(member.getId());
        if (chore.getRotationId() != null) {
            return Optional.of(choreRotationService.completeOccurrence(chore));
        }

        chore.setStatus(ChoreStatus.DONE);
        chore.setCompletedAt(LocalDateTime.now(choreRotationClock));
        return Optional.of(choreRepository.save(chore));
    }
}
