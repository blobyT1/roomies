package ch.zhaw.roomies.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.mongodb.repository.Aggregation;
import org.springframework.data.mongodb.repository.MongoRepository;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.ChoreStatusAggregationDTO;

public interface ChoreRepository extends MongoRepository<Chore, String> {
    List<Chore> findByHouseholdIdIn(Collection<String> householdIds);

    List<Chore> findByHouseholdIdInAndStatus(Collection<String> householdIds, ChoreStatus status);

    List<Chore> findByHouseholdId(String householdId);

    List<Chore> findByAssignedMemberId(String assignedMemberId);

    List<Chore> findByStatus(ChoreStatus status);

    List<Chore> findByHouseholdIdAndStatus(String householdId, ChoreStatus status);

    @Aggregation(pipeline = {
            "{ '$match': { 'householdId': ?0 } }",
            "{ '$group': { '_id': '$status', 'count': { '$sum': 1 }, 'choreIds': { '$push': { '$toString': '$_id' } } } }"
    })
    List<ChoreStatusAggregationDTO> aggregateStatusByHouseholdId(String householdId);
}
