package ch.zhaw.roomies.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import ch.zhaw.roomies.model.ChoreRotation;

public interface ChoreRotationRepository extends MongoRepository<ChoreRotation, String> {
    List<ChoreRotation> findByHouseholdId(String householdId);

    List<ChoreRotation> findByActiveTrueAndNextDueDateLessThanEqual(LocalDate date);
}
