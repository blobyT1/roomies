package ch.zhaw.roomies.repository;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;

public interface ChoreRepository extends MongoRepository<Chore, String> {
    List<Chore> findByHouseholdId(String householdId);

    List<Chore> findByAssignedMemberId(String assignedMemberId);

    List<Chore> findByStatus(ChoreStatus status);

    List<Chore> findByHouseholdIdAndStatus(String householdId, ChoreStatus status);
}
