package ch.zhaw.roomies.tools;

import java.math.BigInteger;
import java.util.List;
import java.util.Locale;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import ch.zhaw.roomies.model.ExpenseShareStatus;
import ch.zhaw.roomies.service.ExpensePageService;
import ch.zhaw.roomies.service.ExpensePageService.ChatFilter;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ExpenseSearchTool {
    private final ExpensePageService expenses;
    private final HouseholdMemberLookup members;

    @Tool(name = "search_expenses", description = "Search visible expenses or expense shares. Includes exact CHF total across all matches.")
    public Result searchExpenses(
            @ToolParam(description = "EXPENSES lists recorded expenses, CREATOR_SHARES lists shares of their expenses, SHARES lists shares by recipient, MY_DEBTS is your own open shares, OWED_TO_ME is open shares of others on expenses you recorded.")
            View view,
            @ToolParam(required = false, description = "Creator, recipient or debtor name for the chosen view, or @self. Omit for all eligible people.")
            String memberName,
            @ToolParam(required = false, description = "OPEN or PAID for share searches. Personal debt views always use OPEN.")
            ExpenseShareStatus status,
            @ToolParam(required = false, description = "Literal text in the expense title, up to 80 characters.") String keyword,
            @ToolParam(required = false, description = "Only after a DEMO user has given their own name for MY_DEBTS or OWED_TO_ME. Ignored for authenticated REAL membership.")
            String demoViewerName,
            ToolContext context) {
        var scope = members.load(context);
        if (view == null || SearchSupport.invalidKeyword(keyword)) {
            return Result.clarification(view == null ? "INVALID_EXPENSE_VIEW" : "INVALID_KEYWORD");
        }
        String viewer = null;
        if (view == View.MY_DEBTS || view == View.OWED_TO_ME) {
            var actor = scope.viewer(demoViewerName);
            if (actor.clarification() != null) {
                return Result.clarification(actor.clarification());
            }
            viewer = actor.memberId();
        }
        var person = scope.resolve(view == View.MY_DEBTS ? null : memberName);
        if (person.clarification() != null) {
            return Result.clarification(person.clarification());
        }

        var householdIds = scope.memberIds();
        var selected = person.memberId() == null ? householdIds : List.of(person.memberId());
        List<String> creators = switch (view) {
            case EXPENSES, CREATOR_SHARES -> selected;
            case OWED_TO_ME -> List.of(viewer);
            default -> householdIds;
        };
        List<String> recipients = switch (view) {
            case EXPENSES -> List.of();
            case SHARES -> selected;
            case MY_DEBTS -> List.of(viewer);
            case OWED_TO_ME -> {
                String creator = viewer;
                yield selected.stream().filter(id -> !id.equals(creator)).toList();
            }
            case CREATOR_SHARES -> householdIds;
        };
        var filter = new ChatFilter(creators, recipients, view != View.EXPENSES, SearchSupport.keyword(keyword),
                viewer == null ? status : ExpenseShareStatus.OPEN);
        var found = expenses.findForChat(filter, SearchSupport.LIMIT);
        var matches = found.rows().stream().map(row -> new Match(SearchSupport.display(row.title()),
                scope.displayName(row.creatorId()), scope.displayName(row.recipientId()), chf(row.cents()), row.status(),
                row.date() == null ? null : row.date().toString(), row.deadline() == null ? null : row.deadline().toString(),
                row.paidAt() == null ? null : row.paidAt().toString())).toList();
        return new Result(matches, found.count() > SearchSupport.LIMIT, found.count(), chf(found.totalCents()), null);
    }

    private static String chf(String cents) {
        if (cents == null) {
            return null;
        }
        var amount = new BigInteger(cents);
        var parts = amount.abs().divideAndRemainder(BigInteger.valueOf(100));
        return String.format(Locale.ROOT, "%s%s.%02d", amount.signum() < 0 ? "-" : "", parts[0], parts[1]);
    }

    public enum View { EXPENSES, CREATOR_SHARES, SHARES, MY_DEBTS, OWED_TO_ME }

    public record Match(String title, String recordedBy, String member, String amountChf, ExpenseShareStatus status,
            String date, String deadline, String paidAt) {}

    public record Result(List<Match> matches, boolean truncated, long count, String totalChf, String clarification) {
        static Result clarification(String reason) {
            return new Result(List.of(), false, 0, null, reason);
        }
    }
}
