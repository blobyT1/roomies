package ch.zhaw.roomies.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreRotation;
import ch.zhaw.roomies.model.ChoreRotationCreateDTO;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.service.ChoreRotationService;
import ch.zhaw.roomies.service.ChoreService;
import ch.zhaw.roomies.service.HouseholdAccessService;

class ChoreRotationControllerTests {
    private final ChoreRotationService rotations = mock(ChoreRotationService.class);
    private final ChoreService chores = mock(ChoreService.class);
    private final ChoreRepository choreRepository = mock(ChoreRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var demoAccess = mock(HouseholdAccessService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ChoreRotationController(rotations, demoAccess),
                new ChoreController(chores, choreRepository, demoAccess)).build();
    }

    @Test
    void postBindsOrderedMembersAndOptionalNotesAndReturnsCreated() throws Exception {
        ChoreRotation result = new ChoreRotation("wg", "Clean WC", 2, DayOfWeek.MONDAY,
                List.of("anna", "luca"), LocalDate.of(2026, 11, 30));
        when(rotations.createRotation(any())).thenReturn(Optional.of(result));
        mvc.perform(post("/api/chore-rotations").contentType(MediaType.APPLICATION_JSON).content(validRequest()))
                .andExpect(status().isCreated());
        ArgumentCaptor<ChoreRotationCreateDTO> captor = ArgumentCaptor.forClass(ChoreRotationCreateDTO.class);
        verify(rotations).createRotation(captor.capture());
        assertEquals(List.of("anna", "luca"), captor.getValue().getMemberIds());
        assertEquals("", captor.getValue().getNotes());
        assertEquals(DayOfWeek.MONDAY, captor.getValue().getWeekday());
    }

    @Test
    void postMapsInvalidDataTo400AndUnknownReferencesTo404() throws Exception {
        when(rotations.createRotation(any())).thenThrow(new IllegalArgumentException("Invalid"));
        mvc.perform(post("/api/chore-rotations").contentType(MediaType.APPLICATION_JSON).content(validRequest()))
                .andExpect(status().isBadRequest());
        doReturn(Optional.empty()).when(rotations).createRotation(any());
        mvc.perform(post("/api/chore-rotations").contentType(MediaType.APPLICATION_JSON).content(validRequest()))
                .andExpect(status().isNotFound());
    }

    @Test
    void postRejectsUnknownWeekdayAndMissingBodyBeforeCallingService() throws Exception {
        mvc.perform(post("/api/chore-rotations").contentType(MediaType.APPLICATION_JSON)
                .content(validRequest().replace("MONDAY", "FUNDAY"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/chore-rotations").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(rotations);
    }

    @Test
    void getRequiresHouseholdAndMapsEmptyMissingAndInvalidCases() throws Exception {
        when(rotations.getRotations("wg")).thenReturn(Optional.of(List.of()));
        when(rotations.getRotations("missing")).thenReturn(Optional.empty());
        when(rotations.getRotations(" ")).thenThrow(new IllegalArgumentException("Required"));
        mvc.perform(get("/api/chore-rotations").param("householdId", "wg"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/chore-rotations").param("householdId", "missing"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/chore-rotations").param("householdId", " "))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/chore-rotations")).andExpect(status().isBadRequest());
    }

    @Test
    void existingChoreReadsFiltersAndAggregationRemainAvailable() throws Exception {
        when(choreRepository.findAll()).thenReturn(List.of());
        when(choreRepository.findByHouseholdId("wg")).thenReturn(List.of());
        when(choreRepository.findByStatus(ChoreStatus.ASSIGNED)).thenReturn(List.of());
        when(choreRepository.findByHouseholdIdAndStatus("wg", ChoreStatus.DONE)).thenReturn(List.of());
        when(choreRepository.findById("missing")).thenReturn(Optional.empty());
        when(chores.getStatusAggregation("wg")).thenReturn(Optional.of(List.of()));
        mvc.perform(get("/api/chores")).andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/chores").param("householdId", "wg")).andExpect(status().isOk());
        mvc.perform(get("/api/chores").param("status", "ASSIGNED")).andExpect(status().isOk());
        mvc.perform(get("/api/chores").param("householdId", "wg").param("status", "DONE"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/chores").param("status", "INVALID")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/chores/missing")).andExpect(status().isNotFound());
        mvc.perform(get("/api/chores/aggregation/status").param("householdId", "wg"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(choreRepository).findByHouseholdIdAndStatus("wg", ChoreStatus.DONE);
        verify(chores).getStatusAggregation("wg");
    }

    @Test
    void existingCreateAssignAndCompleteStillUseSameRoutesAndQueryParameter() throws Exception {
        Chore chore = new Chore("Vacuum", 1, LocalDate.of(2026, 11, 30), "wg");
        when(chores.createChore("Vacuum", 1, LocalDate.of(2026, 11, 30), "wg", ""))
                .thenReturn(Optional.of(chore));
        when(chores.assignChore("chore", "anna")).thenReturn(Optional.of(chore));
        when(chores.completeChore("chore", "anna")).thenReturn(Optional.of(chore));
        mvc.perform(post("/api/chores").contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"Vacuum","points":1,"deadline":"2026-11-30","householdId":"wg"}
                """)).andExpect(status().isCreated());
        mvc.perform(put("/api/chores/chore/assign").param("memberId", "anna")).andExpect(status().isOk());
        mvc.perform(put("/api/chores/chore/complete").param("memberId", "anna")).andExpect(status().isOk());
        verify(chores).assignChore("chore", "anna");
        verify(chores).completeChore("chore", "anna");
    }

    private String validRequest() {
        return """
                {"title":"Clean WC","points":2,"householdId":"wg","weekday":"MONDAY",
                 "memberIds":["anna","luca"]}
                """;
    }
}
