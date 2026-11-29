package ch.zhaw.roomies.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import ch.zhaw.roomies.model.ChoreRotation;

public interface ChoreRotationRepository extends MongoRepository<ChoreRotation, String> {
    List<ChoreRotation> findByHouseholdId(String householdId);

    @Query("{ 'householdId': ?0, 'orderedMemberIds': ?1, 'active': true }")
    List<ChoreRotation> findActivePlansForMember(String householdId, String memberId);

    List<ChoreRotation> findByActiveTrueAndNextDueDateLessThanEqual(LocalDate date);
}
