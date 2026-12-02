package ch.zhaw.roomies.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.Expense;
import ch.zhaw.roomies.model.ExpenseShare;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.repository.ExpenseRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.ExpensePageService;
import ch.zhaw.roomies.service.ExpensePageService.ExpensePage;
import ch.zhaw.roomies.service.ExpensePageService.ExpenseRow;
import ch.zhaw.roomies.service.ExpensePageService.Filter;
import ch.zhaw.roomies.service.ExpensePageService.Totals;
import ch.zhaw.roomies.service.ExpenseService;
import ch.zhaw.roomies.service.HouseholdAccessService;

@WebMvcTest(controllers = ExpenseController.class,
        properties = {"ROOMIES_MODE=REAL", "ROOMIES_DB_NAME=RoomiesReal",
                "AUTH0_DOMAIN=roomies-test.invalid", "AUTH0_AUDIENCE=https://api.roomies.example"})
@Import({SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, HouseholdAccessService.class})
class ExpenseControllerTests {
    private static final String SUBJECT = "auth0|test-user";
    private static final LocalDate DATE = LocalDate.of(2026, 11, 25);

    @Autowired private MockMvc mvc;
    @MockitoBean private ExpenseService service;
    @MockitoBean private ExpensePageService pages;
    @MockitoBean private ExpenseRepository expenses;
    @MockitoBean private MemberRepository members;
    @MockitoBean private JwtDecoder decoder;

    @Test
    void createBindsAnExpenseWithOrderedParticipantsAndReturnsItsJson() throws Exception {
        allowCreator();
        LocalDate deadline = LocalDate.of(2026, 12, 1);
        List<String> recipients = List.of("luca", "anna", "bea");
        Expense created = new Expense("expense-1", "Groceries", 42.50, DATE, deadline, "Receipt", "anna");
        when(service.createExpense("Groceries", 42.50, DATE, deadline, "Receipt", "anna", recipients))
                .thenReturn(Optional.of(created));

        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Groceries","amount":42.50,"date":"2026-11-25","deadline":"2026-12-01",
                 "notes":"Receipt","createdByMemberId":"anna","memberIds":["luca","anna","bea"]}
                """))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value("expense-1"))
                .andExpect(jsonPath("$.title").value("Groceries"))
                .andExpect(jsonPath("$.amount").value(42.50))
                .andExpect(jsonPath("$.date").value("2026-11-25"))
                .andExpect(jsonPath("$.deadline").value("2026-12-01"))
                .andExpect(jsonPath("$.notes").value("Receipt"))
                .andExpect(jsonPath("$.createdByMemberId").value("anna"));
    }

    @ParameterizedTest
    @MethodSource("invalidParticipantLists")
    void createMapsEmptyAndDuplicateParticipantListsToBadRequest(String json, List<String> recipients) throws Exception {
        allowCreator();
        when(service.createExpense("Groceries", 42.50, DATE, null, "", "anna", recipients))
                .thenThrow(new IllegalArgumentException("Invalid participants"));

        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Groceries","amount":42.50,"date":"2026-11-25","createdByMemberId":"anna","memberIds":%s}
                """.formatted(json)))
                .andExpect(status().isBadRequest());

        verify(service).createExpense("Groceries", 42.50, DATE, null, "", "anna", recipients);
    }

    static Stream<Arguments> invalidParticipantLists() {
        return Stream.of(Arguments.of("[]", List.of()), Arguments.of("[\"anna\",\"anna\"]", List.of("anna", "anna")));
    }

    @Test
    void createRejectsMalformedDateBeforeCallingTheService() throws Exception {
        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Groceries","amount":42.50,"date":"25/11/2026","createdByMemberId":"anna"}
                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service, members);
    }

    @Test
    void createRequiresTheCreatorIdInReal() throws Exception {
        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Groceries","amount":42.50,"date":"2026-11-25"}
                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service, members);
    }

    @Test
    void createWithAnUnknownCreatorReturnsNotFoundBeforeTheService() throws Exception {
        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Groceries","amount":42.50,"date":"2026-11-25","createdByMemberId":"missing"}
                """))
                .andExpect(status().isNotFound());

        verify(members).findById("missing");
        verifyNoInteractions(service);
    }

    @Test
    void createWithAnUnknownParticipantMapsEmptyServiceResultToNotFound() throws Exception {
        allowCreator();
        when(service.createExpense("Groceries", 42.50, DATE, null, "", "anna", List.of("missing")))
                .thenReturn(Optional.empty());

        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Groceries","amount":42.50,"date":"2026-11-25",
                 "createdByMemberId":"anna","memberIds":["missing"]}
                """))
                .andExpect(status().isNotFound());

        verify(service).createExpense("Groceries", 42.50, DATE, null, "", "anna", List.of("missing"));
    }

    @Test
    void getUnknownExpenseReturnsNotFound() throws Exception {
        mvc.perform(get("/api/expenses/missing").with(user())).andExpect(status().isNotFound());
        verify(expenses).findById("missing");
    }

    @Test
    void pagedExpensesUseTheAuthenticatedMemberAndReturnSharesAndIndependentTotals() throws Exception {
        allowCreator();
        var page = PageRequest.of(1, 5, Sort.by(Sort.Order.desc("date"), Sort.Order.asc("id")));
        var expense = new Expense("expense-1", "Groceries", 42.50, DATE, null, "", "anna");
        var share = new ExpenseShare("expense-1", "luca", 20.00);
        var content = new PageImpl<>(List.of(new ExpenseRow(expense, List.of(share))), page, 6);
        when(pages.findPage("wg", "anna", Filter.OWED_TO_ME, page)).thenReturn(
                new ExpensePage(content, new Totals("4000", "2500"), new Totals("1000", "2500")));

        mvc.perform(get("/api/expenses/paged").with(user()).param("householdId", "wg")
                .param("filter", "owed-to-me").param("pageNumber", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.content[0].expense.id").value("expense-1"))
                .andExpect(jsonPath("$.page.content[0].shares[0].memberId").value("luca"))
                .andExpect(jsonPath("$.page.number").value(1))
                .andExpect(jsonPath("$.page.size").value(5))
                .andExpect(jsonPath("$.page.totalElements").value(6))
                .andExpect(jsonPath("$.page.totalPages").value(2))
                .andExpect(jsonPath("$.householdTotals.openCents").value("4000"))
                .andExpect(jsonPath("$.memberTotals.openCents").value("1000"));
    }

    private void allowCreator() {
        Member creator = Member.linkedToAuth0("Anna", "anna@example.org", "wg", SUBJECT, MemberRole.MEMBER);
        setField(creator, "id", "anna");
        when(members.findById("anna")).thenReturn(Optional.of(creator));
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "wg")).thenReturn(Optional.of(creator));
    }

    private RequestPostProcessor user() {
        return jwt().jwt(token -> token.subject(SUBJECT));
    }
}
