package ch.zhaw.roomies.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import ch.zhaw.roomies.model.Expense;

public interface ExpenseRepository extends MongoRepository<Expense, String> {
    List<Expense> findByCreatedByMemberIdIn(Collection<String> memberIds);

    List<Expense> findByCreatedByMemberId(String createdByMemberId);
}
