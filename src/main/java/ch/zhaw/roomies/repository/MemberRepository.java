package ch.zhaw.roomies.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.core.annotation.Collation;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;

public interface MemberRepository extends MongoRepository<Member, String> {
    List<Member> findByHouseholdIdIn(Collection<String> householdIds);

    List<Member> findByHouseholdId(String householdId);

    List<Member> findByRole(MemberRole role);

    List<Member> findByHouseholdIdAndRole(String householdId, MemberRole role);

    @Collation("simple")
    List<Member> findByAuth0UserId(String auth0UserId);

    @Collation("simple")
    Optional<Member> findByAuth0UserIdAndHouseholdId(String auth0UserId, String householdId);

    @Query("{ '_id': ?0, 'role': 'MEMBER', 'status': { '$in': ['ACTIVE', null] } }")
    @Update("{ '$set': { 'status': 'INACTIVE', 'leftAt': ?1 } }")
    long deactivateActiveMember(String id, LocalDateTime leftAt);

    @Query("{ '_id': ?0, 'status': { '$in': ['ACTIVE', null] } }")
    @Update("{ '$inc': { 'membershipUseVersion': 1 } }")
    long touchActiveMember(String id);
}
