package ch.zhaw.roomies.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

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

    public Optional<ChoreRotation> createRotation(ChoreRotationCreateDTO dto) {
        List<String> memberIds = dto.getMemberIds();
        if (dto.getTitle() == null || dto.getTitle().isBlank()
                || dto.getPoints() == null || dto.getPoints() <= 0
                || dto.getHouseholdId() == null || dto.getHouseholdId().isBlank()
                || dto.getWeekday() == null || memberIds == null || memberIds.size() < 2
                || memberIds.stream().anyMatch(id -> id == null || id.isBlank())
                || new HashSet<>(memberIds).size() != memberIds.size()) {
            throw new IllegalArgumentException("Title, positive points, household, weekday and distinct members are required.");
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
        }

        LocalDate firstDueDate = LocalDate.now(choreRotationClock)
                .with(TemporalAdjusters.nextOrSame(dto.getWeekday()));
        ChoreRotation rotation = new ChoreRotation(dto.getHouseholdId(), dto.getTitle(), dto.getPoints(),
                dto.getWeekday(), List.copyOf(memberIds), firstDueDate);
        rotation.setNotes(dto.getNotes() == null ? "" : dto.getNotes());
        rotation = rotationRepository.save(rotation);
        processRotation(rotation);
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
                processRotation(rotation);
            } catch (RuntimeException e) {
                // A broken plan must not prevent processing the other households.
                log.error("Could not process chore rotation {}. It will be retried on the next run.",
                        rotation.getId(), e);
            }
        }
    }

    private void processRotation(ChoreRotation rotation) {
        if (!rotation.isActive()) {
            return;
        }
        try {
            if (rotation.getCurrentChoreId() != null) {
                Chore current = findOrInsertOccurrence(rotation);
                if (current.getStatus() != ChoreStatus.DONE) {
                    return;
                }
                // Also repairs a crash after completing a chore but before advancing its plan.
                rotation = advanceRotation(rotation, current);
            }

            LocalDate today = LocalDate.now(choreRotationClock);
            if (rotation.getNextDueDate().isAfter(today)) {
                return;
            }

            // Skip missed weeks when no occurrence has been claimed yet.
            LocalDate dueDate = today.with(TemporalAdjusters.previousOrSame(rotation.getWeekday()));
            rotation.setNextDueDate(dueDate);
            rotation.setCurrentChoreId("rotation:" + rotation.getId() + ":" + dueDate);
            // Claim before inserting: a restart can finish this exact same occurrence.
            rotation = rotationRepository.save(rotation);
            Chore current = findOrInsertOccurrence(rotation);
            if (current.getStatus() == ChoreStatus.DONE) {
                advanceRotation(rotation, current);
            }
        } catch (OptimisticLockingFailureException e) {
            log.debug("Chore rotation {} was already processed concurrently.", rotation.getId());
        }
    }

    private Chore findOrInsertOccurrence(ChoreRotation rotation) {
        Optional<Chore> existing = choreRepository.findById(rotation.getCurrentChoreId());
        if (existing.isPresent()) {
            return existing.get();
        }
        Chore occurrence = new Chore(rotation.getCurrentChoreId(), rotation.getTitle(), rotation.getPoints(),
                rotation.getNextDueDate(), rotation.getNotes(), ChoreStatus.ASSIGNED, rotation.getHouseholdId(),
                rotation.getOrderedMemberIds().get(rotation.getNextMemberIndex()), null, rotation.getId());
        try {
            // MongoDB's unique _id prevents duplicates across processes and restarts.
            // Never save/upsert here: it could overwrite an already completed occurrence.
            return choreRepository.insert(occurrence);
        } catch (DuplicateKeyException e) {
            return choreRepository.findById(rotation.getCurrentChoreId()).orElseThrow(() -> e);
        }
    }

    public Chore completeOccurrence(Chore chore) {
        Query query = Query.query(Criteria.where("_id").is(chore.getId())
                .and("status").is(ChoreStatus.ASSIGNED)
                .and("assignedMemberId").is(chore.getAssignedMemberId())
                .and("rotationId").is(chore.getRotationId()));
        Update update = new Update().set("status", ChoreStatus.DONE)
                .set("completedAt", LocalDateTime.now(choreRotationClock));
        // Only one simultaneous completion may change ASSIGNED -> DONE or its timestamp.
        Chore completed = mongoTemplate.findAndModify(query, update,
                FindAndModifyOptions.options().returnNew(true), Chore.class);
        if (completed == null) {
            throw new IllegalArgumentException("Only an assigned chore can be completed once.");
        }
        rotationRepository.findById(completed.getRotationId()).ifPresent(rotation -> {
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
        rotation.setNextMemberIndex((rotation.getNextMemberIndex() + 1) % rotation.getOrderedMemberIds().size());
        rotation.setNextDueDate(nextDueDateAfterCompletion(rotation.getWeekday(), completed.getCompletedAt().toLocalDate()));
        rotation.setCurrentChoreId(null);
        return rotationRepository.save(rotation);
    }

    static LocalDate nextDueDateAfterCompletion(DayOfWeek weekday, LocalDate completionDate) {
        return completionDate.with(TemporalAdjusters.next(weekday));
    }
}
