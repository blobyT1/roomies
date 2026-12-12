package ch.zhaw.roomies.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreRotation;
import ch.zhaw.roomies.model.ChoreRotationCreateDTO;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.ChoreRotationRepository;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChoreRotationService {
    private final ChoreRotationRepository rotationRepository;
    private final ChoreRepository choreRepository;
    private final HouseholdRepository householdRepository;
    private final MemberRepository memberRepository;
    private final MongoTemplate mongoTemplate;
    private final Clock choreRotationClock;
    private final MemberEligibility eligibility;

    public Optional<ChoreRotation> createRotation(ChoreRotationCreateDTO dto) {
        return eligibility.execute(() -> create(dto));
    }

    private Optional<ChoreRotation> create(ChoreRotationCreateDTO dto) {
        List<String> memberIds = dto.getMemberIds();
        if (dto.getTitle() == null || dto.getTitle().isBlank()
                || !Chore.isAllowedPoints(dto.getPoints())
                || dto.getHouseholdId() == null || dto.getHouseholdId().isBlank()
                || dto.getWeekday() == null || memberIds == null || memberIds.size() < 2
                || memberIds.stream().anyMatch(id -> id == null || id.isBlank())
                || new HashSet<>(memberIds).size() != memberIds.size()) {
            throw new IllegalArgumentException("Title, household, weekday, distinct members and points (1, 3, 5, 10 or 15) are required.");
        }

        if (!householdRepository.existsById(dto.getHouseholdId())) {
            return Optional.empty();
        }
        for (String memberId : memberIds) {
            Optional<Member> member = memberRepository.findById(memberId);
            if (member.isEmpty()) {
                return Optional.empty();
            }
            if (!dto.getHouseholdId().equals(member.get().getHouseholdId())) {
                throw new IllegalArgumentException("Every member must belong to the rotation's household.");
            }
            eligibility.lockActive(member.get().getId());
        }

        LocalDate firstDueDate = LocalDate.now(choreRotationClock)
                .with(TemporalAdjusters.nextOrSame(dto.getWeekday()));
        ChoreRotation rotation = new ChoreRotation(dto.getHouseholdId(), dto.getTitle(), dto.getPoints(),
                dto.getWeekday(), List.copyOf(memberIds), firstDueDate);
        rotation.setNotes(dto.getNotes() == null ? "" : dto.getNotes());
        rotation = rotationRepository.save(rotation);
        if (eligibility.isReal()) {
            processActiveRotation(rotation);
        } else {
            processRotation(rotation);
        }
        return rotationRepository.findById(rotation.getId());
    }

    public Optional<List<ChoreRotation>> getRotations(String householdId) {
        if (householdId == null || householdId.isBlank()) {
            throw new IllegalArgumentException("HouseholdId is required.");
        }
        if (!householdRepository.existsById(householdId)) {
            return Optional.empty();
        }
        return Optional.of(rotationRepository.findByHouseholdId(householdId));
    }

    public void processDueRotations() {
        for (ChoreRotation rotation : rotationRepository
                .findByActiveTrueAndNextDueDateLessThanEqual(LocalDate.now(choreRotationClock))) {
            try {
                if (eligibility.isReal()) {
                    eligibility.execute(() -> {
                        rotationRepository.findById(rotation.getId()).ifPresent(this::processActiveRotation);
                        return null;
                    });
                } else {
                    processRotation(rotation);
                }
            } catch (RuntimeException e) {
                // A broken plan must not prevent processing the other households.
                log.error("Could not process chore rotation {}. It will be retried on the next run.",
                        rotation.getId(), e);
            }
        }
    }

    private void processRotation(ChoreRotation rotation) {
        try {
            processActiveRotation(rotation);
        } catch (OptimisticLockingFailureException e) {
            log.debug("Chore rotation {} was already processed concurrently.", rotation.getId());
        }
    }

    private void processActiveRotation(ChoreRotation rotation) {
        if (!rotation.isActive()) {
            return;
        }
        if (rotation.getCurrentChoreId() != null) {
            Chore current = findOrInsertOccurrence(rotation);
            if (current == null || current.getStatus() != ChoreStatus.DONE) {
                return;
            }
            // Also repairs a crash after completing a chore but before advancing its plan.
            rotation = advanceRotation(rotation, current);
        }

        LocalDate today = LocalDate.now(choreRotationClock);
        if (!rotation.isActive() || rotation.getNextDueDate().isAfter(today)) {
            return;
        }
        // Skip missed weeks when no occurrence has been claimed yet.
        LocalDate dueDate = today.with(TemporalAdjusters.previousOrSame(rotation.getWeekday()));
        rotation.setNextDueDate(dueDate);
        rotation.setCurrentChoreId("rotation:" + rotation.getId() + ":" + dueDate);
        rotation = rotationRepository.save(rotation);
        Chore current = findOrInsertOccurrence(rotation);
        if (current != null && current.getStatus() == ChoreStatus.DONE) {
            advanceRotation(rotation, current);
        }
    }

    private Chore findOrInsertOccurrence(ChoreRotation rotation) {
        Optional<Chore> existing = choreRepository.findById(rotation.getCurrentChoreId());
        if (existing.isPresent()) {
            return existing.get();
        }
        if (eligibility.isReal()) {
            int index = eligibleIndex(rotation, rotation.getNextMemberIndex());
            if (index < 0) {
                rotation.pause();
                rotation.setCurrentChoreId(null);
                rotationRepository.save(rotation);
                return null;
            }
            eligibility.lockActive(rotation.getOrderedMemberIds().get(index));
            if (index != rotation.getNextMemberIndex()) {
                rotation.setNextMemberIndex(index);
                rotation = rotationRepository.save(rotation);
            }
        }
        Chore occurrence = new Chore(rotation.getCurrentChoreId(), rotation.getTitle(), rotation.getPoints(),
                rotation.getNextDueDate(), rotation.getNotes(), ChoreStatus.ASSIGNED, rotation.getHouseholdId(),
                rotation.getOrderedMemberIds().get(rotation.getNextMemberIndex()), null, rotation.getId());
        try {
            // MongoDB's unique _id prevents duplicates across processes and restarts.
            // Never save/upsert here: it could overwrite an already completed occurrence.
            return choreRepository.insert(occurrence);
        } catch (DuplicateKeyException e) {
            if (eligibility.isReal()) {
                throw e;
            }
            return choreRepository.findById(rotation.getCurrentChoreId()).orElseThrow(() -> e);
        }
    }

    public Chore completeOccurrence(Chore chore) {
        Query query = Query.query(Criteria.where(Chore::getId).is(chore.getId())
                .and(Chore::getStatus).is(ChoreStatus.ASSIGNED)
                .and(Chore::getAssignedMemberId).is(chore.getAssignedMemberId())
                .and(Chore::getRotationId).is(chore.getRotationId()));
        Update update = new Update().set(Chore::getStatus, ChoreStatus.DONE)
                .set(Chore::getCompletedAt, LocalDateTime.now(choreRotationClock));
        // Only one simultaneous completion may change ASSIGNED -> DONE or its timestamp.
        Chore completed = mongoTemplate.findAndModify(query, update,
                FindAndModifyOptions.options().returnNew(true), Chore.class);
        if (completed == null) {
            throw new IllegalArgumentException("Only an assigned chore can be completed once.");
        }
        rotationRepository.findById(completed.getRotationId()).ifPresent(rotation -> {
            if (eligibility.isReal()) {
                advanceRotation(rotation, completed);
                return;
            }
            try {
                advanceRotation(rotation, completed);
            } catch (OptimisticLockingFailureException e) {
                log.debug("Chore rotation {} was already advanced concurrently.", rotation.getId());
            }
        });
        return completed;
    }

    private ChoreRotation advanceRotation(ChoreRotation rotation, Chore completed) {
        if (!completed.getId().equals(rotation.getCurrentChoreId())) {
            return rotation;
        }
        int next = nextIndex(rotation, rotation.getNextMemberIndex());
        if (eligibility.isReal()) {
            next = eligibleIndex(rotation, next);
        }
        if (next < 0) {
            rotation.pause();
        } else {
            rotation.setNextMemberIndex(next);
        }
        rotation.setNextDueDate(nextDueDateAfterCompletion(rotation.getWeekday(), completed.getCompletedAt().toLocalDate()));
        rotation.setCurrentChoreId(null);
        return rotationRepository.save(rotation);
    }

    // Called inside the member deactivation transaction.
    public void handleInactiveMember(String householdId, String memberId) {
        for (ChoreRotation rotation : rotationRepository.findActivePlansForMember(householdId, memberId)) {
            Optional<Chore> current = rotation.getCurrentChoreId() == null ? Optional.empty()
                    : choreRepository.findById(rotation.getCurrentChoreId());
            if (current.filter(chore -> chore.getStatus() == ChoreStatus.ASSIGNED
                    && chore.getCompletedAt() == null && memberId.equals(chore.getAssignedMemberId())).isPresent()) {
                reassignCurrent(rotation, current.get(), memberId);
            } else {
                int next = eligibleIndex(rotation, rotation.getNextMemberIndex());
                if (next < 0) {
                    rotation.pause();
                    if (current.isEmpty()) {
                        rotation.setCurrentChoreId(null);
                    }
                } else if (current.isEmpty()) {
                    rotation.setNextMemberIndex(next);
                }
            }
            // Advance the version even if the pointer stays the same. Concurrent removals
            // from this plan must recheck eligibility after the first one commits.
            rotationRepository.save(rotation);
        }
    }

    private void reassignCurrent(ChoreRotation rotation, Chore chore, String inactiveId) {
        int previous = rotation.getOrderedMemberIds().indexOf(inactiveId);
        int index = eligibleIndex(rotation, previous < 0 ? rotation.getNextMemberIndex() : nextIndex(rotation, previous));
        Update update;
        if (index < 0) {
            rotation.pause();
            update = new Update().set(Chore::getStatus, ChoreStatus.OPEN).unset(Chore::getAssignedMemberId);
        } else {
            String memberId = rotation.getOrderedMemberIds().get(index);
            eligibility.lockActive(memberId);
            rotation.setNextMemberIndex(index);
            update = new Update().set(Chore::getAssignedMemberId, memberId);
        }
        Query assigned = Query.query(Criteria.where(Chore::getId).is(chore.getId())
                .and(Chore::getRotationId).is(rotation.getId()).and(Chore::getHouseholdId).is(rotation.getHouseholdId())
                .and(Chore::getStatus).is(ChoreStatus.ASSIGNED).and(Chore::getAssignedMemberId).is(inactiveId)
                .and(Chore::getCompletedAt).is(null));
        if (mongoTemplate.updateFirst(assigned, update, Chore.class).getMatchedCount() == 0) {
            throw new OptimisticLockingFailureException("The current rotation chore changed.");
        }
    }

    private int eligibleIndex(ChoreRotation rotation, int start) {
        List<String> ordered = rotation.getOrderedMemberIds();
        Set<String> active = memberRepository.findAllById(ordered).stream()
                .filter(member -> member.isActive() && rotation.getHouseholdId().equals(member.getHouseholdId()))
                .map(Member::getId).collect(Collectors.toSet());
        for (int offset = 0; offset < ordered.size(); offset++) {
            int index = (start + offset) % ordered.size();
            if (active.contains(ordered.get(index))) {
                return index;
            }
        }
        return -1;
    }

    private int nextIndex(ChoreRotation rotation, int index) {
        return (index + 1) % rotation.getOrderedMemberIds().size();
    }

    static LocalDate nextDueDateAfterCompletion(DayOfWeek weekday, LocalDate completionDate) {
        return completionDate.with(TemporalAdjusters.next(weekday));
    }
}
