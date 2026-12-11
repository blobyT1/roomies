package ch.zhaw.roomies.tools;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.repository.ChoreRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class ChoreSearchTool {
    public static final String HOUSEHOLD_CONTEXT_KEY = "householdId";
    private static final PageRequest FIRST_PAGE = PageRequest.of(0, 10, Sort.by("deadline", "id"));
    private static final int MAX_KEYWORD_LENGTH = 80;
    private static final int MAX_TITLE_LENGTH = 120;
    private final ChoreRepository chores;

    @Tool(name = "search_chores", description = "Find up to ten saved household chores, ordered by deadline.")
    public SearchResult searchChores(
            @ToolParam(required = false, description = "Exact status OPEN, ASSIGNED or DONE. Omit for all statuses.")
            String status,
            @ToolParam(required = false, description = "Literal word or phrase to find in titles or notes, up to 80 characters.")
            String keyword,
            ToolContext context) {
        if (context == null || !(context.getContext().get(HOUSEHOLD_CONTEXT_KEY) instanceof String householdId)
                || householdId.isBlank()) {
            throw new IllegalStateException("Missing authorized household context.");
        }

        ChoreStatus filter;
        try {
            filter = status == null ? null : ChoreStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return new SearchResult(List.of(), "Status must be OPEN, ASSIGNED or DONE.");
        }
        if (keyword != null && (keyword.length() > MAX_KEYWORD_LENGTH || keyword.chars().anyMatch(Character::isISOControl))) {
            return new SearchResult(List.of(), "Use a keyword of at most 80 characters without control characters.");
        }

        List<Chore> matches;
        if (keyword == null || keyword.isBlank()) {
            matches = filter == null ? chores.findByHouseholdId(householdId, FIRST_PAGE).getContent()
                    : chores.findByHouseholdIdAndStatus(householdId, filter, FIRST_PAGE).getContent();
        } else {
            var literalKeyword = Pattern.compile(Pattern.quote(keyword.strip()), Pattern.CASE_INSENSITIVE);
            matches = filter == null ? chores.searchByHouseholdId(householdId, literalKeyword, FIRST_PAGE)
                    : chores.searchByHouseholdIdAndStatus(householdId, filter, literalKeyword, FIRST_PAGE);
        }

        var results = matches.stream().map(ChoreSearchTool::summarize).toList();
        log.debug("search_chores executed with {} matches", results.size());
        return new SearchResult(results, null);
    }

    private static Match summarize(Chore chore) {
        String title = chore.getTitle();
        if (title != null && title.length() > MAX_TITLE_LENGTH) {
            title = title.substring(0, MAX_TITLE_LENGTH);
        }
        String deadline = chore.getDeadline() == null ? null : chore.getDeadline().toString();
        return new Match(title, chore.getStatus(), deadline);
    }

    public record Match(String title, ChoreStatus status, String deadline) {}

    public record SearchResult(List<Match> chores, String error) {}
}
