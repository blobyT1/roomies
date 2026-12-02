package ch.zhaw.roomies.service;

import java.math.BigInteger;
import java.util.List;

import org.bson.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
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
                Aggregation.stage(new Document("$lookup", new Document("from", mongo.getCollectionName(ExpenseShare.class))
                        .append("localField", "expenseKey")
                        .append("foreignField", "expenseId")
                        .append("pipeline", List.of(
                                new Document("$match", new Document("memberId", new Document("$in", memberIds))),
                                Document.parse("""
                                        { "$set": { "status": { "$cond": [
                                            { "$eq": [{ "$type": "$status" }, "missing"] }, "OPEN", "$status"
                                        ] } } }
                                        """)))
                        .append("as", "shares"))),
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
                Document.parse("""
                        { "$group": {
                          "_id": { "memberId": "$shares.memberId", "status": "$shares.status" },
                          "cents": { "$sum": { "$toDecimal": { "$toLong": {
                            "$let": {
                              "vars": { "whole": { "$floor": "$scaledAmount" } },
                              "in": { "$cond": [
                                { "$gte": [{ "$subtract": ["$scaledAmount", "$$whole"] }, 0.5] },
                                { "$add": ["$$whole", 1] },
                                "$$whole"
                              ] }
                            }
                          } } } }
                        } }
                        """),
                Document.parse("""
                        { "$project": { "cents": { "$toString": "$cents" } } }
                        """));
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
}
