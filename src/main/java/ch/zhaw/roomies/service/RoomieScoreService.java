package ch.zhaw.roomies.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.RoomieScore;
import ch.zhaw.roomies.model.RoomieScoreBreakdown;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Category;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Entry;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Reason;
import ch.zhaw.roomies.model.RoomieScoreLeaderboardEntry;
import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.ExpenseRepository;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.repository.RoomieScoreRepository;
import ch.zhaw.roomies.repository.ShoppingItemRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RoomieScoreService {
    private final MemberRepository members;
    private final ChoreRepository chores;
    private final ShoppingItemRepository shoppingItems;
    private final ExpenseShareRepository expenseShares;
    private final ExpenseRepository expenses;
    private final RoomieScoreRepository scores;
    private final MongoTemplate mongo;
    private final Clock choreRotationClock;
    private boolean indexReady;

    public List<RoomieScoreLeaderboardEntry> getLeaderboard(String householdId, String month) {
        YearMonth currentMonth = YearMonth.now(choreRotationClock);
        YearMonth requestedMonth = month == null ? currentMonth : parseMonth(month);
        String monthKey = requestedMonth.toString();

        Map<String, Member> roster = new HashMap<>();
        for (Member member : members.findByHouseholdId(householdId)) {
            roster.put(member.getId(), member);
        }
        if (roster.isEmpty()) {
            return List.of();
        }
        Map<String, Points> points = calculatePoints(householdId, requestedMonth, roster.keySet(), roster.keySet());
        if (requestedMonth.equals(currentMonth)) {
            for (Member member : roster.values()) {
                if (member.isActive()) {
                    points.computeIfAbsent(member.getId(), id -> new Points());
                }
            }
        }
        for (RoomieScore existing : scores.findByHouseholdIdAndMonth(householdId, monthKey)) {
            if (roster.containsKey(existing.getMemberId())) {
                points.computeIfAbsent(existing.getMemberId(), id -> new Points());
            }
        }

        List<RoomieScoreLeaderboardEntry> leaderboard = rank(householdId, monthKey, roster, points);
        if (!leaderboard.isEmpty()) {
            ensureUniqueIndex();
            leaderboard.forEach(this::store);
        }
        return leaderboard;
    }

    public RoomieScoreBreakdown getBreakdown(String householdId, String memberId, String month) {
        YearMonth requestedMonth = month == null ? YearMonth.now(choreRotationClock) : parseMonth(month);
        Set<String> householdMemberIds = members.findByHouseholdId(householdId).stream()
                .map(Member::getId).collect(Collectors.toSet());
        Points earned = calculatePoints(householdId, requestedMonth, Set.of(memberId), householdMemberIds)
                .getOrDefault(memberId, new Points());
        List<Entry> entries = earned.entries.stream()
                .sorted(Comparator.comparing(Entry::occurredAt).reversed().thenComparing(Entry::id))
                .toList();
        return new RoomieScoreBreakdown(householdId, memberId, requestedMonth.toString(), earned.chore,
                earned.shopping, earned.reliability, earned.total(), entries);
    }

    private Map<String, Points> calculatePoints(String householdId, YearMonth month, Set<String> memberIds,
            Set<String> householdMemberIds) {
        Map<String, Points> points = new HashMap<>();
        LocalDateTime start = month.atDay(1).atStartOfDay();
        LocalDateTime end = month.plusMonths(1).atDay(1).atStartOfDay();
        addChorePoints(householdId, memberIds, points, start, end);
        addShoppingPoints(householdId, memberIds, points, start, end);
        addPaymentPoints(memberIds, householdMemberIds, points, start, end);
        return points;
    }

    private static YearMonth parseMonth(String month) {
        if (month.matches("[0-9]{4}-[0-9]{2}")) {
            try {
                return YearMonth.parse(month);
            } catch (DateTimeParseException ignored) {
                // Report invalid calendar months in the same way as invalid formats.
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Month must be a valid YYYY-MM value.");
    }

    private void addChorePoints(String householdId, Set<String> memberIds, Map<String, Points> points,
            LocalDateTime start, LocalDateTime end) {
        for (Chore chore : chores.findCompletedInPeriod(householdId, start, end)) {
            String assignee = chore.getAssignedMemberId();
            LocalDateTime completedAt = chore.getCompletedAt();
            if (assignee == null || !memberIds.contains(assignee) || completedAt == null) {
                continue;
            }
            Points earned = points.computeIfAbsent(assignee, id -> new Points());
            if (chore.getPoints() != null && chore.getPoints() != 0) {
                earned.add(new Entry("chore:" + chore.getId() + ":completed", completedAt, chore.getTitle(),
                        Category.CHORE, Reason.CHORE_COMPLETED, chore.getPoints()));
            }
            if (isOnTime(completedAt, chore.getDeadline())) {
                earned.add(new Entry("chore:" + chore.getId() + ":on-time", completedAt, chore.getTitle(),
                        Category.RELIABILITY, Reason.CHORE_ON_TIME, 1));
            }
        }
    }

    private void addShoppingPoints(String householdId, Set<String> memberIds, Map<String, Points> points,
            LocalDateTime start, LocalDateTime end) {
        for (ShoppingItem item : shoppingItems.findBoughtInPeriod(householdId, start, end)) {
            String buyer = item.getBoughtByMemberId();
            if (item.getBoughtAt() != null && buyer != null && memberIds.contains(buyer)
                    && ShoppingItem.isAllowedPoints(item.getPoints())) {
                points.computeIfAbsent(buyer, id -> new Points()).add(new Entry("shopping:" + item.getId() + ":bought",
                        item.getBoughtAt(), item.getName(), Category.SHOPPING, Reason.SHOPPING_BOUGHT, item.getPoints()));
            }
        }
    }

    private void addPaymentPoints(Set<String> memberIds, Set<String> householdMemberIds, Map<String, Points> points,
            LocalDateTime start, LocalDateTime end) {
        List<ExpenseShare> payments = expenseShares.findPaidInPeriod(memberIds, start, end);
        List<String> expenseIds = payments.stream().map(ExpenseShare::getExpenseId)
                .filter(id -> id != null && !id.isBlank()).distinct().toList();
        if (expenseIds.isEmpty()) {
            return;
        }
        Map<String, Expense> householdExpenses = new HashMap<>();
        for (Expense expense : expenses.findAllById(expenseIds)) {
            if (householdMemberIds.contains(expense.getCreatedByMemberId()) && expense.getDeadline() != null) {
                householdExpenses.put(expense.getId(), expense);
            }
        }
        for (ExpenseShare payment : payments) {
            Expense expense = householdExpenses.get(payment.getExpenseId());
            String payer = payment.getMemberId();
            if (payer != null && memberIds.contains(payer) && expense != null
                    && isOnTime(payment.getPaidAt(), expense.getDeadline())) {
                points.computeIfAbsent(payer, id -> new Points()).add(new Entry("payment:" + payment.getId() + ":on-time",
                        payment.getPaidAt(), expense.getTitle(), Category.RELIABILITY, Reason.PAYMENT_ON_TIME, 3));
            }
        }
    }

    private static boolean isOnTime(LocalDateTime timestamp, LocalDate deadline) {
        return timestamp != null && deadline != null && !timestamp.toLocalDate().isAfter(deadline);
    }

    private List<RoomieScoreLeaderboardEntry> rank(String householdId, String month, Map<String, Member> roster,
            Map<String, Points> points) {
        List<String> ranked = points.keySet().stream()
                .sorted(Comparator.<String>comparingInt(id -> points.get(id).total()).reversed()
                        .thenComparing(id -> roster.get(id).getName(), Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Comparator.naturalOrder()))
                .toList();
        List<RoomieScoreLeaderboardEntry> leaderboard = new ArrayList<>(ranked.size());
        int rank = 0;
        for (int i = 0; i < ranked.size(); i++) {
            String id = ranked.get(i);
            Points earned = points.get(id);
            if (i == 0 || points.get(ranked.get(i - 1)).total() != earned.total()) {
                rank = i + 1;
            }
            leaderboard.add(new RoomieScoreLeaderboardEntry(id, roster.get(id).getName(), householdId, month,
                    earned.chore, earned.shopping, earned.reliability, earned.total(), rank,
                    rank == 1 && earned.total() > 0));
        }
        return leaderboard;
    }

    private synchronized void ensureUniqueIndex() {
        if (!indexReady) {
            mongo.indexOps(RoomieScore.class).createIndex(new Index().on(RoomieScore::getHouseholdId, Direction.ASC)
                    .on(RoomieScore::getMemberId, Direction.ASC).on(RoomieScore::getMonth, Direction.ASC)
                    .named("unique_household_member_month").unique());
            indexReady = true;
        }
    }

    private void store(RoomieScoreLeaderboardEntry entry) {
        Query key = Query.query(Criteria.where(RoomieScore::getHouseholdId).is(entry.householdId())
                .and(RoomieScore::getMemberId).is(entry.memberId()).and(RoomieScore::getMonth).is(entry.month()));
        Update totals = new Update().set(RoomieScore::getChorePoints, entry.chorePoints())
                .set(RoomieScore::getShoppingPoints, entry.shoppingPoints())
                .set(RoomieScore::getReliabilityPoints, entry.reliabilityPoints())
                .set(RoomieScore::getTotalScore, entry.totalScore());
        try {
            mongo.upsert(key, totals, RoomieScore.class);
        } catch (DuplicateKeyException e) {
            if (mongo.updateFirst(key, totals, RoomieScore.class).getMatchedCount() == 0) {
                throw e;
            }
        }
    }

    private static class Points {
        private int chore;
        private int shopping;
        private int reliability;
        private final List<Entry> entries = new ArrayList<>();

        void add(Entry entry) {
            entries.add(entry);
            switch (entry.category()) {
                case CHORE -> chore += entry.points();
                case SHOPPING -> shopping += entry.points();
                case RELIABILITY -> reliability += entry.points();
            }
        }

        int total() {
            return chore + shopping + reliability;
        }
    }
}
