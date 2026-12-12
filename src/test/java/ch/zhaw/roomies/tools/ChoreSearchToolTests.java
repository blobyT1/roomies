package ch.zhaw.roomies.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.convert.QueryMapper;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.query.Query;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.MemberRepository;

class ChoreSearchToolTests {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final ChoreSearchTool tool = new ChoreSearchTool(mongo, new HouseholdMemberLookup(members));
    private final ToolContext context = new ToolContext(Map.of(HouseholdMemberLookup.CONTEXT_KEY,
            new HouseholdMemberLookup.Access("home", "anna")));

    @Test
    void combinesHouseholdStatusLiteralKeywordAndAssignee() {
        var anna = new Member("Anna Müller", "anna@example.org", "home");
        setField(anna, "id", "anna");
        when(members.findByHouseholdId("home")).thenReturn(List.of(anna));
        var chore = new Chore("Bad putzen", 3, LocalDate.of(2026, 12, 12), "home");
        chore.setStatus(ChoreStatus.DONE);
        chore.setAssignedMemberId("anna");
        when(mongo.find(any(Query.class), eq(Chore.class))).thenReturn(List.of(chore));

        var result = tool.searchChores("DONE", "  Bad (Dusche)  ", "ANNA", context);

        assertEquals(List.of(new ChoreSearchTool.Match("Bad putzen", ChoreStatus.DONE, "2026-12-12", "Anna Müller")),
                result.matches());
        var query = captureQuery();
        var filter = query.getQueryObject();
        assertEquals("home", filter.getString("householdId"));
        assertEquals("DONE", filter.getString("status"));
        assertEquals("anna", filter.getString("assignedMemberId"));
        var alternatives = filter.getList("$or", Document.class);
        assertEquals(2, alternatives.size());
        for (var field : List.of("title", "notes")) {
            var literal = alternatives.stream().filter(doc -> doc.containsKey(field)).findFirst().orElseThrow()
                    .get(field, Pattern.class);
            assertEquals("\\QBad (Dusche)\\E", literal.pattern());
            assertEquals(Pattern.CASE_INSENSITIVE, literal.flags());
        }
        assertEquals(11, query.getLimit());
        assertEquals(new Document("deadline", 1).append("id", 1), query.getSortObject());
        var context = new MongoMappingContext();
        context.setSimpleTypeHolder(MongoCustomConversions.create(adapter -> {}).getSimpleTypeHolder());
        var mapping = new QueryMapper(new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, context));
        assertEquals(new Document("title", 1).append("status", 1).append("deadline", 1)
                        .append("assignedMemberId", 1).append("_id", 0),
                mapping.getMappedFields(query.getFieldsObject(), context.getRequiredPersistentEntity(Chore.class)));
        verifyNoMoreInteractions(mongo);
    }

    @Test
    void keepsTheSharedSearchAndMarksTruncatedResults() {
        var chore = new Chore("Abwasch", 1, LocalDate.of(2026, 12, 12), "home");
        when(mongo.find(any(Query.class), eq(Chore.class))).thenReturn(Collections.nCopies(11, chore));

        var result = tool.searchChores("OPEN", null, null, context);

        assertEquals(10, result.matches().size());
        assertTrue(result.truncated());
        assertEquals(new Document("householdId", "home").append("status", "OPEN"), captureQuery().getQueryObject());
    }

    @Test
    void keywordSearchStillWorksWithoutAnAssignee() {
        assertEquals(List.of(), tool.searchChores(null, "Bad", null, context).matches());

        var filter = captureQuery().getQueryObject();
        assertEquals("home", filter.getString("householdId"));
        assertEquals(2, filter.getList("$or", Document.class).size());
        assertFalse(filter.containsKey("assignedMemberId"));
    }

    @Test
    void refusesUnknownNamesAndInvalidFiltersWithoutReadingChores() {
        assertThrows(IllegalStateException.class, () -> tool.searchChores(null, null, null, new ToolContext(Map.of())));
        assertEquals("INVALID_CHORE_STATUS", tool.searchChores("ALL", null, null, context).clarification());
        assertEquals("INVALID_KEYWORD", tool.searchChores(null, "Bad\n", null, context).clarification());
        assertEquals("MEMBER_NOT_FOUND", tool.searchChores(null, null, "Luca", context).clarification());
        verifyNoInteractions(mongo);
    }

    private Query captureQuery() {
        var query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(), eq(Chore.class));
        return query.getValue();
    }
}
