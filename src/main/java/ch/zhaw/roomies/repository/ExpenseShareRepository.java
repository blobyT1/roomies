package ch.zhaw.roomies.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.mongodb.repository.Aggregation;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseSharePaymentAggregationDTO;
import ch.zhaw.roomies.model.ExpenseShareStatus;

public interface ExpenseShareRepository extends MongoRepository<ExpenseShare, String> {
    List<ExpenseShare> findByExpenseId(String expenseId);

    List<ExpenseShare> findByMemberId(String memberId);

    List<ExpenseShare> findByMemberIdAndStatus(String memberId, ExpenseShareStatus status);

    @Query("{ 'memberId': { '$in': ?0 }, 'status': 'PAID', 'paidAt': { '$gte': ?1, '$lt': ?2 } }")
    List<ExpenseShare> findPaidInPeriod(Collection<String> memberIds, LocalDateTime start, LocalDateTime end);

    List<ExpenseShare> findByExpenseIdAndMemberId(String expenseId, String memberId);

    List<ExpenseShare> findByExpenseIdInAndMemberIdIn(Collection<String> expenseIds, Collection<String> memberIds);

    boolean existsByExpenseIdAndMemberId(String expenseId, String memberId);

    @Aggregation(pipeline = {
            "{ '$match': { 'memberId': ?0, 'status': { '$in': ['OPEN', 'PAID'] } } }",
            "{ '$group': { '_id': '$status', 'count': { '$sum': 1 }, 'totalAmount': { '$sum': '$amountShare' } } }"
    })
    List<ExpenseSharePaymentAggregationDTO> aggregatePaymentsByMemberId(String memberId);

    @Aggregation(pipeline = {
            "{ '$match': { 'memberId': ?0, 'expenseId': { '$in': ?1 }, 'status': { '$in': ['OPEN', 'PAID'] } } }",
            "{ '$group': { '_id': '$status', 'count': { '$sum': 1 }, 'totalAmount': { '$sum': '$amountShare' } } }"
    })
    List<ExpenseSharePaymentAggregationDTO> aggregatePaymentsByMemberIdInExpenses(String memberId, Collection<String> expenseIds);
}
