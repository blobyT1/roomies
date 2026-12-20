package ch.zhaw.roomies.controller;

import ch.zhaw.roomies.model.Household;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.MemberRole;
import ch.zhaw.roomies.model.MemberStatus;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/super-admin/households")
@ConditionalOnProperty(name = "roomies.mode", havingValue = "REAL")
@RequiredArgsConstructor
public class SuperAdminController {
    private final HouseholdRepository households;
    private final MemberRepository members;

    @GetMapping
    public ResponseEntity<List<HouseholdOption>> households() {
        var result = households.findAll(Sort.by(Household::getName, Household::getId)).stream()
                .map(household -> new HouseholdOption(household.getId(), household.getName(), household.getPlace())).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    @GetMapping("/{id}/members")
    public ResponseEntity<List<MemberOption>> members(@PathVariable String id) {
        if (!households.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Household not found.");
        }
        var result = members.findByHouseholdId(id).stream()
                .map(member -> new MemberOption(member.getId(), member.getName(), member.getRole(), member.getStatus())).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    public record HouseholdOption(String id, String name, String place) {}
    public record MemberOption(String id, String name, MemberRole role, MemberStatus status) {}
}
