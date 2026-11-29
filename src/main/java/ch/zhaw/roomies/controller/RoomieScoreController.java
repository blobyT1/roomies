package ch.zhaw.roomies.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.RoomieScoreLeaderboardEntry;
import ch.zhaw.roomies.service.HouseholdAccessService;
import ch.zhaw.roomies.service.RoomieScoreService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/roomie-scores")
@RequiredArgsConstructor
public class RoomieScoreController {
    private final HouseholdAccessService access;
    private final RoomieScoreService service;

    @GetMapping
    public List<RoomieScoreLeaderboardEntry> getLeaderboard(@RequestParam String householdId,
            @RequestParam(required = false) String month) {
        if (householdId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Household ID is required.");
        }
        access.checkMembership(householdId);
        return service.getLeaderboard(householdId, month);
    }
}
