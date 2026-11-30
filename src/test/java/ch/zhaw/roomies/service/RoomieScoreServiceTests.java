package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mongodb.client.result.UpdateResult;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.*;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Category;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Entry;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Reason;
import ch.zhaw.roomies.repository.*;

class RoomieScoreServiceTests {
    private static final Clock DECEMBER_IN_ZURICH = Clock.fixed(Instant.parse("2026-11-30T23:00:00Z"),
            ZoneId.of("Europe/Zurich"));
    private static final LocalDateTime NOVEMBER = LocalDateTime.parse("2026-11-01T00:00:00");
    private static final LocalDateTime DECEMBER = NOVEMBER.plusMonths(1);
    private static final LocalDate DEADLINE = LocalDate.of(2026, 11, 20);

    private final MemberRepository members = mock(MemberRepository.class);
    private final ChoreRepository chores = mock(ChoreRepository.class);
    private final ShoppingItemRepository items = mock(ShoppingItemRepository.class);
    private final ExpenseShareRepository shares = mock(ExpenseShareRepository.class);
    private final ExpenseRepository expenses = mock(ExpenseRepository.class);
    private final RoomieScoreRepository scores = mock(RoomieScoreRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final IndexOperations index = mock(IndexOperations.class);
    private final RoomieScoreService service = new RoomieScoreService(members, chores, items, shares, expenses,
            scores, mongo, DECEMBER_IN_ZURICH);
    private final Map<Document, Document> summaries = new HashMap<>();

    @BeforeEach
    void captureUpserts() {
        when(mongo.indexOps(RoomieScore.class)).thenReturn(index);
        when(mongo.upsert(any(Query.class), any(Update.class), eq(RoomieScore.class))).thenAnswer(call -> {
            Document key = call.<Query>getArgument(0).getQueryObject();
            Document totals = call.<Update>getArgument(1).getUpdateObject().get("$set", Document.class);
            summaries.put(key, totals);
            return UpdateResult.acknowledged(1, 1L, null);
        });
    }

    @Test
    void aggregatesEachActivityOnItsOwnDateWithHouseholdAttributionAndHistoricalPoints() {
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("anna", "Anna", true), member("luca", "Luca", false)));
        when(chores.findCompletedInPeriod("wg", NOVEMBER, DECEMBER)).thenReturn(List.of(
                chore("regular", 2, "anna", DEADLINE, "2026-11-20T23:59:00", null),
                chore("rotation:plan:2026-11-15", 5, "luca", DEADLINE.minusDays(5), "2026-11-18T09:00:00", "plan"),
                chore("late", 3, "anna", LocalDate.of(2026, 10, 31), "2026-11-01T00:00:00", null),
                chore("foreign", 15, "outsider", DEADLINE, "2026-11-20T10:00:00", null),
                chore("unassigned", 15, null, DEADLINE, "2026-11-20T10:00:00", null)));
        when(items.findBoughtInPeriod("wg", NOVEMBER, DECEMBER)).thenReturn(List.of(
                item("anna", 3), item(null, 5), item("luca", null), item("outsider", 5)));
        var onTimePayment = paid("expense", "anna", "2026-11-20T23:59:00");
        var noDeadlinePayment = paid("withoutDeadline", "anna", "2026-11-20T00:00:00");
        var foreignPayment = paid("foreign", "anna", "2026-11-18T00:00:00");
        when(shares.findPaidInPeriod(Set.of("anna", "luca"), NOVEMBER, DECEMBER)).thenReturn(List.of(
                onTimePayment, paid("expense", "luca", "2026-11-21T00:00:00"), noDeadlinePayment, foreignPayment));
        when(shares.findPaidInPeriod(Set.of("anna"), NOVEMBER, DECEMBER))
                .thenReturn(List.of(onTimePayment, noDeadlinePayment, foreignPayment));
        when(expenses.findAllById(List.of("expense", "withoutDeadline", "foreign"))).thenReturn(List.of(
                expense("expense", "luca", DEADLINE), expense("withoutDeadline", "anna", null),
                expense("foreign", "outsider", DEADLINE)));

        var november = service.getLeaderboard("wg", "2026-11");

        assertEquals(List.of(
                new RoomieScoreLeaderboardEntry("anna", "Anna", "wg", "2026-11", 5, 3, 4, 12, 1, true),
                new RoomieScoreLeaderboardEntry("luca", "Luca", "wg", "2026-11", 5, 0, 0, 5, 2, false)), november);
        verify(expenses, times(1)).findAllById(List.of("expense", "withoutDeadline", "foreign"));
        verify(index).createIndex(argThat(definition -> definition.getIndexKeys()
                .equals(new Document("householdId", 1).append("memberId", 1).append("month", 1))
                && definition.getIndexOptions().getBoolean("unique", false)));

