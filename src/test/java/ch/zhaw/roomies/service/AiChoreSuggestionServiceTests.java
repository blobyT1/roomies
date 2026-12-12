package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.openai.autoconfigure.OpenAiCommonProperties;

import ch.zhaw.roomies.service.AiChoreSuggestionService.Suggestion;

class AiChoreSuggestionServiceTests {
    private final ChatModel model = mock(ChatModel.class);
    private final OpenAiCommonProperties properties = new OpenAiCommonProperties();
    private final AiChoreSuggestionService service =
            new AiChoreSuggestionService(ChatClient.builder(model).build(), properties);

    @BeforeEach
    void configureTestKey() {
        properties.setApiKey("mock-key");
        when(model.getOptions()).thenReturn(ChatOptions.builder().model("gpt-5-nano").build());
    }

    @Test
    void returnsOneTitleAndPassesUserTextLiterally() {
        when(model.call(any(Prompt.class))).thenReturn(response("  Badezimmer reinigen  "));

        assertEquals(new Suggestion("Badezimmer reinigen", true),
                service.suggestTitle("Bad putzen", "Auch {Spiegel} reinigen"));

        verify(model).call(argThat((Prompt prompt) ->
                prompt.getUserMessage().getText().equals("Title: Bad putzen\nNotes: Auch {Spiegel} reinigen")));
    }

    @Test
    void fallsBackWithoutCallingTheModelForABlankKey() {
        properties.setApiKey(" ");
        assertEquals(new Suggestion("Bad putzen", false), service.suggestTitle("Bad putzen", null));
        verifyNoInteractions(model);
    }

    @Test
    void fallsBackForEmptyBlankLongOrMultilineModelOutput() {
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of()), response("  "),
                response("x".repeat(121)), response("First title\nExplanation"));

        for (int request = 0; request < 4; request++) {
            assertEquals(new Suggestion("Bad putzen", false), service.suggestTitle("Bad putzen", null));
        }
    }

    @Test
    void returnsTheOriginalTitleOnModelFailure() {
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException("provider error"));
        assertEquals(new Suggestion("Bad putzen", false), service.suggestTitle("Bad putzen", null));
    }

    private ChatResponse response(String title) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(title))));
    }
}
