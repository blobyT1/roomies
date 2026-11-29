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
        Map<String, Points> points = new HashMap<>();
        for (Member member : members.findByHouseholdId(householdId)) {
            roster.put(member.getId(), member);
            if (requestedMonth.equals(currentMonth) && member.isActive()) {
                points.put(member.getId(), new Points());
            }
        }
        if (roster.isEmpty()) {
            return List.of();
        }
        for (RoomieScore existing : scores.findByHouseholdIdAndMonth(householdId, monthKey)) {
            if (roster.containsKey(existing.getMemberId())) {
                points.putIfAbsent(existing.getMemberId(), new Points());
            }
        }

        LocalDateTime start = requestedMonth.atDay(1).atStartOfDay();
        LocalDateTime end = requestedMonth.plusMonths(1).atDay(1).atStartOfDay();
        addChorePoints(householdId, roster.keySet(), points, start, end);
        addShoppingPoints(householdId, roster.keySet(), points, start, end);
        addPaymentPoints(roster.keySet(), points, start, end);

        List<RoomieScoreLeaderboardEntry> leaderboard = rank(householdId, monthKey, roster, points);
        if (!leaderboard.isEmpty()) {
            ensureUniqueIndex();
            leaderboard.forEach(this::store);
        }
        return leaderboard;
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
            if (!memberIds.contains(assignee) || chore.getCompletedAt() == null) {
                continue;
            }
            Points earned = points.computeIfAbsent(assignee, id -> new Points());
            if (chore.getPoints() != null) {
                earned.chore += chore.getPoints();
            }
            if (isOnTime(chore.getCompletedAt(), chore.getDeadline())) {
                earned.reliability++;
            }
        }
    }

    private void addShoppingPoints(String householdId, Set<String> memberIds, Map<String, Points> points,
            LocalDateTime start, LocalDateTime end) {
        for (ShoppingItem item : shoppingItems.findBoughtInPeriod(householdId, start, end)) {
            if (item.getBoughtAt() != null && memberIds.contains(item.getBoughtByMemberId())
                    && ShoppingItem.isAllowedPoints(item.getPoints())) {
                points.computeIfAbsent(item.getBoughtByMemberId(), id -> new Points()).shopping += item.getPoints();
            }
        }
    }

    private void addPaymentPoints(Set<String> memberIds, Map<String, Points> points,
            LocalDateTime start, LocalDateTime end) {
        List<ExpenseShare> payments = expenseShares.findPaidInPeriod(memberIds, start, end);
        List<String> expenseIds = payments.stream().map(ExpenseShare::getExpenseId)
                .filter(id -> id != null && !id.isBlank()).distinct().toList();
        if (expenseIds.isEmpty()) {
            return;
        }
        Map<String, LocalDate> deadlines = new HashMap<>();
        for (Expense expense : expenses.findAllById(expenseIds)) {
            if (memberIds.contains(expense.getCreatedByMemberId()) && expense.getDeadline() != null) {
                deadlines.put(expense.getId(), expense.getDeadline());
            }
        }
        for (ExpenseShare payment : payments) {
            if (memberIds.contains(payment.getMemberId()) && isOnTime(payment.getPaidAt(), deadlines.get(payment.getExpenseId()))) {
                points.computeIfAbsent(payment.getMemberId(), id -> new Points()).reliability += 3;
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
            mongo.indexOps(RoomieScore.class).createIndex(new Index().on("householdId", Direction.ASC)
                    .on("memberId", Direction.ASC).on("month", Direction.ASC).named("unique_household_member_month").unique());
            indexReady = true;
        }
    }

    private void store(RoomieScoreLeaderboardEntry entry) {
        Query key = Query.query(Criteria.where("householdId").is(entry.householdId())
                .and("memberId").is(entry.memberId()).and("month").is(entry.month()));
        Update totals = new Update().set("chorePoints", entry.chorePoints()).set("shoppingPoints", entry.shoppingPoints())
                .set("reliabilityPoints", entry.reliabilityPoints()).set("totalScore", entry.totalScore());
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

        int total() {
            return chore + shopping + reliability;
        }
    }
}
