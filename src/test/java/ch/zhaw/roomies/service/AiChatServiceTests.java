package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.openai.autoconfigure.OpenAiCommonProperties;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.ExpenseShareStatus;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.ExpensePageService.ChatFilter;
import ch.zhaw.roomies.service.ExpensePageService.ChatMatches;
import ch.zhaw.roomies.tools.ChoreSearchTool;
import ch.zhaw.roomies.tools.ExpenseSearchTool;
import ch.zhaw.roomies.tools.HouseholdMemberLookup;
import ch.zhaw.roomies.tools.ShoppingSearchTool;

class AiChatServiceTests {
    private final ChatModel model = mock(ChatModel.class);
    private final HouseholdAccessService access = mock(HouseholdAccessService.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final ExpensePageService expenses = mock(ExpensePageService.class);
    private final HouseholdMemberLookup lookup = new HouseholdMemberLookup(members);
    private final OpenAiCommonProperties properties = new OpenAiCommonProperties();
    private final AiChatService service = new AiChatService(ChatClient.builder(model).build(), properties, access,
            new ChoreSearchTool(mongo, lookup), new ShoppingSearchTool(mongo, lookup),
            new ExpenseSearchTool(expenses, lookup), new AiChatMemory());

    @BeforeEach
    void configureModel() {
        properties.setApiKey("mock-key");
        when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("gpt-6-luna").build());
    }

