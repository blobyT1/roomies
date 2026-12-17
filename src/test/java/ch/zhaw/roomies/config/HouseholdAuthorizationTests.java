package ch.zhaw.roomies.config;

import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionOperations;

import ch.zhaw.roomies.controller.*;
import ch.zhaw.roomies.model.*;
import ch.zhaw.roomies.repository.*;
import ch.zhaw.roomies.service.*;

@WebMvcTest(controllers = {HouseholdController.class, MemberController.class, ChoreController.class,
        ChoreRotationController.class, ShoppingItemController.class, ExpenseController.class, ExpenseShareController.class,
        RoomieScoreController.class, SuperAdminController.class, OnboardingController.class},
        properties = {"ROOMIES_MODE=REAL", "ROOMIES_DB_NAME=RoomiesReal", "ROOMIES_SUPER_ADMIN_SUB=auth0|super-admin",
                "AUTH0_DOMAIN=roomies-test.invalid", "AUTH0_AUDIENCE=https://api.roomies.example"})
@Import({SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, HouseholdAccessService.class,
        MemberService.class, ChoreService.class, ShoppingItemService.class, ExpenseService.class, ExpenseShareService.class,
        MemberEligibility.class, ChoreRotationConfiguration.class, HouseholdAuthorizationTests.MockTransactions.class})
class HouseholdAuthorizationTests {
    private static final String SUBJECT = "auth0|test-member";
    private static final LocalDate DATE = LocalDate.of(2026, 11, 29);
    private final Member ownA = member("me-a", "a", SUBJECT, MemberRole.MEMBER);
    private final Member ownB = member("me-b", "b", SUBJECT, MemberRole.MEMBER);
    private final Member peerA = member("peer-a", "a", "auth0|peer", MemberRole.ADMIN);
    private final Member outsider = member("other", "foreign", "auth0|other", MemberRole.ADMIN);

    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean HouseholdRepository households;
    @MockitoBean MemberRepository members;
    @MockitoBean ChoreRepository chores;
    @MockitoBean ChoreRotationService rotations;
    @MockitoBean ShoppingItemRepository shopping;
    @MockitoBean ExpenseRepository expenses;
    @MockitoBean ExpensePageService expensePages;
    @MockitoBean ExpenseShareRepository shares;
    @MockitoBean MongoTemplate mongo;
    @MockitoBean RoomieScoreService scores;
    @MockitoBean OnboardingService onboarding;

