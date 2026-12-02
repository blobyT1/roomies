package ch.zhaw.roomies.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.Aggregation;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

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

    Page<Chore> findByHouseholdId(String householdId, Pageable pageable);

    Page<Chore> findByHouseholdIdAndStatus(String householdId, ChoreStatus status, Pageable pageable);

    Page<Chore> findByHouseholdIdAndAssignedMemberId(String householdId, String assignedMemberId, Pageable pageable);

    Page<Chore> findByHouseholdIdAndStatusAndAssignedMemberId(
            String householdId, ChoreStatus status, String assignedMemberId, Pageable pageable);

    @Query("{ 'householdId': ?0, 'status': 'DONE', 'completedAt': { '$gte': ?1, '$lt': ?2 } }")
    List<Chore> findCompletedInPeriod(String householdId, LocalDateTime start, LocalDateTime end);

    @Query("{ 'householdId': ?0, 'assignedMemberId': ?1, 'status': 'ASSIGNED', 'rotationId': null, 'completedAt': null }")
    @Update("{ '$set': { 'status': 'OPEN' }, '$unset': { 'assignedMemberId': '' } }")
    long reopenAssignedOneTimeChores(String householdId, String memberId);

    @Aggregation(pipeline = {
            "{ '$match': { 'householdId': ?0 } }",
            "{ '$group': { '_id': '$status', 'count': { '$sum': 1 }, 'choreIds': { '$push': { '$toString': '$_id' } } } }"
    })
    List<ChoreStatusAggregationDTO> aggregateStatusByHouseholdId(String householdId);
}
