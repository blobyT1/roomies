package ch.zhaw.roomies.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.RoomieScoreBreakdown;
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
        requireHouseholdId(householdId);
        access.checkMembership(householdId);
        return service.getLeaderboard(householdId, month);
    }

    @GetMapping("/breakdown")
    public RoomieScoreBreakdown getBreakdown(@RequestParam String householdId,
            @RequestParam(required = false) String month, @RequestParam(required = false) String memberId) {
        requireHouseholdId(householdId);
        if (memberId != null && memberId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member ID must not be blank.");
        }
        Member member;
        if (access.isReal()) {
            member = access.requireMember(householdId);
            if (memberId != null && !memberId.equals(member.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
        } else {
            member = access.memberById(memberId);
            access.requireSameHousehold(member, householdId);
        }
        return service.getBreakdown(householdId, member.getId(), month);
    }

    private static void requireHouseholdId(String householdId) {
        if (householdId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Household ID is required.");
        }
    }
}
