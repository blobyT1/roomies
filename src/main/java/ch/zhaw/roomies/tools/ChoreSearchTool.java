package ch.zhaw.roomies.tools;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import java.util.Locale;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Component;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.tools.SearchSupport.Result;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ChoreSearchTool {
    private final MongoTemplate mongo;
    private final HouseholdMemberLookup members;

    @Tool(name = "search_chores", description = "Find saved household chores, ordered by deadline.")
    public Result<Match> searchChores(
            @ToolParam(required = false, description = "OPEN is unassigned, ASSIGNED is pending, DONE is completed.") String status,
            @ToolParam(required = false, description = "Literal search in titles and notes, up to 80 characters.") String keyword,
            @ToolParam(required = false, description = "Assignee name, or @self for the current member.") String memberName,
            ToolContext context) {
        var scope = members.load(context);
        ChoreStatus filter;
        try {
            filter = status == null ? null : ChoreStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return Result.clarification("INVALID_CHORE_STATUS");
        }
        if (SearchSupport.invalidKeyword(keyword)) {
            return Result.clarification("INVALID_KEYWORD");
        }
        var assignee = scope.resolve(memberName);
        if (assignee.clarification() != null) {
            return Result.clarification(assignee.clarification());
        }

        var query = SearchSupport.householdQuery(scope, Chore::getHouseholdId)
                .with(Sort.by(Chore::getDeadline, Chore::getId));
        if (filter != null) {
            query.addCriteria(where(Chore::getStatus).is(filter.name()));
        }
        if (assignee.memberId() != null) {
            query.addCriteria(where(Chore::getAssignedMemberId).is(assignee.memberId()));
        }
        var literal = SearchSupport.keyword(keyword);
        if (literal != null) {
            query.addCriteria(new Criteria().orOperator(where(Chore::getTitle).regex(literal), where(Chore::getNotes).regex(literal)));
        }
        query.fields().include(Chore::getTitle, Chore::getStatus, Chore::getDeadline, Chore::getAssignedMemberId)
                .exclude(Chore::getId);
        var found = mongo.find(query, Chore.class);
        var matches = found.stream().limit(SearchSupport.LIMIT).map(chore -> new Match(
                SearchSupport.display(chore.getTitle()), chore.getStatus(),
                chore.getDeadline() == null ? null : chore.getDeadline().toString(),
                scope.displayName(chore.getAssignedMemberId()))).toList();
        return new Result<>(matches, found.size() > SearchSupport.LIMIT, null);
    }

    public record Match(String title, ChoreStatus status, String deadline, String assignee) {}
}
