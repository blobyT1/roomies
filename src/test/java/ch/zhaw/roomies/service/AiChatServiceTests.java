package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.tools.ChoreSearchTool;

class AiChatServiceTests {
    private final ChatModel model = mock(ChatModel.class);
    private final HouseholdAccessService access = mock(HouseholdAccessService.class);
    private final ChoreRepository chores = mock(ChoreRepository.class);
    private final OpenAiCommonProperties properties = new OpenAiCommonProperties();
    private final AiChatService service = new AiChatService(ChatClient.builder(model).build(), properties, access,
            new ChoreSearchTool(chores), new AiChatMemory());

    @BeforeEach
    void configureModel() {
        properties.setApiKey("mock-key");
        when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("gpt-6-luna").build());
    }

    @Test
    void modelRequestsTheToolAndReceivesOnlySummariesFromTheAuthorizedHousehold() {
        var page = PageRequest.of(0, 10, Sort.by("deadline", "id"));
        var chore = new Chore("Küche reinigen", 3, LocalDate.of(2026, 12, 12), "home");
        chore.setNotes("Private notes");
        chore.setAssignedMemberId("private-member");
        when(chores.findByHouseholdIdAndStatus("home", ChoreStatus.OPEN, page))
                .thenReturn(new PageImpl<>(List.of(chore)));
        when(model.call(any(Prompt.class))).thenReturn(toolRequest("first-call", """
                {"status":"OPEN","householdId":"someone-elses-home"}
                """), reply("Offen ist: Küche reinigen."));

        assertEquals("Offen ist: Küche reinigen.",
                service.chat("auth0|anna", "home", UUID.randomUUID(), "Was ist noch offen?"));

        var calls = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(calls.capture());
        var options = (OpenAiChatOptions) calls.getAllValues().getFirst().getOptions();
        assertEquals("gpt-6-luna", options.getModel());
        assertEquals("none", options.getReasoningEffort());
        var definition = options.getToolCallbacks().getFirst().getToolDefinition();
        assertEquals("search_chores", definition.name());
        assertFalse(definition.inputSchema().contains("householdId"));
        assertFalse(definition.inputSchema().contains("context"));
        var toolMessage = (ToolResponseMessage) calls.getAllValues().getLast().getLastUserOrToolResponseMessage();
        String result = toolMessage.getResponses().getFirst().responseData();
        assertTrue(result.contains("Küche reinigen"));
        assertTrue(result.contains("2026-12-12"));
        assertFalse(result.contains("Private notes"));
        assertFalse(result.contains("private-member"));
        assertFalse(result.contains("home"));
        verify(access).checkMembership("home");
        verify(chores).findByHouseholdIdAndStatus("home", ChoreStatus.OPEN, page);
        verifyNoMoreInteractions(chores);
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
        verifyNoInteractions(chores);
    }

    @Test
    void missingApiKeyReturnsUnavailableWithoutCallingTheModel() {
        properties.setApiKey("");

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, chatFailure(UUID.randomUUID()).getStatusCode());
        verifyNoInteractions(model, chores);
    }

    @Test
    void aRepeatedToolRequestStopsAfterTwoSearches() {
        var page = PageRequest.of(0, 10, Sort.by("deadline", "id"));
        when(chores.findByHouseholdId("home", page)).thenReturn(Page.empty(page));
        when(model.call(any(Prompt.class))).thenReturn(toolRequest("first-call", "{}"),
                toolRequest("second-call", "{}"), toolRequest("third-call", "{}"));

        assertEquals(HttpStatus.BAD_GATEWAY, chatFailure(UUID.randomUUID()).getStatusCode());
        verify(model, times(3)).call(any(Prompt.class));
        verify(chores, times(2)).findByHouseholdId("home", page);
        verifyNoMoreInteractions(chores);
    }

    private ResponseStatusException chatFailure(UUID conversation) {
        return assertThrows(ResponseStatusException.class,
                () -> service.chat("auth0|anna", "home", conversation, "Welche Aufgaben sind offen?"));
    }

    private static ChatResponse toolRequest(String id, String arguments) {
        var message = AssistantMessage.builder().content("")
                .toolCalls(List.of(new ToolCall(id, "function", "search_chores", arguments))).build();
        return new ChatResponse(List.of(new Generation(message)));
    }

    private static ChatResponse reply(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
