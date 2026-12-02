package ch.zhaw.roomies.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.model.RoomieScoreBreakdown;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Category;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Entry;
import ch.zhaw.roomies.model.RoomieScoreBreakdown.Reason;
import ch.zhaw.roomies.model.RoomieScoreLeaderboardEntry;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.HouseholdAccessService;
import ch.zhaw.roomies.service.RoomieScoreService;

@WebMvcTest(controllers = RoomieScoreController.class,
        properties = {"ROOMIES_MODE=REAL", "ROOMIES_DB_NAME=RoomiesReal",
                "AUTH0_DOMAIN=roomies-test.invalid", "AUTH0_AUDIENCE=https://api.roomies.example"})
@Import({SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, HouseholdAccessService.class})
class RoomieScoreControllerTests {
    private static final String SUBJECT = "auth0|test-user";
    private static final String PATH = "/api/roomie-scores";

    @Autowired private MockMvc mvc;
    @MockitoBean private RoomieScoreService scores;
    @MockitoBean private MemberRepository members;
    @MockitoBean private JwtDecoder decoder;

    @BeforeEach
    void allowHouseholdMembership() {
        Member member = Member.linkedToAuth0("Anna", "anna@example.org", "wg", SUBJECT, MemberRole.MEMBER);
        setField(member, "id", "anna");
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "wg")).thenReturn(Optional.of(member));
    }

    @Test
    void leaderboardWithOmittedMonthReturnsAllScoreAndRankingFields() throws Exception {
        when(scores.getLeaderboard("wg", null)).thenReturn(List.of(
                new RoomieScoreLeaderboardEntry("anna", "Anna", "wg", "2026-12", 5, 2, 4, 11, 1, true),
                new RoomieScoreLeaderboardEntry("luca", "Luca", "wg", "2026-12", 3, 1, 0, 4, 2, false)));

        mvc.perform(get(PATH).with(user()).param("householdId", "wg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].memberId").value("anna"))
                .andExpect(jsonPath("$[0].memberName").value("Anna"))
                .andExpect(jsonPath("$[0].householdId").value("wg"))
                .andExpect(jsonPath("$[0].month").value("2026-12"))
                .andExpect(jsonPath("$[0].chorePoints").value(5))
                .andExpect(jsonPath("$[0].shoppingPoints").value(2))
                .andExpect(jsonPath("$[0].reliabilityPoints").value(4))
                .andExpect(jsonPath("$[0].totalScore").value(11))
                .andExpect(jsonPath("$[0].rank").value(1))
                .andExpect(jsonPath("$[0].monthlyWinner").value(true))
                .andExpect(jsonPath("$[1].rank").value(2))
                .andExpect(jsonPath("$[1].monthlyWinner").value(false));
    }

    @Test
    void breakdownSerializesShoppingAndPaymentEntries() throws Exception {
        when(scores.getBreakdown("wg", "anna", "2026-11")).thenReturn(new RoomieScoreBreakdown(
                "wg", "anna", "2026-11", 0, 2, 3, 5, List.of(
                        new Entry("shopping:item-1:bought", LocalDateTime.of(2026, 11, 28, 10, 15), "Milk",
                                Category.SHOPPING, Reason.SHOPPING_BOUGHT, 2),
                        new Entry("payment:share-1:on-time", LocalDateTime.of(2026, 11, 25, 18, 30), "Groceries",
                                Category.RELIABILITY, Reason.PAYMENT_ON_TIME, 3))));

        mvc.perform(get(PATH + "/breakdown").with(user()).param("householdId", "wg").param("month", "2026-11"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "householdId":"wg","memberId":"anna","month":"2026-11",
                          "chorePoints":0,"shoppingPoints":2,"reliabilityPoints":3,"totalScore":5,
                          "entries":[
                            {"id":"shopping:item-1:bought","occurredAt":"2026-11-28T10:15:00","title":"Milk",
                             "category":"SHOPPING","reason":"SHOPPING_BOUGHT","points":2},
                            {"id":"payment:share-1:on-time","occurredAt":"2026-11-25T18:30:00","title":"Groceries",
                             "category":"RELIABILITY","reason":"PAYMENT_ON_TIME","points":3}
                          ]
                        }
                        """));
    }

    @Test
    void leaderboardMapsInvalidMonthToBadRequest() throws Exception {
        when(scores.getLeaderboard("wg", "2026-13")).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST));

        mvc.perform(get(PATH).with(user()).param("householdId", "wg").param("month", "2026-13"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void breakdownMapsInvalidMonthToBadRequest() throws Exception {
        when(scores.getBreakdown("wg", "anna", "2026-13")).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST));

        mvc.perform(get(PATH + "/breakdown").with(user()).param("householdId", "wg").param("month", "2026-13"))
                .andExpect(status().isBadRequest());
    }

    private RequestPostProcessor user() {
        return jwt().jwt(token -> token.subject(SUBJECT));
    }
}
