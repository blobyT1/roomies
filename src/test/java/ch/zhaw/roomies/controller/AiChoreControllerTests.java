package ch.zhaw.roomies.controller;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.openai.autoconfigure.OpenAiCommonProperties;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import ch.zhaw.roomies.config.ChatClientConfig;
import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.AiChoreSuggestionService;
import ch.zhaw.roomies.service.HouseholdAccessService;

class AiChoreControllerTests {
    private static final String PATH = "/api/ai/chores/suggest-title";
    private static final String SUBJECT = "auth0|demo-user";

    private final MemberRepository members = mock(MemberRepository.class);
    private final ChoreRepository chores = mock(ChoreRepository.class);
    private final ChatModel model = mock(ChatModel.class);

    @Test
    void realRequiresAuthenticationAndMembershipBeforeCallingTheModel() {
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "household"))
                .thenReturn(Optional.of(Member.linkedToAuth0("Anna", "anna@example.com", "household",
                        SUBJECT, MemberRole.MEMBER)));
        when(model.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("Badezimmer reinigen")))));

        context("REAL", "RoomiesReal").run(context -> {
            assertNull(context.getStartupFailure());
            var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            mvc.perform(request("household", "Bad putzen", "")).andExpect(status().isUnauthorized());
            mvc.perform(request("other-household", "Bad putzen", "").with(jwt().jwt(token -> token.subject(SUBJECT))))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(model);
            mvc.perform(request("household", "Bad putzen", "Spiegel reinigen").with(jwt().jwt(token -> token.subject(SUBJECT))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.suggestedTitle").value("Badezimmer reinigen"))
                    .andExpect(jsonPath("$.aiGenerated").value(true));
            verifyNoInteractions(chores);
        });
    }

    @Test
    void demoRestrictsTheSubjectAndValidatesInputsBeforeCallingTheModel() {
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException("provider error"));

        context("DEMO", "Roomies").run(context -> {
            assertNull(context.getStartupFailure());
            var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var demoUser = jwt().jwt(token -> token.subject(SUBJECT));
            mvc.perform(request("household", "Bad putzen", "").with(jwt().jwt(token -> token.subject("auth0|other"))))
                    .andExpect(status().isForbidden());
            mvc.perform(request("household", " ", "").with(demoUser)).andExpect(status().isBadRequest());
            mvc.perform(request("household", "x".repeat(121), "").with(demoUser)).andExpect(status().isBadRequest());
            mvc.perform(request("household", "Bad putzen", "x".repeat(1001)).with(demoUser))
                    .andExpect(status().isBadRequest());
            mvc.perform(request("x".repeat(129), "Bad putzen", "").with(demoUser)).andExpect(status().isBadRequest());
            verifyNoInteractions(model);
            mvc.perform(request("household", "Bad putzen", "").with(demoUser))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.suggestedTitle").value("Bad putzen"))
                    .andExpect(jsonPath("$.aiGenerated").value(false));
            verifyNoInteractions(members, chores);
        });
    }

    private WebApplicationContextRunner context(String mode, String database) {
        var connection = new OpenAiCommonProperties();
        connection.setApiKey("mock-key");
        when(model.getOptions()).thenReturn(ChatOptions.builder().model("gpt-5-nano").build());
        return new WebApplicationContextRunner()
                .withUserConfiguration(TestMvc.class, SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class,
                        ChatClientConfig.class, AiChoreController.class, HouseholdAccessService.class,
                        AiChoreSuggestionService.class)
                .withBean(ChatClient.Builder.class, () -> ChatClient.builder(model))
                .withBean(OpenAiCommonProperties.class, () -> connection)
                .withBean(MemberRepository.class, () -> members)
                .withBean(ChoreRepository.class, () -> chores)
                .withBean(JwtDecoder.class, () -> mock(JwtDecoder.class))
                .withPropertyValues("roomies.mode=" + mode, "ROOMIES_DB_NAME=" + database,
                        "spring.mongodb.database=" + database, "roomies.demo-sub=" + SUBJECT);
    }

    private MockHttpServletRequestBuilder request(String householdId, String title, String notes) {
        return post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"householdId":"%s","title":"%s","notes":"%s"}
                """.formatted(householdId, title, notes));
    }

    @EnableWebMvc
    static class TestMvc {
    }
}
