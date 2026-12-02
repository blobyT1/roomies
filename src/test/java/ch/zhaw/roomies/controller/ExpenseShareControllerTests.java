package ch.zhaw.roomies.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.ExpenseSharePaymentAggregationDTO;
import ch.zhaw.roomies.model.ExpenseShareStatus;
import ch.zhaw.roomies.repository.ExpenseRepository;
import ch.zhaw.roomies.repository.ExpenseShareRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.ExpenseShareService;
import ch.zhaw.roomies.service.HouseholdAccessService;

@WebMvcTest(controllers = ExpenseShareController.class,
        properties = {"ROOMIES_MODE=DEMO", "ROOMIES_DB_NAME=Roomies", "ROOMIES_DEMO_SUB=auth0|demo-user",
                "AUTH0_DOMAIN=roomies-test.invalid", "AUTH0_AUDIENCE=https://api.roomies.example"})
@Import({SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, HouseholdAccessService.class})
class ExpenseShareControllerTests {
    private static final String PATH = "/api/expense-shares";

    @Autowired private MockMvc mvc;
    @MockitoBean private ExpenseShareService service;
    @MockitoBean private ExpenseShareRepository shares;
    @MockitoBean private ExpenseRepository expenses;
    @MockitoBean private MemberRepository members;
    @MockitoBean private JwtDecoder decoder;

    @Test
    void filteringByExpenseReturnsTheStoredSharesWithTheirAmountsAndMembers() throws Exception {
        when(shares.findByExpenseId("expense-1")).thenReturn(List.of(
                share("share-1", "anna", 33.34), share("share-2", "luca", 33.33), share("share-3", "bea", 33.33)));

        mvc.perform(get(PATH).with(demoUser()).param("expenseId", "expense-1"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [
                          {"id":"share-1","expenseId":"expense-1","memberId":"anna","amountShare":33.34,"status":"OPEN"},
                          {"id":"share-2","expenseId":"expense-1","memberId":"luca","amountShare":33.33,"status":"OPEN"},
                          {"id":"share-3","expenseId":"expense-1","memberId":"bea","amountShare":33.33,"status":"OPEN"}
                        ]
                        """));

        verify(shares).findByExpenseId("expense-1");
        verifyNoMoreInteractions(shares);
    }

    @Test
    void filteringByMemberUsesTheMemberQuery() throws Exception {
        when(shares.findByMemberId("luca")).thenReturn(List.of(share("share-2", "luca", 33.33)));

        mvc.perform(get(PATH).with(demoUser()).param("memberId", "luca"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].memberId").value("luca"));

        verify(shares).findByMemberId("luca");
        verifyNoMoreInteractions(shares);
    }

    @Test
    void getUnknownShareReturnsNotFound() throws Exception {
        mvc.perform(get(PATH + "/missing").with(demoUser())).andExpect(status().isNotFound());
        verify(shares).findById("missing");
    }

    @Test
    void demoPaymentBindsTheSelectedMemberAndReturnsPaidShareJson() throws Exception {
        var paid = share("share-1", "anna", 33.34);
        paid.setStatus(ExpenseShareStatus.PAID);
        paid.setPaidAt(LocalDateTime.of(2026, 11, 30, 18, 20));
        when(service.payExpenseShare("share-1", "anna")).thenReturn(Optional.of(paid));

        mvc.perform(put(PATH + "/share-1/pay").with(demoUser()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"memberId\":\"anna\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value("share-1"))
                .andExpect(jsonPath("$.expenseId").value("expense-1"))
                .andExpect(jsonPath("$.memberId").value("anna"))
                .andExpect(jsonPath("$.amountShare").value(33.34))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paidAt").value("2026-11-30T18:20:00"));
    }

    @Test
    void demoPaymentWithUnknownShareReturnsNotFound() throws Exception {
        when(service.payExpenseShare("missing", "anna")).thenReturn(Optional.empty());

        mvc.perform(put(PATH + "/missing/pay").with(demoUser()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"memberId\":\"anna\"}"))
                .andExpect(status().isNotFound());

        verify(service).payExpenseShare("missing", "anna");
    }

    @Test
    void paymentWithoutARequestBodyFailsBeforeCallingTheService() throws Exception {
        mvc.perform(put(PATH + "/share-1/pay").with(demoUser())).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"other-member"})
    void demoPaymentMapsInvalidMemberErrorsToBadRequest(String memberId) throws Exception {
        when(service.payExpenseShare("share-1", memberId)).thenThrow(new IllegalArgumentException("Invalid member"));
        String json = memberId == null ? "{}" : "{\"memberId\":\"" + memberId + "\"}";

        mvc.perform(put(PATH + "/share-1/pay").with(demoUser()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());

        verify(service).payExpenseShare("share-1", memberId);
    }

    @Test
    void demoAggregationReturnsStatusCountAndTotalAmount() throws Exception {
        var paid = new ExpenseSharePaymentAggregationDTO();
        setField(paid, "id", "PAID");
        setField(paid, "count", 2L);
        setField(paid, "totalAmount", 42.50);
        when(service.getPaymentAggregation("anna")).thenReturn(Optional.of(List.of(paid)));

        mvc.perform(get(PATH + "/aggregation/payments").with(demoUser()).param("memberId", "anna"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("PAID"))
                .andExpect(jsonPath("$[0].count").value(2))
                .andExpect(jsonPath("$[0].totalAmount").value(42.50));
    }

    @Test
    void aggregationRequiresAMemberQueryParameter() throws Exception {
        mvc.perform(get(PATH + "/aggregation/payments").with(demoUser())).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void demoAggregationForAnUnknownMemberReturnsNotFound() throws Exception {
        when(service.getPaymentAggregation("missing")).thenReturn(Optional.empty());

        mvc.perform(get(PATH + "/aggregation/payments").with(demoUser()).param("memberId", "missing"))
                .andExpect(status().isNotFound());

        verify(service).getPaymentAggregation("missing");
    }

    private ExpenseShare share(String id, String memberId, double amount) {
        var share = new ExpenseShare("expense-1", memberId, amount);
        setField(share, "id", id);
        return share;
    }

    private RequestPostProcessor demoUser() {
        return jwt().jwt(token -> token.subject("auth0|demo-user"));
    }
}
