package ch.zhaw.roomies.service;

import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.bson.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseShareStatus;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExpensePageService {
    private final MongoTemplate mongo;
    private final MemberRepository members;

    public ExpensePage findPage(String householdId, String memberId, Filter filter, Pageable pageable) {
        List<String> memberIds = members.findByHouseholdId(householdId).stream().map(Member::getId).toList();
        Document filterStage = new Document("$match", filterCriteria(filter, memberId));
        var aggregation = Aggregation.newAggregation(
                Aggregation.stage(new Document("$match", new Document("createdByMemberId", new Document("$in", memberIds)))),
                Aggregation.stage(new Document("$set", new Document("expenseKey", new Document("$toString", "$_id")))),
                Aggregation.stage(visibleShares(memberIds)),
                Aggregation.stage(new Document("$facet", new Document("content", List.of(
                        filterStage,
                        new Document("$sort", new Document("date", -1).append("_id", 1)),
                        new Document("$skip", pageable.getOffset()),
                        new Document("$limit", pageable.getPageSize())))
                        .append("count", List.of(filterStage, new Document("$count", "total")))
                        .append("totals", totalsPipeline()))));

        Document result = mongo.aggregate(aggregation, mongo.getCollectionName(Expense.class), Document.class)
                .getUniqueMappedResult();
        if (result == null) {
            return new ExpensePage(Page.empty(pageable), Totals.ZERO, Totals.ZERO);
        }

        List<ExpenseRow> content = result.getList("content", Document.class).stream().map(this::readExpense).toList();
        var count = result.getList("count", Document.class);
        long total = count.isEmpty() ? 0 : count.getFirst().get("total", Number.class).longValue();
        List<Document> totals = result.getList("totals", Document.class);
        return new ExpensePage(new PageImpl<>(content, pageable, total), readTotals(totals, null),
                memberId == null ? Totals.ZERO : readTotals(totals, memberId));
    }

    public ChatMatches findForChat(ChatFilter filter, int limit) {
        if (filter.creatorIds().isEmpty() || (filter.shares() && filter.recipientIds().isEmpty())) {
            return ChatMatches.EMPTY;
        }
        var expenseFilter = new Document("createdByMemberId", new Document("$in", filter.creatorIds()));
        if (filter.titleKeyword() != null) {
            expenseFilter.append("title", filter.titleKeyword());
        }

        List<AggregationOperation> stages = new ArrayList<>();
        stages.add(Aggregation.stage(new Document("$match", expenseFilter)));
        if (filter.shares()) {
            stages.add(Aggregation.stage(new Document("$set", new Document("expenseKey", new Document("$toString", "$_id")))));
            stages.add(Aggregation.stage(visibleShares(filter.recipientIds())));
            stages.add(Aggregation.stage(new Document("$unwind", "$shares")));
            Object status = filter.shareStatus() == null ? new Document("$in", List.of("OPEN", "PAID"))
                    : filter.shareStatus().name();
            stages.add(Aggregation.stage(new Document("$match", new Document("shares.status", status))));
        }

        String amount = filter.shares() ? "$shares.amountShare" : "$amount";
        stages.add(Aggregation.stage(new Document("$set", new Document("scaledAmount",
                new Document("$multiply", List.of(amount, 100))))));
        var sort = new Document("date", -1).append("_id", 1);
        var projection = new Document("_id", 0).append("title", 1).append("creatorId", "$createdByMemberId")
                .append("cents", new Document("$toString", roundedCents())).append("deadline", 1);
        if (filter.shares()) {
            sort.append("shares._id", 1);
            projection.append("recipientId", "$shares.memberId").append("status", "$shares.status")
                    .append("paidAt", "$shares.paidAt");
        } else {
            projection.append("date", 1);
        }
        var limitedRows = List.of(new Document("$sort", sort), new Document("$limit", limit),
                new Document("$project", projection));
        var fullSummary = List.of(new Document("$group", new Document("_id", null)
                        .append("count", new Document("$sum", 1))
                        .append("total", new Document("$sum", new Document("$toDecimal", roundedCents())))),
                new Document("$project", new Document("count", 1).append("total", new Document("$toString", "$total"))));
        stages.add(Aggregation.stage(new Document("$facet", new Document("rows", limitedRows).append("summary", fullSummary))));

        var result = mongo.aggregate(Aggregation.newAggregation(stages), mongo.getCollectionName(Expense.class), Document.class)
                .getUniqueMappedResult();
        if (result == null || result.getList("summary", Document.class).isEmpty()) {
            return ChatMatches.EMPTY;
        }
        var summary = result.getList("summary", Document.class).getFirst();
        var rows = result.getList("rows", Document.class).stream()
                .map(row -> mongo.getConverter().read(ChatRow.class, row)).toList();
        return new ChatMatches(rows, summary.get("count", Number.class).longValue(), summary.getString("total"));
    }

    private Document visibleShares(List<String> memberIds) {
        return new Document("$lookup", new Document("from", mongo.getCollectionName(ExpenseShare.class))
                .append("localField", "expenseKey").append("foreignField", "expenseId")
                .append("pipeline", List.of(
                        new Document("$match", new Document("memberId", new Document("$in", memberIds))),
                        Document.parse("""
                                { "$set": { "status": { "$cond": [
                                    { "$eq": [{ "$type": "$status" }, "missing"] }, "OPEN", "$status"
                                ] } } }
                                """)))
                .append("as", "shares"));
    }

    private Document filterCriteria(Filter filter, String memberId) {
        if (memberId == null && (filter == Filter.MY_DEBTS || filter == Filter.OWED_TO_ME)) {
            return new Document("_id", new Document("$exists", false));
        }
        return switch (filter) {
            case ALL -> new Document();
            case INCOMPLETE -> new Document("shares.status", "OPEN");
            case COMPLETED -> new Document("shares.0", new Document("$exists", true))
                    .append("shares", new Document("$not", new Document("$elemMatch",
                            new Document("status", new Document("$ne", "PAID")))));
            case MY_DEBTS -> new Document("shares", new Document("$elemMatch",
                    new Document("status", "OPEN").append("memberId", memberId)));
            case OWED_TO_ME -> new Document("createdByMemberId", memberId)
                    .append("shares", new Document("$elemMatch",
                            new Document("status", "OPEN").append("memberId", new Document("$ne", memberId))));
        };
    }

    private List<Document> totalsPipeline() {
        // Match the UI's Math.round for each share, then sum integer cents across the household.
        return List.of(
                new Document("$unwind", "$shares"),
                new Document("$match", new Document("shares.status", new Document("$in", List.of("OPEN", "PAID")))),
                Document.parse("""
                        { "$set": { "scaledAmount": { "$multiply": ["$shares.amountShare", 100] } } }
                        """),
                new Document("$group", new Document("_id", new Document("memberId", "$shares.memberId")
                        .append("status", "$shares.status"))
                        .append("cents", new Document("$sum", new Document("$toDecimal", roundedCents())))),
                Document.parse("""
                        { "$project": { "cents": { "$toString": "$cents" } } }
                        """));
    }

    private Document roundedCents() {
        return Document.parse("""
                { "$toLong": { "$let": {
                    "vars": { "whole": { "$floor": "$scaledAmount" } },
                    "in": { "$cond": [
                        { "$gte": [{ "$subtract": ["$scaledAmount", "$$whole"] }, 0.5] },
                        { "$add": ["$$whole", 1] }, "$$whole"
                    ] }
                } } }
                """);
    }

    private ExpenseRow readExpense(Document document) {
        var converter = mongo.getConverter();
        return new ExpenseRow(converter.read(Expense.class, document), document.getList("shares", Document.class).stream()
                .map(share -> converter.read(ExpenseShare.class, share)).toList());
    }

    private Totals readTotals(List<Document> rows, String memberId) {
        BigInteger open = BigInteger.ZERO;
        BigInteger paid = BigInteger.ZERO;
        for (Document row : rows) {
            Document key = row.get("_id", Document.class);
            if (memberId != null && !memberId.equals(key.getString("memberId"))) {
                continue;
            }
            BigInteger cents = new BigInteger(row.getString("cents"));
            if ("OPEN".equals(key.getString("status"))) {
                open = open.add(cents);
            } else {
                paid = paid.add(cents);
            }
        }
        return new Totals(open.toString(), paid.toString());
    }

    public enum Filter {
        ALL, MY_DEBTS, OWED_TO_ME, INCOMPLETE, COMPLETED
    }

    public record ExpenseRow(Expense expense, List<ExpenseShare> shares) {}

    public record Totals(String openCents, String paidCents) {
        private static final Totals ZERO = new Totals("0", "0");
    }

    public record ExpensePage(Page<ExpenseRow> page, Totals householdTotals, Totals memberTotals) {}

    public record ChatFilter(List<String> creatorIds, List<String> recipientIds, boolean shares,
            Pattern titleKeyword, ExpenseShareStatus shareStatus) {}

    public record ChatRow(String title, String creatorId, String recipientId, String cents,
            ExpenseShareStatus status, LocalDate date, LocalDate deadline, LocalDateTime paidAt) {}

    public record ChatMatches(List<ChatRow> rows, long count, String totalCents) {
        private static final ChatMatches EMPTY = new ChatMatches(List.of(), 0, "0");
    }
}
