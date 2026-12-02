package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.util.List;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;

import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.ExpensePageService.Filter;
import ch.zhaw.roomies.service.ExpensePageService.Totals;

@ExtendWith(MockitoExtension.class)
class ExpensePageServiceTests {
    @Mock private MongoTemplate mongo;
    @Mock private MemberRepository members;
    @InjectMocks private ExpensePageService service;

    @Test
    void databaseCountsFilteredExpensesAndComputesUnfilteredTotalsEvenOutsideTheLastPage() {
        Member anna = new Member("Anna", "anna@example.org", "wg");
        setField(anna, "id", "anna");
        Member luca = new Member("Luca", "luca@example.org", "wg");
        setField(luca, "id", "luca");
        when(members.findByHouseholdId("wg")).thenReturn(List.of(anna, luca));
        when(mongo.getCollectionName(Expense.class)).thenReturn("expense");
        when(mongo.getCollectionName(ExpenseShare.class)).thenReturn("expenseShare");
        Document result = new Document("content", List.of())
                .append("count", List.of(new Document("total", 6)))
                .append("totals", List.of(
                        totalsRow("anna", "OPEN", "650"),
                        totalsRow("luca", "OPEN", "1150"),
                        totalsRow("luca", "PAID", "3000")));
        when(mongo.aggregate(any(Aggregation.class), eq("expense"), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(result), new Document()));

        var response = service.findPage("wg", "anna", Filter.MY_DEBTS, PageRequest.of(2, 5));

        assertEquals(List.of(), response.page().getContent());
        assertEquals(6L, response.page().getTotalElements());
        assertEquals(2, response.page().getTotalPages());
        assertEquals(new Totals("1800", "3000"), response.householdTotals());
        assertEquals(new Totals("650", "0"), response.memberTotals());

        ArgumentCaptor<Aggregation> query = ArgumentCaptor.forClass(Aggregation.class);
        verify(mongo).aggregate(query.capture(), eq("expense"), eq(Document.class));
        var pipeline = query.getValue().toPipeline(Aggregation.DEFAULT_CONTEXT);
        var householdIds = new Document("$in", List.of("anna", "luca"));
        assertEquals(new Document("$match", new Document("createdByMemberId", householdIds)), pipeline.getFirst());
        var lookup = pipeline.get(2).get("$lookup", Document.class);
        assertEquals("expenseId", lookup.getString("foreignField"));
        assertEquals(new Document("$match", new Document("memberId", householdIds)),
                lookup.getList("pipeline", Document.class).getFirst());
        var facets = pipeline.getLast().get("$facet", Document.class);
        Document filter = new Document("$match", new Document("shares", new Document("$elemMatch",
                new Document("status", "OPEN").append("memberId", "anna"))));
        assertEquals(List.of(filter, new Document("$sort", new Document("date", -1).append("_id", 1)),
                new Document("$skip", 10L), new Document("$limit", 5)),
                facets.getList("content", Document.class));
        assertEquals(List.of(filter, new Document("$count", "total")), facets.getList("count", Document.class));
        assertEquals(new Document("$unwind", "$shares"), facets.getList("totals", Document.class).getFirst());
    }

    private Document totalsRow(String memberId, String status, String cents) {
        return new Document("_id", new Document("memberId", memberId).append("status", status)).append("cents", cents);
    }
}
