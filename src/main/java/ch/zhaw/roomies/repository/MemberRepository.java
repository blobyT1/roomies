package ch.zhaw.roomies.repository;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;

public interface MemberRepository extends MongoRepository<Member, String> {
    List<Member> findByHouseholdId(String householdId);

    List<Member> findByRole(MemberRole role);

    List<Member> findByHouseholdIdAndRole(String householdId, MemberRole role);
}
