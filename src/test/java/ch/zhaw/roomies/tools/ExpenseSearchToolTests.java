package ch.zhaw.roomies.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.convert.MongoConverter;

import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseShareStatus;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.ExpensePageService;
import ch.zhaw.roomies.service.ExpensePageService.ChatRow;
import ch.zhaw.roomies.tools.ExpenseSearchTool.View;

class ExpenseSearchToolTests {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final ExpenseSearchTool tool = new ExpenseSearchTool(new ExpensePageService(mongo, members),
            new HouseholdMemberLookup(members));

    @BeforeEach
    void configureHousehold() {
        var luca = member("luca", "Luca Huber", "wg");
        setField(luca, "status", MemberStatus.INACTIVE);
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("anna", "Anna", "wg"), luca,
                member("luca-foreign", "Luca Huber", "other-wg")));
    }

    @Test
    void ownDebtsUseTheVerifiedRecipientAndTotalEveryMatchingShareInCents() {
        // Twelve shares of CHF 1.01, ten shown. The two omitted rows still contribute to the total.
        fixture(new ChatRow("Putzmittel", "luca", "anna", "101", ExpenseShareStatus.OPEN,
                null, LocalDate.of(2026, 12, 20), null), 10, 12, "1212");

        var result = tool.searchExpenses(View.MY_DEBTS, null, null, null, "Luca", context("anna"));

        assertEquals("12.12", result.totalChf());
        assertEquals(12, result.count());
        assertEquals(10, result.matches().size());
        assertEquals("1.01", result.matches().getFirst().amountChf());
        assertTrue(result.truncated());
        var pipeline = pipeline();
        assertEquals(Set.of("anna", "luca"), Set.copyOf(creatorIds(pipeline)));
        assertEquals(List.of("anna"), recipientIds(pipeline));
        assertEquals(new Document("$match", new Document("shares.status", "OPEN")), pipeline.get(4));
        var facet = pipeline.getLast().get("$facet", Document.class);
        assertTrue(facet.getList("rows", Document.class).contains(new Document("$limit", 10)));
        var summary = facet.getList("summary", Document.class);
        assertEquals(2, summary.size());
        assertTrue(summary.getFirst().containsKey("$group"));
        assertFalse(summary.stream().anyMatch(stage -> stage.containsKey("$limit")));
        assertEquals(new Document("$multiply", List.of("$shares.amountShare", 100)),
                pipeline.get(5).get("$set", Document.class).get("scaledAmount"));
    }

    @Test
    void owedToMeUsesOnlyMyExpensesAndTheNamedDebtor() {
        fixture(new ChatRow("Strom", "anna", "luca", "2333", ExpenseShareStatus.OPEN,
                null, null, null), 1, 1, "2333");

        var result = tool.searchExpenses(View.OWED_TO_ME, "Luca", null, null, null, context("anna"));

        assertEquals("23.33", result.totalChf());
        assertEquals("Luca Huber", result.matches().getFirst().member());
        var pipeline = pipeline();
        assertEquals(List.of("anna"), creatorIds(pipeline));
        assertEquals(List.of("luca"), recipientIds(pipeline));
        assertEquals(new Document("$match", new Document("shares.status", "OPEN")), pipeline.get(4));
    }

    @Test
    void foreignRecipientOnAnAuthorizedExpenseIsExcludedByTheJoin() {
        var expense = new Expense("expense-1", "Internet", 30d, LocalDate.of(2026, 12, 1), null, "", "anna");
        var foreignShare = new ExpenseShare(expense.getId(), "luca-foreign", 20d);
        fixture(new ChatRow(expense.getTitle(), expense.getCreatedByMemberId(), "luca", "1000",
                ExpenseShareStatus.PAID, null, null, LocalDateTime.of(2026, 12, 11, 18, 0)), 1, 1, "1000");

        var result = tool.searchExpenses(View.SHARES, null, ExpenseShareStatus.PAID, null, null, context("anna"));

        assertEquals("10.00", result.totalChf());
        assertEquals("2026-12-11T18:00", result.matches().getFirst().paidAt());
        var pipeline = pipeline();
        assertEquals(Set.of("anna", "luca"), Set.copyOf(creatorIds(pipeline)));
        assertEquals(Set.of("anna", "luca"), Set.copyOf(recipientIds(pipeline)));
        assertFalse(recipientIds(pipeline).contains(foreignShare.getMemberId()));
        assertEquals("expenseId", pipeline.get(2).get("$lookup", Document.class).getString("foreignField"));
        assertEquals(new Document("$match", new Document("shares.status", "PAID")), pipeline.get(4));
    }

    @Test
    void recordedExpensesFilterByCreatorEvenForHistoricalMembers() {
        fixture(new ChatRow("Internet", "luca", null, "3200", null,
                LocalDate.of(2026, 12, 1), null, null), 1, 1, "3200");

        var result = tool.searchExpenses(View.EXPENSES, "Luca Huber", null, null, null, context("anna"));

        assertEquals("Luca Huber", result.matches().getFirst().recordedBy());
        assertEquals(List.of("luca"), creatorIds(pipeline()));
    }

    @Test
    void demoAsksForANameBeforeRunningAPersonalQuery() {
        assertEquals("DEMO_NAME_REQUIRED", tool.searchExpenses(View.MY_DEBTS, null, null, null, null,
                context(null)).clarification());
        verifyNoInteractions(mongo);

        fixture(null, 0, 0, "0");
        var result = tool.searchExpenses(View.MY_DEBTS, null, null, null, "Luca", context(null));

        assertEquals(List.of(), result.matches());
        assertEquals("0.00", result.totalChf());
        assertEquals(List.of("luca"), recipientIds(pipeline()));
    }

    private void fixture(ChatRow row, int shown, long count, String total) {
        when(mongo.getCollectionName(Expense.class)).thenReturn("expense");
        when(mongo.getCollectionName(ExpenseShare.class)).thenReturn("expenseShare");
        var document = new Document("title", row == null ? "" : row.title());
        if (row != null) {
            var converter = mock(MongoConverter.class);
            when(mongo.getConverter()).thenReturn(converter);
            when(converter.read(ChatRow.class, document)).thenReturn(row);
        }
        var raw = new Document("rows", Collections.nCopies(shown, document)).append("summary",
                count == 0 ? List.of() : List.of(new Document("count", count).append("total", total)));
        when(mongo.aggregate(any(Aggregation.class), eq("expense"), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(raw), new Document()));
    }

    private List<Document> pipeline() {
        var captor = ArgumentCaptor.forClass(Aggregation.class);
        verify(mongo).aggregate(captor.capture(), eq("expense"), eq(Document.class));
        return captor.getValue().toPipeline(Aggregation.DEFAULT_CONTEXT);
    }

    private static List<String> creatorIds(List<Document> pipeline) {
        return pipeline.getFirst().get("$match", Document.class).get("createdByMemberId", Document.class)
                .getList("$in", String.class);
    }

    private static List<String> recipientIds(List<Document> pipeline) {
        return pipeline.get(2).get("$lookup", Document.class).getList("pipeline", Document.class).getFirst()
                .get("$match", Document.class).get("memberId", Document.class).getList("$in", String.class);
    }

    private static ToolContext context(String viewerId) {
        return new ToolContext(Map.of(HouseholdMemberLookup.CONTEXT_KEY, new HouseholdMemberLookup.Access("wg", viewerId)));
    }

    private static Member member(String id, String name, String household) {
        var member = new Member(name, id + "@example.org", household);
        setField(member, "id", id);
        return member;
    }
}
