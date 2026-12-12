package ch.zhaw.roomies.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.AiCreationDraftService;
import ch.zhaw.roomies.service.AiCreationDraftService.DraftResponse;
import ch.zhaw.roomies.service.AiCreationDraftService.ExpenseDraft;
import ch.zhaw.roomies.service.AiCreationDraftService.ShoppingDraft;
import ch.zhaw.roomies.service.AiCreationDraftService.Type;
import ch.zhaw.roomies.service.HouseholdAccessService;

class AiCreationDraftControllerTests {
    private static final String USER = "auth0|demo-owner";
    private final MemberRepository members = mock(MemberRepository.class);
    private final HouseholdRepository households = mock(HouseholdRepository.class);
    private final AiCreationDraftService drafts = mock(AiCreationDraftService.class);

    @Test
    void realRequiresMembershipAndUsesTheVerifiedCreatorBeforeGenerating() {
        var member = Member.linkedToAuth0("Luca", "luca@example.test", "wg", USER, MemberRole.MEMBER);
        setField(member, "id", "luca");
        when(members.findByAuth0UserIdAndHouseholdId(USER, "wg")).thenReturn(Optional.of(member));
        when(households.existsById("wg")).thenReturn(true);
        var expense = new ExpenseDraft("Pizza", "30.00", null, null, "", "luca", List.of(), LocalDate.of(2026, 12, 12));
        when(drafts.generate(Type.EXPENSE, "Pizza CHF 30", "wg", "luca"))
                .thenReturn(new DraftResponse(Type.EXPENSE, expense, List.of("date", "memberIds"), List.of()));

        context("REAL", "RoomiesReal").run(context -> {
            var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var jwt = jwt().jwt(token -> token.subject(USER));
            mvc.perform(request("wg", "EXPENSE", "Pizza CHF 30")).andExpect(status().isUnauthorized());
            mvc.perform(request("other", "EXPENSE", "Pizza CHF 30").with(jwt)).andExpect(status().isForbidden());
            verifyNoInteractions(drafts, households);
            mvc.perform(request("wg", "EXPENSE", "Pizza CHF 30").with(jwt))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.draft.createdByMemberId").value("luca"))
                    .andExpect(jsonPath("$.draft.amount").value("30.00"))
                    .andExpect(jsonPath("$.missingFields[1]").value("memberIds"));
            verify(households).existsById("wg");
            verifyNoMoreInteractions(households);
        });
    }

    @Test
    void demoChecksItsSubjectAndValidatesTheRequestAndHousehold() {
        when(households.existsById("wg")).thenReturn(true);
        when(drafts.generate(Type.SHOPPING, "Milch", "wg", null)).thenReturn(new DraftResponse(Type.SHOPPING,
                new ShoppingDraft("Milch", "", "", 1), List.of(), List.of()));

        context("DEMO", "Roomies").run(context -> {
            var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
            var jwt = jwt().jwt(token -> token.subject(USER));
            mvc.perform(request("wg", "SHOPPING", "Milch").with(jwt().jwt(token -> token.subject("auth0|other"))))
                    .andExpect(status().isForbidden());
            mvc.perform(request("wg", "HOUSEHOLD", "Milch").with(jwt)).andExpect(status().isBadRequest());
            mvc.perform(request("wg", "SHOPPING", "x".repeat(2001)).with(jwt)).andExpect(status().isBadRequest());
            mvc.perform(request("wg", "SHOPPING", " ").with(jwt)).andExpect(status().isBadRequest());
            mvc.perform(request("missing", "SHOPPING", "Milch").with(jwt)).andExpect(status().isNotFound());
            verifyNoInteractions(drafts);
            mvc.perform(request("wg", "SHOPPING", "Milch").with(jwt)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.type").value("SHOPPING"))
                    .andExpect(jsonPath("$.draft.points").value(1));
            verifyNoInteractions(members);
        });
    }

    private WebApplicationContextRunner context(String mode, String database) {
        return new WebApplicationContextRunner()
                .withUserConfiguration(TestMvc.class, SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class,
                        AiCreationDraftController.class, HouseholdAccessService.class)
                .withBean(JwtDecoder.class, () -> mock(JwtDecoder.class))
                .withBean(HouseholdRepository.class, () -> households)
                .withBean(MemberRepository.class, () -> members)
                .withBean(AiCreationDraftService.class, () -> drafts)
                .withPropertyValues("roomies.mode=" + mode, "ROOMIES_DB_NAME=" + database,
                        "spring.mongodb.database=" + database, "roomies.demo-sub=" + USER);
    }

    private MockHttpServletRequestBuilder request(String household, String type, String instruction) {
        return post("/api/ai/drafts").contentType(MediaType.APPLICATION_JSON).content("""
                {"householdId":"%s","type":"%s","instruction":"%s","createdByMemberId":"spoof"}
                """.formatted(household, type, instruction));
    }

    @EnableWebMvc
    static class TestMvc {}
}
