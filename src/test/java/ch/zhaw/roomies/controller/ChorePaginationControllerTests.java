package ch.zhaw.roomies.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.service.ChoreService;
import ch.zhaw.roomies.service.HouseholdAccessService;

@WebMvcTest(controllers = ChoreController.class,
        properties = {"ROOMIES_MODE=DEMO", "ROOMIES_DB_NAME=Roomies", "ROOMIES_DEMO_SUB=auth0|demo-user",
                "AUTH0_DOMAIN=roomies-test.invalid", "AUTH0_AUDIENCE=https://api.roomies.example"})
@Import({SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, HouseholdAccessService.class})
class ChorePaginationControllerTests {
    private static final String PATH = "/api/chores/paged";
    private static final Sort SORT = Sort.by("deadline", "id");

    @Autowired private MockMvc mvc;
    @MockitoBean private ChoreService choreService;
    @MockitoBean private ChoreRepository chores;
    @MockitoBean private MemberRepository members;
    @MockitoBean private JwtDecoder decoder;

    @Test
    void defaultRequestReturnsTheFirstPageWithStandardMetadata() throws Exception {
        PageRequest first = PageRequest.of(0, 5, SORT);
        var ordered = List.of(chore("a", ChoreStatus.OPEN, null), chore("b", ChoreStatus.DONE, "demo-member"));
        when(chores.findByHouseholdId("wg", first)).thenReturn(new PageImpl<>(ordered, first, 2));

        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("a"))
                .andExpect(jsonPath("$.content[1].id").value("b"))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(true));

        verify(chores).findByHouseholdId("wg", first);
        verifyNoMoreInteractions(chores);
    }

    @ParameterizedTest
    @EnumSource(ChoreStatus.class)
    void statusFilterUsesThePagedStatusQuery(ChoreStatus status) throws Exception {
        PageRequest first = PageRequest.of(0, 5, SORT);
        when(chores.findByHouseholdIdAndStatus("wg", status, first))
                .thenReturn(new PageImpl<>(List.of(chore("a", status, null)), first, 1));

        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg").param("status", status.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value(status.name()));

        verify(chores).findByHouseholdIdAndStatus("wg", status, first);
    }

    @Test
    void demoCanFilterByAFakeMemberInTheRequestedHousehold() throws Exception {
        loadDemoMember("wg");
        PageRequest first = PageRequest.of(0, 5, SORT);
        when(chores.findByHouseholdIdAndAssignedMemberId("wg", "demo-member", first))
                .thenReturn(new PageImpl<>(List.of(chore("a", ChoreStatus.ASSIGNED, "demo-member")), first, 1));

        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg").param("assignedMemberId", "demo-member"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].assignedMemberId").value("demo-member"));

        verify(chores).findByHouseholdIdAndAssignedMemberId("wg", "demo-member", first);
    }

    @Test
    void combinedFiltersApplyToTheRequestedSecondPageAndTotal() throws Exception {
        loadDemoMember("wg");
        PageRequest second = PageRequest.of(1, 2, SORT);
        when(chores.findByHouseholdIdAndStatusAndAssignedMemberId("wg", ChoreStatus.ASSIGNED, "demo-member", second))
                .thenReturn(new PageImpl<>(List.of(chore("c", ChoreStatus.ASSIGNED, "demo-member"),
                        chore("d", ChoreStatus.ASSIGNED, "demo-member")), second, 5));

        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg").param("status", "ASSIGNED")
                .param("assignedMemberId", "demo-member").param("pageNumber", "2").param("pageSize", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("c"))
                .andExpect(jsonPath("$.number").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(false));

        verify(chores).findByHouseholdIdAndStatusAndAssignedMemberId("wg", ChoreStatus.ASSIGNED, "demo-member", second);
    }

    @ParameterizedTest
    @CsvSource({"1, 0, 0", "6, 25, 5"})
    void emptyResultsAndOutOfRangePagesAreSuccessful(int pageNumber, int totalElements, int totalPages) throws Exception {
        PageRequest page = PageRequest.of(pageNumber - 1, 5, SORT);
        when(chores.findByHouseholdId("wg", page)).thenReturn(new PageImpl<>(List.of(), page, totalElements));

        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg").param("pageNumber", String.valueOf(pageNumber)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.number").value(pageNumber - 1))
                .andExpect(jsonPath("$.totalElements").value(totalElements))
                .andExpect(jsonPath("$.totalPages").value(totalPages))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void hugeOutOfRangePageRetainsTheTotalWithoutOverflowingMongoSkip() throws Exception {
        PageRequest countPage = PageRequest.of(0, 1, SORT);
        when(chores.findByHouseholdId("wg", countPage))
                .thenReturn(new PageImpl<>(List.of(chore("a", ChoreStatus.OPEN, null)), countPage, 25));

        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg")
                .param("pageNumber", String.valueOf(Integer.MAX_VALUE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.number").value(Integer.MAX_VALUE - 1))
                .andExpect(jsonPath("$.totalElements").value(25));

        verify(chores).findByHouseholdId("wg", countPage);
        verifyNoMoreInteractions(chores);
    }

    @ParameterizedTest
    @CsvSource({"pageNumber, 0", "pageNumber, abc", "pageSize, 0", "pageSize, 51", "status, IN_PROGRESS",
            "status, ''", "assignedMemberId, ' '"})
    void invalidQueryParametersAreRejectedBeforeQuerying(String name, String value) throws Exception {
        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg").param(name, value))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(chores, members);
    }

    @Test
    void householdIdIsRequiredAndMustNotBeBlank() throws Exception {
        mvc.perform(get(PATH).with(demoUser())).andExpect(status().isBadRequest());
        mvc.perform(get(PATH).with(demoUser()).param("householdId", " ")).andExpect(status().isBadRequest());
        verifyNoInteractions(chores);
    }

    @Test
    void demoRejectsFakeMembersFromAnotherHousehold() throws Exception {
        loadDemoMember("another-wg");

        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg").param("assignedMemberId", "demo-member"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(chores);
    }

    @Test
    void demoKeepsTheConfiguredAuth0SubjectRestriction() throws Exception {
        mvc.perform(get(PATH).with(jwt().jwt(token -> token.subject("auth0|another-user"))).param("householdId", "wg"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(chores);
    }

    private void loadDemoMember(String householdId) {
        Member member = new Member("Demo member", "demo-member@example.org", householdId);
        setField(member, "id", "demo-member");
        when(members.findById("demo-member")).thenReturn(Optional.of(member));
    }

    private Chore chore(String id, ChoreStatus status, String memberId) {
        return new Chore(id, "Vacuum", 1, LocalDate.of(2026, 12, 3), "", status, "wg", memberId, null, null);
    }

    private RequestPostProcessor demoUser() {
        return jwt().jwt(token -> token.subject("auth0|demo-user"));
    }
}