    @BeforeEach
    void memberships() {
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "a")).thenReturn(Optional.of(ownA));
        when(members.findByAuth0UserIdAndHouseholdId(SUBJECT, "b")).thenReturn(Optional.of(ownB));
        when(members.findByAuth0UserId(SUBJECT)).thenReturn(List.of(ownA, ownB));
        when(members.findByHouseholdIdIn(List.of("a", "b"))).thenReturn(List.of(ownA, ownB, peerA));
        when(members.findByHouseholdId("a")).thenReturn(List.of(ownA, peerA));
        for (Member member : List.of(ownA, ownB, peerA, outsider)) {
            when(members.findById(member.getId())).thenReturn(Optional.of(member));
            when(members.touchActiveMember(member.getId())).thenAnswer(call -> member.isActive() ? 1L : 0L);
        }
    }

    @Test
    void onlyTheConfiguredSuperAdminMayBrowseTheDirectory() throws Exception {
        String directory = "/api/super-admin/households";
        var foreign = identified(new Household("Other WG", "Road 1", "Bern"), "foreign");
        when(households.findAll(any(Sort.class))).thenReturn(List.of(foreign));
        when(households.existsById("foreign")).thenReturn(true);
        when(members.findByHouseholdId("foreign")).thenReturn(List.of(outsider));
        mvc.perform(get(directory)).andExpect(status().isUnauthorized());
        mvc.perform(get(directory).with(user())).andExpect(status().isForbidden());
        mvc.perform(get(directory).with(jwt().jwt(token -> token.subject("auth0|peer"))))
                .andExpect(status().isForbidden());
        verify(households, never()).findAll(any(Sort.class));

        mvc.perform(get(directory).with(superAdmin())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("foreign")).andExpect(jsonPath("$[0].address").doesNotExist());
        mvc.perform(get(directory + "/foreign/members").with(superAdmin())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("other")).andExpect(jsonPath("$[0].auth0UserId").doesNotExist());
    }

    @Test
    void explicitActingMemberConstrainsReadsAndRequiresAnActiveMember() throws Exception {
        var foreign = identified(new Household("Other WG", "Road 1", "Bern"), "foreign");
        when(households.findAllById(List.of("foreign"))).thenReturn(List.of(foreign));
        when(onboarding.actingMembership(outsider)).thenReturn(
                new OnboardingResponses.Membership("foreign", "Other WG", "other", outsider.getName(), MemberRole.ADMIN));
        mvc.perform(get("/api/households").with(user()).header(SuperAdminFilter.ACTING_MEMBER_HEADER, "other"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/households/foreign").with(superAdmin())).andExpect(status().isForbidden());
        mvc.perform(get("/api/households").with(superAdmin()).header(SuperAdminFilter.ACTING_MEMBER_HEADER, "other"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value("foreign"));
        mvc.perform(get("/api/households/a").with(superAdmin()).header(SuperAdminFilter.ACTING_MEMBER_HEADER, "other"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/onboarding/memberships").with(superAdmin()).header(SuperAdminFilter.ACTING_MEMBER_HEADER, "other"))
                .andExpect(status().isOk()).andExpect(header().string("X-Roomies-Super-Admin", "true"))
                .andExpect(jsonPath("$[0].memberId").value("other"));
        ReflectionTestUtils.setField(outsider, "status", MemberStatus.INACTIVE);
        mvc.perform(get("/api/households").with(superAdmin()).header(SuperAdminFilter.ACTING_MEMBER_HEADER, "other"))
                .andExpect(status().isForbidden());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void realPurchaseUsesTheSelectedMemberAndAuditsTheAuthenticatedAdmin(CapturedOutput output) throws Exception {
        ShoppingItem item = identified(new ShoppingItem("Cake", "foreign"), "item-foreign");
        when(shopping.findById("item-foreign")).thenReturn(Optional.of(item));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ShoppingItem.class)))
                .thenAnswer(call -> purchasedItem(item, call.getArgument(1)));

        mvc.perform(put("/api/shopping-items/item-foreign/buy").with(superAdmin())
                .header(SuperAdminFilter.ACTING_MEMBER_HEADER, "me-a")).andExpect(status().isForbidden());
        verifyNoInteractions(mongo);
        mvc.perform(put("/api/shopping-items/item-foreign/buy").with(superAdmin())
                .header(SuperAdminFilter.ACTING_MEMBER_HEADER, "other")).andExpect(status().isOk())
                .andExpect(jsonPath("$.boughtByMemberId").value("other"));
        assertTrue(output.getOut().contains("subject=auth0|super-admin memberId=other householdId=foreign method=PUT"
                + " path=/api/shopping-items/item-foreign/buy status=200"));
    }

    @Test
    void onboardingAndDeactivationStayBoundToTheOriginalAccount() throws Exception {
        mvc.perform(post("/api/onboarding/households/foreign/join-code/rotate").with(superAdmin())
                .header(SuperAdminFilter.ACTING_MEMBER_HEADER, "other")).andExpect(status().isForbidden());
        mvc.perform(put("/api/members/peer-a/deactivate").with(superAdmin())
                .header(SuperAdminFilter.ACTING_MEMBER_HEADER, "other")).andExpect(status().isForbidden());
        verifyNoInteractions(onboarding);
        verify(members, never()).deactivateActiveMember(any(), any());
    }

    @Test
    void newPagesRejectCrossHouseholdAccessBeforeQuerying() throws Exception {
        mvc.perform(get("/api/shopping-items/paged").with(user()).param("householdId", "foreign"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/expenses/paged").with(user()).param("householdId", "foreign"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/expenses/paged").with(user()).param("householdId", "a")
                .param("actingMemberId", "peer-a").param("filter", "my-debts"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(shopping, expensePages);
    }

    @Test
    void activeAdminDeactivatesMemberAndOnlyTheirOtherMembershipRetainsAccess() throws Exception {
        when(members.findByAuth0UserIdAndHouseholdId("auth0|peer", "a")).thenReturn(Optional.of(peerA));
        when(members.deactivateActiveMember(eq("me-a"), any(LocalDateTime.class))).thenAnswer(call -> {
            ReflectionTestUtils.setField(ownA, "status", MemberStatus.INACTIVE);
            ReflectionTestUtils.setField(ownA, "leftAt", call.getArgument(1));
            return 1L;
        });
        RequestPostProcessor admin = jwt().jwt(token -> token.subject("auth0|peer"));
        mvc.perform(put("/api/members/me-a/deactivate")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/members/me-a/deactivate").with(admin)).andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mvc.perform(put("/api/members/me-a/deactivate").with(admin)).andExpect(status().isConflict());
        verify(members, times(1)).deactivateActiveMember(eq("me-a"), any(LocalDateTime.class));
        verify(members, never()).deleteById(anyString());
        verify(chores).reopenAssignedOneTimeChores("a", "me-a");
        verify(chores, never()).save(any(Chore.class));
        verify(rotations).handleInactiveMember("a", "me-a");
        verifyNoInteractions(expenses, shares);

        mvc.perform(get("/api/households/a").with(user())).andExpect(status().isForbidden());
        when(households.findAllById(List.of("b"))).thenReturn(List.of(identified(new Household("WG B", "1", "ZH"), "b")));
        mvc.perform(get("/api/households").with(user())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains("b")));
        mvc.perform(get("/api/members/me-a").with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("me-a")).andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.leftAt").exists());
        mvc.perform(get("/api/members/me-b").with(user())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        Expense oldExpense = expense("historical", "me-a");
        ExpenseShare openDebt = share("open-debt", "historical", "me-a");
        when(expenses.findById("historical")).thenReturn(Optional.of(oldExpense));
        when(shares.findById("open-debt")).thenReturn(Optional.of(openDebt));
        mvc.perform(get("/api/expenses/historical").with(admin)).andExpect(status().isOk());
        mvc.perform(get("/api/expense-shares/open-debt").with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN")).andExpect(jsonPath("$.amountShare").value(5.0))
                .andExpect(jsonPath("$.memberId").value("me-a"));
        pay("open-debt", "me-a").andExpect(status().isForbidden());
        verify(shares, never()).save(any(ExpenseShare.class));
    }

    @Test
    void deactivationRequiresActiveAdminInTheSameWgAndCannotTargetAdmins() throws Exception {
        Member secondAdmin = member("admin-a", "a", "auth0|another-admin", MemberRole.ADMIN);
        Member secondMember = member("other-b", "b", "auth0|another-member", MemberRole.MEMBER);
        Member foreignMember = member("foreign-member", "foreign", "auth0|foreign", MemberRole.MEMBER);
        when(members.findById("admin-a")).thenReturn(Optional.of(secondAdmin));
        when(members.findById("other-b")).thenReturn(Optional.of(secondMember));
        when(members.findById("foreign-member")).thenReturn(Optional.of(foreignMember));
        when(members.findByAuth0UserIdAndHouseholdId("auth0|peer", "a")).thenReturn(Optional.of(peerA));
        RequestPostProcessor admin = jwt().jwt(token -> token.subject("auth0|peer"));
        mvc.perform(put("/api/members/other-b/deactivate").with(user())).andExpect(status().isForbidden());
        mvc.perform(put("/api/members/peer-a/deactivate").with(admin)).andExpect(status().isForbidden());
        mvc.perform(put("/api/members/admin-a/deactivate").with(admin)).andExpect(status().isForbidden());
        mvc.perform(put("/api/members/foreign-member/deactivate").with(admin)).andExpect(status().isForbidden());
        mvc.perform(put("/api/members/missing/deactivate").with(admin)).andExpect(status().isNotFound());
        ReflectionTestUtils.setField(peerA, "status", MemberStatus.INACTIVE);
        mvc.perform(put("/api/members/me-a/deactivate").with(admin)).andExpect(status().isForbidden());
        verify(members, never()).deactivateActiveMember(anyString(), any());
        verifyNoInteractions(chores, rotations);
    }

    @Test
    void inactiveMembersAreRejectedForNewAssignmentsAndExpenseShares() throws Exception {
        ReflectionTestUtils.setField(peerA, "status", MemberStatus.INACTIVE);
        when(chores.findById("chore")).thenReturn(Optional.of(chore("chore", "a")));
        mvc.perform(put("/api/chores/chore/assign").param("memberId", "peer-a").with(user()))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content(expenseRequest("me-a", "peer-a"))).andExpect(status().isBadRequest());
        verify(chores, never()).save(any(Chore.class));
        verifyNoInteractions(expenses, shares);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class MockTransactions {
        @Bean
        TransactionOperations testTransactions() {
            return TransactionOperations.withoutTransaction();
        }
    }

    @Test
    void householdsAreScopedAcrossAllOwnMemberships() throws Exception {
        Household a = identified(new Household("WG A", "A 1", "Winterthur"), "a");
        Household b = identified(new Household("WG B", "B 1", "Zurich"), "b");
        when(households.findAllById(List.of("a", "b"))).thenReturn(List.of(a, b));
        when(households.findById("b")).thenReturn(Optional.of(b));
        mvc.perform(get("/api/households").with(user())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains("a", "b")));
        mvc.perform(get("/api/households/b").with(user())).andExpect(status().isOk()).andExpect(jsonPath("$.id").value("b"));
        mvc.perform(get("/api/households/foreign").with(user())).andExpect(status().isForbidden());
        verify(households, never()).findById("foreign");
        verify(households, never()).findAll();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/households", "/api/members", "/api/chores", "/api/shopping-items",
            "/api/expenses", "/api/expense-shares"})
    void userWithoutMembershipsGetsEmptyListsWithoutBroadQueries(String path) throws Exception {
        mvc.perform(get(path).with(jwt().jwt(token -> token.subject("auth0|new"))))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        verifyNoInteractions(households, chores, shopping, expenses, shares);
        verify(members).findByAuth0UserId("auth0|new");
        verify(members, never()).findAll();
        verify(members, never()).findByHouseholdIdIn(any());
    }

    @Test
    void memberReadsPreserveRoleFilterAndDenyForeignIdsAndFilters() throws Exception {
        when(members.findByHouseholdIdAndRole("a", MemberRole.ADMIN)).thenReturn(List.of(peerA));
        mvc.perform(get("/api/members").param("role", "ADMIN").with(user())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains("peer-a")));
        mvc.perform(get("/api/members").param("householdId", "a").param("role", "ADMIN").with(user()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value("peer-a"));
        mvc.perform(get("/api/members/peer-a").with(user())).andExpect(status().isOk());
        mvc.perform(get("/api/members/other").with(user())).andExpect(status().isForbidden());
        mvc.perform(get("/api/members").param("householdId", "foreign").with(user())).andExpect(status().isForbidden());
        verify(members, never()).findByHouseholdId("foreign");
        verify(members, never()).findAll();
    }

    @Test
    void choreListFiltersAndAggregationStayWithinAuthorizedHouseholds() throws Exception {
        when(chores.findByHouseholdIdInAndStatus(List.of("a", "b"), ChoreStatus.OPEN))
                .thenReturn(List.of(chore("open-b", "b")));
        when(chores.findById("foreign-chore")).thenReturn(Optional.of(chore("foreign-chore", "foreign")));
        when(households.existsById("a")).thenReturn(true);
        when(chores.aggregateStatusByHouseholdId("a")).thenReturn(List.of());

        mvc.perform(get("/api/chores").param("status", "OPEN").with(user())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("open-b"));
        mvc.perform(get("/api/chores/foreign-chore").with(user())).andExpect(status().isForbidden());
        mvc.perform(get("/api/chores/aggregation/status").param("householdId", "a").with(user())).andExpect(status().isOk());
        mvc.perform(get("/api/chores/aggregation/status").param("householdId", "foreign").with(user()))
                .andExpect(status().isForbidden());
        verify(chores, never()).aggregateStatusByHouseholdId("foreign");
        verify(chores, never()).findAll();
    }

    @Test
    void pagedChoresInRealRequireActiveMembershipInTheRequestedHousehold() throws Exception {
        String path = "/api/chores/paged";
        PageRequest first = PageRequest.of(0, 5, Sort.by("deadline", "id"));
        when(chores.findByHouseholdId("a", first)).thenReturn(new PageImpl<>(List.of(chore("chore-a", "a")), first, 1));

        mvc.perform(get(path).param("householdId", "a")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).param("householdId", "foreign").with(user())).andExpect(status().isForbidden());
        mvc.perform(get(path).param("householdId", "a").with(user()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].householdId").value("a"));
        ReflectionTestUtils.setField(ownA, "status", MemberStatus.INACTIVE);
        mvc.perform(get(path).param("householdId", "a").with(user())).andExpect(status().isForbidden());

        verify(chores).findByHouseholdId("a", first);
        verifyNoMoreInteractions(chores);
    }

    @Test
    void pagedChoresInRealAcceptOnlyTheCallersMemberIdForThisHousehold() throws Exception {
        String path = "/api/chores/paged";
        PageRequest first = PageRequest.of(0, 5, Sort.by("deadline", "id"));
        Chore assigned = chore("own-chore", "a");
        assigned.setStatus(ChoreStatus.ASSIGNED);
        assigned.setAssignedMemberId("me-a");
        when(chores.findByHouseholdIdAndAssignedMemberId("a", "me-a", first))
                .thenReturn(new PageImpl<>(List.of(assigned), first, 1));

        mvc.perform(get(path).param("householdId", "a").param("assignedMemberId", "peer-a").with(user()))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).param("householdId", "a").param("assignedMemberId", "me-b").with(user()))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).param("householdId", "a").param("assignedMemberId", "me-a").with(user()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].assignedMemberId").value("me-a"));

        verify(chores).findByHouseholdIdAndAssignedMemberId("a", "me-a", first);
        verifyNoMoreInteractions(chores);
    }

    @Test
    void normalMemberCanCreateAndAssignChoreButOnlyAssigneeCanCompleteIt() throws Exception {
        when(households.existsById("a")).thenReturn(true);
        when(chores.save(any(Chore.class))).thenAnswer(call -> call.getArgument(0));
        Chore open = chore("chore", "a");
        when(chores.findById("chore")).thenReturn(Optional.of(open));
        mvc.perform(post("/api/chores").with(user()).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"WC","points":3,"deadline":"2026-11-29","householdId":"a"}
                """)).andExpect(status().isCreated());
        mvc.perform(post("/api/chores").with(user()).contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"WC","points":2,"deadline":"2026-11-29","householdId":"foreign"}
                """)).andExpect(status().isForbidden());
        mvc.perform(put("/api/chores/chore/assign").param("memberId", "me-b").with(user()))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/chores/chore/assign").param("memberId", "peer-a").with(user()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ASSIGNED"));
        mvc.perform(put("/api/chores/chore/complete").param("memberId", "peer-a").with(user()))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/chores/chore/complete").param("memberId", "me-a").with(user()))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/chores/chore/complete").param("memberId", "peer-a")
                .with(jwt().jwt(token -> token.subject("auth0|peer")))).andExpect(status().isForbidden());
        when(members.findByAuth0UserIdAndHouseholdId("auth0|peer", "a")).thenReturn(Optional.of(peerA));
        mvc.perform(put("/api/chores/chore/complete").param("memberId", "peer-a")
                .with(jwt().jwt(token -> token.subject("auth0|peer")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE")).andExpect(jsonPath("$.completedAt").exists());
        verify(chores, times(3)).save(any(Chore.class));
    }

    @Test
    void rotationRoutesCheckMembershipBeforeCallingExistingService() throws Exception {
        when(rotations.getRotations("a")).thenReturn(Optional.of(List.of()));
        ChoreRotation rotation = new ChoreRotation("a", "WC", 2, java.time.DayOfWeek.MONDAY,
                List.of("me-a", "peer-a"), DATE);
        when(rotations.createRotation(any())).thenReturn(Optional.of(rotation));
        mvc.perform(get("/api/chore-rotations").param("householdId", "foreign").with(user())).andExpect(status().isForbidden());
        mvc.perform(post("/api/chore-rotations").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"householdId\":\"foreign\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(rotations);
        mvc.perform(get("/api/chore-rotations").param("householdId", "a").with(user())).andExpect(status().isOk());
        mvc.perform(post("/api/chore-rotations").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"householdId\":\"a\"}")).andExpect(status().isCreated());
    }

    @Test
    void sharedShoppingAllowsOwnWgAndRejectsForeignIds() throws Exception {
        ShoppingItem a = identified(new ShoppingItem("Milk", "a"), "item-a");
        ShoppingItem foreign = identified(new ShoppingItem("Cake", "foreign"), "item-foreign");
        when(shopping.findById("item-a")).thenReturn(Optional.of(a));
        when(shopping.findById("item-foreign")).thenReturn(Optional.of(foreign));
        when(shopping.findByHouseholdIdIn(List.of("a", "b"))).thenReturn(List.of(a));
        when(shopping.save(any(ShoppingItem.class))).thenAnswer(call -> call.getArgument(0));
        when(households.existsById("b")).thenReturn(true);
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ShoppingItem.class)))
                .thenAnswer(call -> purchasedItem(a, call.getArgument(1))).thenReturn(null);

        mvc.perform(get("/api/shopping-items").with(user())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains("item-a")));
        mvc.perform(get("/api/shopping-items/item-foreign").with(user())).andExpect(status().isForbidden());
        mvc.perform(put("/api/shopping-items/item-foreign/buy").with(user())).andExpect(status().isForbidden());
        mvc.perform(post("/api/shopping-items").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Milk\",\"householdId\":\"foreign\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/shopping-items").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Milk\",\"householdId\":\"b\"}")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.points").value(1));
        mvc.perform(put("/api/shopping-items/item-a/buy").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"memberId\":\"peer-a\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("BOUGHT"))
                .andExpect(jsonPath("$.boughtByMemberId").value("me-a")).andExpect(jsonPath("$.boughtAt").exists());
        mvc.perform(put("/api/shopping-items/item-a/buy").with(user()))
                .andExpect(status().isBadRequest());
        ReflectionTestUtils.setField(ownA, "status", MemberStatus.INACTIVE);
        mvc.perform(put("/api/shopping-items/item-a/buy").with(user())).andExpect(status().isForbidden());
        verify(members, times(2)).touchActiveMember("me-a");
        verify(mongo, times(2)).findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(ShoppingItem.class));
        verify(shopping, never()).save(foreign);
        verify(shopping, never()).findAll();
    }

    @Test
    void realPurchaseWithoutABodyUsesTheActiveMemberFromTheToken() throws Exception {
        ShoppingItem item = identified(new ShoppingItem("Milk", "a"), "item-a");
        when(shopping.findById("item-a")).thenReturn(Optional.of(item));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ShoppingItem.class)))
                .thenAnswer(call -> purchasedItem(item, call.getArgument(1)));

        mvc.perform(put("/api/shopping-items/item-a/buy").with(user()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("item-a"))
                .andExpect(jsonPath("$.status").value("BOUGHT"))
                .andExpect(jsonPath("$.boughtByMemberId").value("me-a"))
                .andExpect(jsonPath("$.boughtAt").isString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "6", "-1", "2.5", "null", "\"3\""})
    void shoppingRejectsExplicitInvalidPoints(String points) throws Exception {
        when(households.existsById("a")).thenReturn(true);
        mvc.perform(post("/api/shopping-items").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Milk\",\"householdId\":\"a\",\"points\":" + points + "}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(shopping);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2", "1.5"})
    void choreCreationRejectsUnlistedAndFractionalPoints(String points) throws Exception {
        when(households.existsById("a")).thenReturn(true);
        mvc.perform(post("/api/chores").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"title":"WC","points":%s,"deadline":"2026-11-29","householdId":"a"}
                        """.formatted(points)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(chores);
    }

    @Test
    void scoreEndpointRequiresActiveMembershipBeforeCalculatingAnyScores() throws Exception {
        mvc.perform(get("/api/roomie-scores").param("householdId", "a")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/roomie-scores").with(user())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/roomie-scores").param("householdId", "foreign").with(user()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(scores);
        when(scores.getLeaderboard("a", "2026-11")).thenReturn(List.of(new RoomieScoreLeaderboardEntry(
                "me-a", "Anna", "a", "2026-11", 3, 2, 4, 9, 1, true)));
        mvc.perform(get("/api/roomie-scores").param("householdId", "a").param("month", "2026-11").with(user()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].totalScore").value(9))
                .andExpect(jsonPath("$[0].monthlyWinner").value(true));
        ReflectionTestUtils.setField(ownA, "status", MemberStatus.INACTIVE);
        mvc.perform(get("/api/roomie-scores").param("householdId", "a").with(user())).andExpect(status().isForbidden());
        verify(scores).getLeaderboard("a", "2026-11");
        verifyNoMoreInteractions(scores);
    }

    @Test
    void personalScoreBreakdownRejectsOtherMembersAndHouseholdsInReal() throws Exception {
        String path = "/api/roomie-scores/breakdown";
        mvc.perform(get(path).param("householdId", "a")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).with(user())).andExpect(status().isBadRequest());
        mvc.perform(get(path).param("householdId", " ").with(user())).andExpect(status().isBadRequest());
        mvc.perform(get(path).param("householdId", "a").param("memberId", " ").with(user()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(path).param("householdId", "foreign").with(user())).andExpect(status().isForbidden());
        mvc.perform(get(path).param("householdId", "a").param("memberId", "peer-a").with(user()))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).param("householdId", "a").param("memberId", "me-b").with(user()))
                .andExpect(status().isForbidden());
        ReflectionTestUtils.setField(ownA, "status", MemberStatus.INACTIVE);
        mvc.perform(get(path).param("householdId", "a").with(user())).andExpect(status().isForbidden());
        verifyNoInteractions(scores);
    }

    @Test
    void realBreakdownUsesTheAuthenticatedMemberAndReturnsIsoTimestamps() throws Exception {
        String path = "/api/roomie-scores/breakdown";
        var completion = new RoomieScoreBreakdown.Entry("chore:chore-1:completed",
                LocalDateTime.of(2026, 11, 28, 18, 30), "Küche putzen", RoomieScoreBreakdown.Category.CHORE,
                RoomieScoreBreakdown.Reason.CHORE_COMPLETED, 2);
        when(scores.getBreakdown("a", "me-a", "2026-11")).thenReturn(
                new RoomieScoreBreakdown("a", "me-a", "2026-11", 2, 0, 0, 2, List.of(completion)));
        mvc.perform(get(path).param("householdId", "a").param("month", "2026-11").with(user()))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {
                          "householdId": "a", "memberId": "me-a", "month": "2026-11",
                          "chorePoints": 2, "shoppingPoints": 0, "reliabilityPoints": 0, "totalScore": 2,
                          "entries": [{
                            "id": "chore:chore-1:completed", "occurredAt": "2026-11-28T18:30:00",
                            "title": "Küche putzen", "category": "CHORE", "reason": "CHORE_COMPLETED", "points": 2
                          }]
                        }
                        """));
        when(scores.getBreakdown("a", "me-a", null)).thenReturn(
                new RoomieScoreBreakdown("a", "me-a", "2026-12", 0, 0, 0, 0, List.of()));
        mvc.perform(get(path).param("householdId", "a").param("memberId", "me-a").with(user()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.entries").isEmpty());
        verify(scores).getBreakdown("a", "me-a", null);
    }

    @Test
    void expenseCreatorMustBeTheCallerAndParticipantsMustShareThatWg() throws Exception {
        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content(expenseRequest("peer-a", "peer-a"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content(expenseRequest("me-a", "me-b"))).andExpect(status().isBadRequest());
        verifyNoInteractions(expenses, shares);

        when(expenses.save(any(Expense.class))).thenReturn(expense("expense-a", "me-a"));
        mvc.perform(post("/api/expenses").with(user()).contentType(MediaType.APPLICATION_JSON)
                .content(expenseRequest("me-a", "peer-a"))).andExpect(status().isCreated());
        verify(shares).saveAll(argThat(values -> {
            var iterator = values.iterator();
            ExpenseShare initial = iterator.next();
            ExpenseShare next = iterator.next();
            return initial.getMemberId().equals("me-a") && initial.getAmountShare().equals(5.01)
                    && next.getMemberId().equals("peer-a") && next.getAmountShare().equals(5.0) && !iterator.hasNext();
        }));
    }

    @Test
    void expenseReadsUseCreatorHouseholdIncludingOtherCreatorsInOwnWg() throws Exception {
        Expense a = expense("expense-a", "peer-a");
        when(expenses.findByCreatedByMemberIdIn(List.of("me-a", "me-b", "peer-a"))).thenReturn(List.of(a));
        when(expenses.findByCreatedByMemberId("peer-a")).thenReturn(List.of(a));
        when(expenses.findById("expense-a")).thenReturn(Optional.of(a));
        when(expenses.findById("expense-foreign")).thenReturn(Optional.of(expense("expense-foreign", "other")));
        mvc.perform(get("/api/expenses").with(user())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("expense-a"));
        mvc.perform(get("/api/expenses").param("createdByMemberId", "peer-a").with(user()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].createdByMemberId").value("peer-a"));
        mvc.perform(get("/api/expenses/expense-a").with(user())).andExpect(status().isOk());
        mvc.perform(get("/api/expenses").param("createdByMemberId", "other").with(user())).andExpect(status().isForbidden());
        mvc.perform(get("/api/expenses/expense-foreign").with(user())).andExpect(status().isForbidden());
        verify(expenses, never()).findAll();
        verify(expenses).findByCreatedByMemberId("peer-a");
        verify(expenses, never()).findByCreatedByMemberId("other");
    }

    @Test
    void sharesValidateBothReferencesEvenWhenCallerBelongsToBothHouseholds() throws Exception {
        Expense a = expense("expense-a", "peer-a");
        Expense b = expense("expense-b", "me-b");
        ExpenseShare own = share("own", "expense-a", "me-a");
        ExpenseShare broken = share("broken", "expense-a", "me-b");
        when(expenses.findById("expense-a")).thenReturn(Optional.of(a));
        when(expenses.findByCreatedByMemberIdIn(Set.of("me-a", "me-b", "peer-a"))).thenReturn(List.of(a, b));
        when(shares.findByExpenseIdInAndMemberIdIn(Set.of("expense-a", "expense-b"), Set.of("me-a", "me-b", "peer-a")))
                .thenReturn(List.of(own, broken));
        when(shares.findByExpenseIdAndMemberId("expense-a", "me-a")).thenReturn(List.of(own));
        when(shares.findById("broken")).thenReturn(Optional.of(broken));
        mvc.perform(get("/api/expense-shares").with(user())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains("own")));
        mvc.perform(get("/api/expense-shares").with(user()).param("expenseId", "expense-a").param("memberId", "me-a"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value("own"));
        mvc.perform(get("/api/expense-shares").with(user()).param("expenseId", "expense-a").param("memberId", "me-b"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/expense-shares/broken").with(user())).andExpect(status().isForbidden());
        verify(shares, never()).findAll();
        verify(shares, never()).findByExpenseIdAndMemberId("expense-a", "me-b");
    }

    @Test
    void onlyShareOwnerCanPayAndPaidAtIsPreserved() throws Exception {
        when(expenses.findById("expense-a")).thenReturn(Optional.of(expense("expense-a", "peer-a")));
        ExpenseShare own = share("own", "expense-a", "me-a");
        ExpenseShare peer = share("peer", "expense-a", "peer-a");
        when(shares.findById("own")).thenReturn(Optional.of(own));
        when(shares.findById("peer")).thenReturn(Optional.of(peer));
        when(shares.save(any(ExpenseShare.class))).thenAnswer(call -> call.getArgument(0));
        mvc.perform(get("/api/expense-shares/peer").with(user())).andExpect(status().isOk());
        pay("peer", "peer-a").andExpect(status().isForbidden());
        pay("peer", "me-a").andExpect(status().isForbidden());
        pay("own", "me-b").andExpect(status().isForbidden());
        verify(shares, never()).save(any(ExpenseShare.class));
        pay("own", "me-a").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paidAt").exists());
        pay("own", "me-a").andExpect(status().isBadRequest());
        verify(shares, times(1)).save(own);
    }

    @Test
    void paymentAggregationRequiresMembershipAndOnlyUsesExpenseIdsFromTheSameWg() throws Exception {
        when(expenses.findByCreatedByMemberIdIn(List.of("me-a", "peer-a")))
                .thenReturn(List.of(expense("expense-a", "peer-a")));
        ExpenseSharePaymentAggregationDTO total = new ExpenseSharePaymentAggregationDTO();
        ReflectionTestUtils.setField(total, "id", "OPEN");
        ReflectionTestUtils.setField(total, "totalAmount", 10.01);
        when(shares.aggregatePaymentsByMemberIdInExpenses("peer-a", List.of("expense-a"))).thenReturn(List.of(total));
        mvc.perform(get("/api/expense-shares/aggregation/payments").with(user()).param("memberId", "other"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(expenses, shares);
        mvc.perform(get("/api/expense-shares/aggregation/payments").with(user()).param("memberId", "peer-a"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].totalAmount").value(10.01));
        verify(shares, never()).aggregatePaymentsByMemberId(anyString());
    }

    private org.springframework.test.web.servlet.ResultActions pay(String shareId, String memberId) throws Exception {
        return mvc.perform(put("/api/expense-shares/" + shareId + "/pay").with(user())
                .contentType(MediaType.APPLICATION_JSON).content("{\"memberId\":\"" + memberId + "\"}"));
    }

    private ShoppingItem purchasedItem(ShoppingItem item, Update update) {
        var purchase = update.getUpdateObject().get("$set", org.bson.Document.class);
        ShoppingItem bought = identified(new ShoppingItem(item.getName(), item.getHouseholdId()), item.getId());
        bought.setStatus(purchase.get("status", ShoppingItemStatus.class));
        ReflectionTestUtils.setField(bought, "boughtByMemberId", purchase.get("boughtByMemberId"));
        ReflectionTestUtils.setField(bought, "boughtAt", purchase.get("boughtAt"));
        return bought;
    }

    private RequestPostProcessor user() {
        return jwt().jwt(token -> token.subject(SUBJECT));
    }

    private RequestPostProcessor superAdmin() {
        return jwt().jwt(token -> token.subject("auth0|super-admin"));
    }

    private String expenseRequest(String creator, String participant) {
        return """
                {"title":"Groceries","amount":10.01,"date":"2026-11-29",
                 "createdByMemberId":"%s","memberIds":["me-a","%s"]}
                """.formatted(creator, participant);
    }

    private Member member(String id, String householdId, String subject, MemberRole role) {
        return identified(Member.linkedToAuth0(id, "test@example.org", householdId, subject, role), id);
    }

    private Chore chore(String id, String householdId) {
        return identified(new Chore("WC", 2, DATE, householdId), id);
    }

    private Expense expense(String id, String creator) {
        return new Expense(id, "Groceries", 10.01, DATE, null, "", creator);
    }

    private ExpenseShare share(String id, String expense, String member) {
        return identified(new ExpenseShare(expense, member, 5.0), id);
    }

    private <T> T identified(T model, String id) {
        ReflectionTestUtils.setField(model, "id", id);
        return model;
    }
}
