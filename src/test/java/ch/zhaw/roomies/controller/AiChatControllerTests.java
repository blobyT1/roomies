package ch.zhaw.roomies.controller;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.openai.autoconfigure.OpenAiCommonProperties;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.data.mongodb.core.MongoTemplate;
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
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.AiChatMemory;
import ch.zhaw.roomies.service.AiChatService;
import ch.zhaw.roomies.service.ExpensePageService;
import ch.zhaw.roomies.service.HouseholdAccessService;
import ch.zhaw.roomies.tools.ChoreSearchTool;
import ch.zhaw.roomies.tools.ExpenseSearchTool;
import ch.zhaw.roomies.tools.HouseholdMemberLookup;
import ch.zhaw.roomies.tools.ShoppingSearchTool;

class AiChatControllerTests {
    private static final String SUBJECT = "auth0|demo-user";
    private final MemberRepository members = mock(MemberRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final ChatModel model = mock(ChatModel.class);

    @Test
    void realRequiresAnActiveMembershipBeforeCallingTheModel() {
        String conversationId = UUID.randomUUID().toString();
        var member = Member.linkedToAuth0("Anna", "anna@example.com", "home", SUBJECT, MemberRole.MEMBER);
        setField(member, "id", "anna");
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "home")).thenReturn(Optional.of(member));
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "former-home"))
                .thenReturn(Optional.of(mock(Member.class)));
        when(model.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("Erstellt einen Putzplan.")))));

        context("REAL", "RoomiesReal").run(context -> {
            assertNull(context.getStartupFailure());
            clearInvocations(mongo);
            var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var user = jwt().jwt(token -> token.subject(SUBJECT));
            mvc.perform(request("home", conversationId, "Tipps zur WG?")).andExpect(status().isUnauthorized());
            mvc.perform(request("other-home", conversationId, "Tipps zur WG?").with(user))
                    .andExpect(status().isForbidden());
            mvc.perform(request("former-home", conversationId, "Tipps zur WG?").with(user))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(model, mongo);

            mvc.perform(request("home", conversationId, "Tipps zur WG?").with(user))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reply").value("Erstellt einen Putzplan."));
            verifyNoInteractions(mongo);
        });
    }

    @Test
    void demoRestrictsTheSubjectAndRejectsInvalidRequestsBeforeCallingTheModel() {
        String conversationId = UUID.randomUUID().toString();
        when(model.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("Teilt Aufgaben fair auf.")))));

        context("DEMO", "Roomies").run(context -> {
            assertNull(context.getStartupFailure());
            clearInvocations(mongo);
            var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var demoUser = jwt().jwt(token -> token.subject(SUBJECT));
            mvc.perform(request("demo", conversationId, "Tipps zur WG?")
                    .with(jwt().jwt(token -> token.subject("auth0|someone-else")))).andExpect(status().isForbidden());
            mvc.perform(request("demo", "1-1-1-1-1", "Tipps zur WG?").with(demoUser))
                    .andExpect(status().isBadRequest());
            mvc.perform(request(" ", conversationId, "Tipps zur WG?").with(demoUser))
                    .andExpect(status().isBadRequest());
            mvc.perform(request("x".repeat(129), conversationId, "Tipps zur WG?").with(demoUser))
                    .andExpect(status().isBadRequest());
            mvc.perform(request("demo", conversationId, " ").with(demoUser)).andExpect(status().isBadRequest());
            mvc.perform(request("demo", conversationId, "x".repeat(2001)).with(demoUser))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON).content("{}").with(demoUser))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(model, mongo, members);

            mvc.perform(request("demo", conversationId, "Tipps zur WG?").with(demoUser))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reply").value("Teilt Aufgaben fair auf."));
            verifyNoInteractions(mongo, members);
        });
    }

    private WebApplicationContextRunner context(String mode, String database) {
        var connection = new OpenAiCommonProperties();
        connection.setApiKey("mock-key");
        when(model.getOptions()).thenReturn(OpenAiChatOptions.builder().model("gpt-6-luna").build());
        return new WebApplicationContextRunner()
                .withUserConfiguration(TestMvc.class, SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class,
                        ChatClientConfig.class, AiChatController.class, HouseholdAccessService.class,
                        AiChatService.class, AiChatMemory.class, HouseholdMemberLookup.class, ChoreSearchTool.class,
                        ShoppingSearchTool.class, ExpenseSearchTool.class, ExpensePageService.class)
                .withBean(ChatClient.Builder.class, () -> ChatClient.builder(model))
                .withBean(OpenAiCommonProperties.class, () -> connection)
                .withBean(MemberRepository.class, () -> members)
                .withBean(MongoTemplate.class, () -> mongo)
                .withBean(JwtDecoder.class, () -> mock(JwtDecoder.class))
                .withPropertyValues("roomies.mode=" + mode, "ROOMIES_DB_NAME=" + database,
                        "spring.mongodb.database=" + database, "roomies.demo-sub=" + SUBJECT);
    }

    private MockHttpServletRequestBuilder request(String householdId, String conversationId, String message) {
        return post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON).content("""
                {"householdId":"%s","conversationId":"%s","message":"%s"}
                """.formatted(householdId, conversationId, message));
    }

    @EnableWebMvc
    static class TestMvc {}
}
