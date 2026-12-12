package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.openai.autoconfigure.OpenAiCommonProperties;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiChatModel.ResponseFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.util.CollectionUtils;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.AiCreationDraftService.ChoreDraft;
import ch.zhaw.roomies.service.AiCreationDraftService.ExpenseDraft;
import ch.zhaw.roomies.service.AiCreationDraftService.ShoppingDraft;
import ch.zhaw.roomies.service.AiCreationDraftService.Type;

class AiCreationDraftServiceTests {
    private final ChatModel model = mock(ChatModel.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final OpenAiCommonProperties properties = new OpenAiCommonProperties();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-12T23:30:00Z"), ZoneId.of("Europe/Zurich"));
    private final AiCreationDraftService drafts = new AiCreationDraftService(ChatClient.builder(model).build(),
            properties, members, clock);

    @BeforeEach
    void configureModel() {
        properties.setApiKey("test-key");
        when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("gpt-6-luna").build());
    }

    @Test
    void generatesAOneTimeChoreWithTheZurichDateInThePrompt() {
        respond("""
                {"title":"Küche reinigen","points":"5","deadline":"2026-12-13","notes":"Arbeitsflächen"}
                """);
        var result = drafts.generate(Type.CHORE, "Küche heute reinigen, 5 Punkte", "wg", "creator");

        assertEquals(new ChoreDraft("Küche reinigen", 5, LocalDate.of(2026, 12, 13), "Arbeitsflächen"), result.draft());
        assertEquals(List.of(), result.missingFields());
        var prompt = org.mockito.ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        assertTrue(prompt.getValue().getSystemMessage().getText().contains("Europe/Zurich is 2026-12-13"));
        var options = (OpenAiChatOptions) prompt.getValue().getOptions();
        assertTrue(CollectionUtils.isEmpty(options.getToolCallbacks()));
        assertEquals(ResponseFormat.Type.JSON_SCHEMA, options.getResponseFormat().getType());
        verifyNoInteractions(members);
    }

    @Test
    void shoppingDefaultsToOnePointAndReportsInvalidExplicitPoints() {
        String fixture = "{\"name\":\"Milch\",\"quantity\":\"2 L\",\"notes\":\"\",\"points\":\"%s\"}";
        respond(fixture.formatted(""));
        assertEquals(new ShoppingDraft("Milch", "2 L", "", 1),
                drafts.generate(Type.SHOPPING, "2 L Milch", "wg", null).draft());

        respond(fixture.formatted("6"));
        assertEquals(List.of("points"), drafts.generate(Type.SHOPPING, "Milch mit 6 Punkten", "wg", null).missingFields());
        verifyNoInteractions(members);
    }

    @Test
    void expenseUsesOnlyGroundedAmountsAndScopedMemberNames() {
        respond(expense("23,40", "2026-12-12", "[\"Luca\"]"));
        var inactive = member("ana", "Ana", "wg");
        setField(inactive, "status", MemberStatus.INACTIVE);
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("luca", "Luca Keller", "wg"),
                inactive, member("foreign-id", "Luca Keller", "other")));

        var result = drafts.generate(Type.EXPENSE, "Putzmittel CHF 23,40 vom 12.12. mit Luca und Ana", "wg", "creator");
        var draft = (ExpenseDraft) result.draft();
        assertEquals("23.40", draft.amount());
        assertEquals(List.of("luca"), draft.memberIds());
        assertEquals("creator", draft.createdByMemberId());
        assertEquals(List.of(), result.missingFields());
        verify(members).findByHouseholdId("wg");
        verifyNoMoreInteractions(members);
    }

    @Test
    void ambiguousNamesAndMissingOrInvalidFieldsRequireAnEdit() {
        respond(expense("30", "2026-02-30", "[\"Anna\"]"));
        when(members.findByHouseholdId("wg")).thenReturn(List.of(member("a", "Anna Meier", "wg"),
                member("b", "Anna Keller", "wg")));
        var result = drafts.generate(Type.EXPENSE, "Ausgabe 30 CHF mit Anna", "wg", null);

        assertEquals(List.of("date", "memberIds", "createdByMemberId"), result.missingFields());
        assertTrue(result.messages().stream().anyMatch(message -> message.contains("mehrdeutig")));
        assertEquals(List.of(), ((ExpenseDraft) result.draft()).memberIds());
        assertEquals(LocalDate.of(2026, 12, 13), ((ExpenseDraft) result.draft()).suggestedDate());

        respond("{\"title\":\"\",\"points\":\"2\",\"deadline\":\"2026-02-30\",\"notes\":\"\"}");
        assertEquals(List.of("title", "points", "deadline"),
                drafts.generate(Type.CHORE, "Bad sauber machen", "wg", null).missingFields());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Rechnung vom 2026-12-12 für 3 Personen", "Rechnung CHF 0", "Rechnung CHF -12",
            "Rechnung CHF 12.345", "Rechnung kostet 12 Euro", "Rechnung kostet 12€", "Rechnung CHF 12 oder 15 CHF"})
    void doesNotTurnUnsupportedOrAmbiguousNumbersIntoMoney(String instruction) {
        respond(expense("12", "", "[]"));
        assertTrue(drafts.generate(Type.EXPENSE, instruction, "wg", "creator").missingFields().contains("amount"));
        verifyNoInteractions(members);
    }

    @Test
    void invalidOutputTimeoutAndGatewayFailureGiveSafeErrors() {
        respond("unstructured output");
        assertEquals(HttpStatus.BAD_GATEWAY, failure().getStatusCode());
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException(new SocketTimeoutException("private")));
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, failure().getStatusCode());
        doThrow(new IllegalStateException("secret-gateway-detail")).when(model).call(any(Prompt.class));
        var error = failure();
        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        assertFalse(error.getMessage().contains("secret-gateway-detail"));
    }

    private ResponseStatusException failure() {
        return assertThrows(ResponseStatusException.class, () -> drafts.generate(Type.CHORE, "Küche", "wg", null));
    }

    private void respond(String value) {
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(value)))));
    }

    private static String expense(String amount, String date, String participants) {
        return """
                {"title":"Putzmittel","amount":"%s","date":"%s","deadline":"","notes":"","participantNames":%s}
                """.formatted(amount, date, participants);
    }

    private static Member member(String id, String name, String household) {
        var member = new Member(name, id + "@example.test", household);
        setField(member, "id", id);
        return member;
    }
}