    @Test
    void modelRequestsTheToolAndReceivesOnlySummariesFromTheAuthorizedHousehold() {
        var anna = new Member("Anna", "anna@example.org", "home");
        setField(anna, "id", "private-member");
        when(access.isReal()).thenReturn(true);
        when(access.requireMember("home")).thenReturn(anna);
        when(members.findByHouseholdId("home")).thenReturn(List.of(anna));
        var chore = new Chore("Küche reinigen", 3, LocalDate.of(2026, 12, 12), "home");
        chore.setStatus(ChoreStatus.ASSIGNED);
        chore.setNotes("Private notes");
        chore.setAssignedMemberId("private-member");
        when(mongo.find(any(Query.class), eq(Chore.class))).thenReturn(List.of(chore));
        when(model.call(any(Prompt.class))).thenReturn(toolRequest("first-call", "search_chores", """
                {"status":"ASSIGNED","memberName":"@self","householdId":"someone-elses-home","viewerId":"foreign-member"}
                """), reply("Offen ist: Küche reinigen."));

        assertEquals("Offen ist: Küche reinigen.",
                service.chat("auth0|anna", "home", UUID.randomUUID(), "Was ist noch offen?"));

        var calls = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(calls.capture());
        var options = (OpenAiChatOptions) calls.getAllValues().getFirst().getOptions();
        assertEquals("gpt-6-luna", options.getModel());
        assertEquals("none", options.getReasoningEffort());
        var definitions = options.getToolCallbacks().stream().map(callback -> callback.getToolDefinition()).toList();
        assertEquals(List.of("search_chores", "search_shopping_items", "search_expenses"),
                definitions.stream().map(definition -> definition.name()).toList());
        for (var definition : definitions) {
            assertFalse(definition.inputSchema().contains("householdId"));
            assertFalse(definition.inputSchema().contains("viewerId"));
            assertFalse(definition.inputSchema().contains("context"));
        }
        var toolMessage = (ToolResponseMessage) calls.getAllValues().getLast().getLastUserOrToolResponseMessage();
        String result = toolMessage.getResponses().getFirst().responseData();
        assertTrue(result.contains("Küche reinigen"));
        assertTrue(result.contains("2026-12-12"));
        assertTrue(result.contains("Anna"));
        assertFalse(result.contains("Private notes"));
        assertFalse(result.contains("private-member"));
        assertFalse(result.contains("home"));
        verify(access).requireMember("home");
        var query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(), eq(Chore.class));
        assertEquals("home", query.getValue().getQueryObject().getString("householdId"));
        assertEquals("private-member", query.getValue().getQueryObject().getString("assignedMemberId"));
        verifyNoMoreInteractions(mongo);
    }

    @Test
    void shoppingAndFinanceToolCallsAlsoRunOnFollowUpQuestions() {
        var conversation = UUID.randomUUID();
        var anna = new Member("Anna", "anna@example.org", "home");
        setField(anna, "id", "anna");
        when(members.findByHouseholdId("home")).thenReturn(List.of(anna));
        when(mongo.find(any(Query.class), eq(ShoppingItem.class))).thenReturn(List.of(new ShoppingItem("Milch", "home")));
        var paid = new ChatFilter(List.of("anna"), List.of("anna"), true, null, ExpenseShareStatus.PAID);
        when(expenses.findForChat(paid, 10)).thenReturn(new ChatMatches(List.of(), 0, "0"));
        when(model.call(any(Prompt.class))).thenReturn(
                toolRequest("items", "search_shopping_items", "{\"status\":\"OPEN\"}"), reply("Milch fehlt."),
                toolRequest("shares", "search_expenses", "{\"view\":\"SHARES\",\"status\":\"PAID\",\"memberName\":\"Anna\"}"),
                reply("Keine bezahlten Anteile gefunden."),
                toolRequest("items-again", "search_shopping_items", "{\"status\":\"OPEN\"}"), reply("Milch fehlt weiterhin."));

        assertEquals("Milch fehlt.", service.chat("auth0|demo", "home", conversation, "Was fehlt noch?"));
        assertEquals("Keine bezahlten Anteile gefunden.",
                service.chat("auth0|demo", "home", conversation, "Und welche Anteile hat Anna bezahlt?"));
        assertEquals("Milch fehlt weiterhin.",
                service.chat("auth0|demo", "home", conversation, "Und was fehlt jetzt noch?"));

        verify(mongo, times(2)).find(any(Query.class), eq(ShoppingItem.class));
        verify(expenses).findForChat(paid, 10);
        var calls = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(6)).call(calls.capture());
        var empty = (ToolResponseMessage) calls.getAllValues().get(3).getLastUserOrToolResponseMessage();
        assertTrue(empty.getResponses().getFirst().responseData().contains("\"matches\":[]"));
        assertEquals(3, calls.getAllValues().get(4).getUserMessages().size());
        verifyNoMoreInteractions(mongo, expenses);
    }

    @Test
    void memoryKeepsThreeExchangesAndSeparatesSubjectsHouseholdsAndConversationIds() {
        var conversation = UUID.randomUUID();
        when(model.call(any(Prompt.class))).thenReturn(reply("Eine Antwort."));

        for (int index = 1; index <= 5; index++) {
            service.chat("auth0|anna", "home", conversation, "Frage " + index);
        }
        service.chat("auth0|luca", "home", conversation, "Andere Person");
        service.chat("auth0|anna", "another-home", conversation, "Andere WG");
        service.chat("auth0|anna", "home", UUID.randomUUID(), "Neuer Chat");

        var calls = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(8)).call(calls.capture());
        assertEquals(List.of("Frage 2", "Frage 3", "Frage 4", "Frage 5"),
                calls.getAllValues().get(4).getUserMessages().stream().map(Message::getText).toList());
        for (Prompt isolated : calls.getAllValues().subList(5, 8)) {
            assertEquals(1, isolated.getUserMessages().size());
        }
    }

    @Test
    void emptyAndFailedModelResponsesAreSafeAndDoNotEnterTheConversation() {
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()))
                .thenThrow(new IllegalStateException("Internal gateway details"))
                .thenReturn(reply("Eine Antwort."));
        var conversation = UUID.randomUUID();

        assertEquals(HttpStatus.BAD_GATEWAY, chatFailure(conversation).getStatusCode());
        var failedRequest = chatFailure(conversation);
        assertEquals(HttpStatus.BAD_GATEWAY, failedRequest.getStatusCode());
        assertFalse(failedRequest.getMessage().contains("Internal gateway details"));
        assertNull(failedRequest.getCause());
        assertEquals("Eine Antwort.", service.chat("auth0|anna", "home", conversation, "Neuer Versuch"));

        var calls = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(3)).call(calls.capture());
        assertEquals(1, calls.getAllValues().getLast().getUserMessages().size());
        verifyNoInteractions(mongo, expenses);
    }

    @Test
    void missingApiKeyReturnsUnavailableWithoutCallingTheModel() {
        properties.setApiKey("");

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, chatFailure(UUID.randomUUID()).getStatusCode());
        verifyNoInteractions(model, mongo, expenses);
    }

    @Test
    void aRepeatedToolRequestStopsAfterThreeSearches() {
        when(mongo.find(any(Query.class), eq(Chore.class))).thenReturn(List.of());
        when(model.call(any(Prompt.class))).thenReturn(toolRequest("one", "search_chores", "{}"),
                toolRequest("two", "search_chores", "{}"), toolRequest("three", "search_chores", "{}"),
                toolRequest("four", "search_chores", "{}"));

        assertEquals(HttpStatus.BAD_GATEWAY, chatFailure(UUID.randomUUID()).getStatusCode());
        verify(model, times(4)).call(any(Prompt.class));
        verify(mongo, times(3)).find(any(Query.class), eq(Chore.class));
        verifyNoMoreInteractions(mongo);
    }

    private ResponseStatusException chatFailure(UUID conversation) {
        return assertThrows(ResponseStatusException.class,
                () -> service.chat("auth0|anna", "home", conversation, "Welche Aufgaben sind offen?"));
    }

    private static ChatResponse toolRequest(String id, String name, String arguments) {
        var message = AssistantMessage.builder().content("")
                .toolCalls(List.of(new ToolCall(id, "function", name, arguments))).build();
        return new ChatResponse(List.of(new Generation(message)));
    }

    private static ChatResponse reply(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
