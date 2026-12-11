package ch.zhaw.roomies.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.repository.ChoreRepository;

class ChoreSearchToolTests {
    private final ChoreRepository chores = mock(ChoreRepository.class);
    private final ChoreSearchTool tool = new ChoreSearchTool(chores);
    private final ToolContext context = new ToolContext(Map.of(ChoreSearchTool.HOUSEHOLD_CONTEXT_KEY, "home"));
    private final PageRequest page = PageRequest.of(0, 10, Sort.by("deadline", "id"));

    @ParameterizedTest
    @EnumSource(ChoreStatus.class)
    void usesTheStatusAndLimitsTheRepositoryQuery(ChoreStatus status) {
        when(chores.findByHouseholdIdAndStatus("home", status, page)).thenReturn(Page.empty(page));

        assertEquals(List.of(), tool.searchChores(status.name(), null, context).chores());

        verify(chores).findByHouseholdIdAndStatus("home", status, page);
        verifyNoMoreInteractions(chores);
    }

    @Test
    void searchesLiteralKeywordsTogetherWithHouseholdAndStatus() {
        var chore = new Chore("Bad (Dusche)", 3, LocalDate.of(2026, 12, 12), "home");
        chore.setStatus(ChoreStatus.DONE);
        when(chores.searchByHouseholdIdAndStatus(eq("home"), eq(ChoreStatus.DONE), any(Pattern.class), eq(page)))
                .thenReturn(List.of(chore));

        var result = tool.searchChores("DONE", "  Bad (Dusche)  ", context);
        assertEquals("Bad (Dusche)", result.chores().getFirst().title());
        assertEquals(ChoreStatus.DONE, result.chores().getFirst().status());

        var keyword = ArgumentCaptor.forClass(Pattern.class);
        verify(chores).searchByHouseholdIdAndStatus(eq("home"), eq(ChoreStatus.DONE), keyword.capture(), eq(page));
        assertEquals("\\QBad (Dusche)\\E", keyword.getValue().pattern());
        assertEquals(Pattern.CASE_INSENSITIVE, keyword.getValue().flags());
        verifyNoMoreInteractions(chores);
    }

    @Test
    void supportsKeywordWithoutStatus() {
        when(chores.searchByHouseholdId(eq("home"), any(Pattern.class), eq(page))).thenReturn(List.of());

        assertEquals(List.of(), tool.searchChores(null, "Bad", context).chores());

        verify(chores).searchByHouseholdId(eq("home"), any(Pattern.class), eq(page));
        verifyNoMoreInteractions(chores);
    }

    @Test
    void rejectsMissingContextAndInvalidFiltersBeforeQuerying() {
        assertThrows(IllegalStateException.class, () -> tool.searchChores(null, null, new ToolContext(Map.of())));
        assertNotNull(tool.searchChores("ALL", null, context).error());
        assertNotNull(tool.searchChores(null, "x".repeat(81), context).error());
        assertNotNull(tool.searchChores(null, "Bad\n", context).error());
        verifyNoInteractions(chores);
    }
}