        var breakdown = service.getBreakdown("wg", "anna", "2026-11");
        var deadlineEvening = LocalDateTime.parse("2026-11-20T23:59:00");
        assertEquals(List.of(
                new Entry("shopping:milk:bought", LocalDateTime.parse("2026-11-22T08:00:00"), "Milk",
                        Category.SHOPPING, Reason.SHOPPING_BOUGHT, 3),
                new Entry("chore:regular:completed", deadlineEvening, "Chore", Category.CHORE, Reason.CHORE_COMPLETED, 2),
                new Entry("chore:regular:on-time", deadlineEvening, "Chore", Category.RELIABILITY, Reason.CHORE_ON_TIME, 1),
                new Entry("payment:expense-anna:on-time", deadlineEvening, "Expense", Category.RELIABILITY,
                        Reason.PAYMENT_ON_TIME, 3),
                new Entry("chore:late:completed", NOVEMBER, "Chore", Category.CHORE, Reason.CHORE_COMPLETED, 3)),
                breakdown.entries());
        assertEquals(november.getFirst().chorePoints(), breakdown.chorePoints());
        assertEquals(november.getFirst().shoppingPoints(), breakdown.shoppingPoints());
        assertEquals(november.getFirst().reliabilityPoints(), breakdown.reliabilityPoints());
        assertEquals(november.getFirst().totalScore(), breakdown.totalScore());
    }

    @Test
    void breakdownUsesZurichMonthBoundariesAndLeavesStoredScoresAlone() {
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("anna", "Anna", true)));
        when(chores.findCompletedInPeriod("wg", NOVEMBER, DECEMBER)).thenReturn(List.of(
                chore("nov", 3, "anna", DECEMBER.toLocalDate(), "2026-11-30T23:59:59", null)));
        when(chores.findCompletedInPeriod("wg", DECEMBER, DECEMBER.plusMonths(1))).thenReturn(List.of(
                chore("dec", 5, "anna", DECEMBER.toLocalDate(), "2026-12-01T00:00:00", null)));

        var previous = service.getBreakdown("wg", "anna", "2026-11");
        var current = service.getBreakdown("wg", "anna", null);

        assertEquals("2026-12", current.month());
        assertEquals(List.of("chore:dec:completed", "chore:dec:on-time"), current.entries().stream().map(Entry::id).toList());
        assertEquals(DECEMBER, current.entries().getFirst().occurredAt());
        assertEquals(6, current.totalScore());
        assertEquals(List.of("chore:nov:completed", "chore:nov:on-time"), previous.entries().stream().map(Entry::id).toList());
        assertEquals(4, previous.totalScore());
        verifyNoInteractions(scores, mongo);
    }

    @Test
    void emptyBreakdownReturnsAllZeroTotalsForTheRequestedMember() {
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("anna", "Anna", true)));

        assertEquals(new RoomieScoreBreakdown("wg", "anna", "2026-10", 0, 0, 0, 0, List.of()),
                service.getBreakdown("wg", "anna", "2026-10"));
    }

    @Test
    void newMonthStartsAtZeroForActiveMembersAndKeepsHistoricalSummaries() {
        when(members.findByHouseholdId("wg")).thenReturn(List.of(
                member("anna", "Anna", true), member("luca", "Luca", false), member("max", "Max", true)));
        when(chores.findCompletedInPeriod("wg", NOVEMBER, DECEMBER)).thenReturn(List.of(
                chore("late", 3, "anna", DEADLINE, "2026-11-30T23:59:59", null)));
        when(scores.findByHouseholdIdAndMonth("wg", "2026-11"))
                .thenReturn(List.of(new RoomieScore("id", "wg", "luca", "2026-11", 0, 0, 0, 0)));

        var historic = service.getLeaderboard("wg", "2026-11");
        var current = service.getLeaderboard("wg", null);

        assertEquals(List.of("anna", "luca"), historic.stream().map(RoomieScoreLeaderboardEntry::memberId).toList());
        assertEquals(List.of("anna", "max"), current.stream().map(RoomieScoreLeaderboardEntry::memberId).toList());
        assertTrue(current.stream().allMatch(row -> row.month().equals("2026-12") && row.totalScore() == 0
                && row.rank() == 1 && !row.monthlyWinner()));
        assertEquals(3, summaries.get(scoreKey("anna", "2026-11")).getInteger("totalScore"));
        assertEquals(0, summaries.get(scoreKey("anna", "2026-12")).getInteger("totalScore"));
        assertEquals(4, summaries.size());
        verify(chores).findCompletedInPeriod("wg", DECEMBER, DECEMBER.plusMonths(1));
        verify(index, times(1)).createIndex(any(Index.class));
    }

    @Test
    void rankingIsDeterministicAndRecalculationReplacesTotalsWithoutExtraScores() {
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("berta-b", "Berta", true),
                member("anna", "Anna", true), member("berta-a", "Berta", true), member("z", "Zoe", true)));
        var bertaA = chore("a", 3, "berta-a", DEADLINE, "2026-12-01T00:00:00", null);
        var bertaB = chore("b", 3, "berta-b", DEADLINE, "2026-12-01T00:00:00", null);
        when(chores.findCompletedInPeriod("wg", DECEMBER, DECEMBER.plusMonths(1)))
                .thenReturn(List.of(bertaB, bertaA));

        var first = service.getLeaderboard("wg", null);
        assertEquals(List.of("berta-a", "berta-b", "anna", "z"), first.stream().map(RoomieScoreLeaderboardEntry::memberId).toList());
        assertEquals(List.of(1, 1, 3, 3), first.stream().map(RoomieScoreLeaderboardEntry::rank).toList());
        assertEquals(List.of(true, true, false, false), first.stream().map(RoomieScoreLeaderboardEntry::monthlyWinner).toList());
        assertEquals(first, service.getLeaderboard("wg", null));
        assertEquals(4, summaries.size());
        assertEquals(3, summaries.get(scoreKey("berta-a", "2026-12")).getInteger("totalScore"));

        when(chores.findCompletedInPeriod("wg", DECEMBER, DECEMBER.plusMonths(1))).thenReturn(List.of(bertaB));
        assertEquals("berta-b", service.getLeaderboard("wg", null).getFirst().memberId());
        assertEquals(0, summaries.get(scoreKey("berta-a", "2026-12")).getInteger("totalScore"));
        assertEquals(4, summaries.size());
    }

    @Test
    void concurrentInsertCollisionUpdatesTheSingleMatchingSummary() {
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("anna", "Anna", true)));
        when(mongo.upsert(any(Query.class), any(Update.class), eq(RoomieScore.class)))
                .thenThrow(new DuplicateKeyException("existing monthly score"));
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq(RoomieScore.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        assertEquals(1, service.getLeaderboard("wg", null).size());

        verify(mongo).updateFirst(argThat(query -> query.getQueryObject().equals(scoreKey("anna", "2026-12"))),
                any(Update.class), eq(RoomieScore.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2026-1", "2026-13", "2026-00", "2026-11-01", " 2026-11"})
    void invalidMonthFailsBeforeQueryingData(String month) {
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.getLeaderboard("wg", month)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.getBreakdown("wg", "anna", month)).getStatusCode());
        verifyNoInteractions(members, scores, chores, items, shares, expenses, mongo);
    }

    private static Document scoreKey(String member, String month) {
        return new Document("householdId", "wg").append("memberId", member).append("month", month);
    }

    private static Member member(String id, String name, boolean active) {
        Member member = new Member(name, id + "@example.com", "wg");
        ReflectionTestUtils.setField(member, "id", id);
        ReflectionTestUtils.setField(member, "status", active ? MemberStatus.ACTIVE : MemberStatus.INACTIVE);
        return member;
    }

    private static Chore chore(String id, int points, String member, LocalDate deadline, String completed, String rotationId) {
        return new Chore(id, "Chore", points, deadline, "", ChoreStatus.DONE, "wg", member,
                LocalDateTime.parse(completed), rotationId);
    }

    private static ShoppingItem item(String member, Integer points) {
        ShoppingItem item = new ShoppingItem("Milk", "wg");
        ReflectionTestUtils.setField(item, "id", "milk");
        item.setStatus(ShoppingItemStatus.BOUGHT);
        item.setPoints(points);
        ReflectionTestUtils.setField(item, "boughtByMemberId", member);
        ReflectionTestUtils.setField(item, "boughtAt", LocalDateTime.parse("2026-11-22T08:00:00"));
        return item;
    }

    private static ExpenseShare paid(String expense, String member, String timestamp) {
        ExpenseShare share = new ExpenseShare(expense, member, 5.0);
        ReflectionTestUtils.setField(share, "id", expense + "-" + member);
        share.setStatus(ExpenseShareStatus.PAID);
        share.setPaidAt(LocalDateTime.parse(timestamp));
        return share;
    }

    private static Expense expense(String id, String creator, LocalDate deadline) {
        return new Expense(id, "Expense", 10.0, LocalDate.of(2026, 11, 10), deadline, "", creator);
    }
}
