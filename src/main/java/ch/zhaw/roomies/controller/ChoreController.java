package ch.zhaw.roomies.controller;

import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ch.zhaw.roomies.model.Chore;
import ch.zhaw.roomies.model.ChoreCreateDTO;
import ch.zhaw.roomies.model.ChoreStatus;
import ch.zhaw.roomies.model.ChoreStatusAggregationDTO;
import ch.zhaw.roomies.repository.ChoreRepository;
import ch.zhaw.roomies.service.ChoreService;
import ch.zhaw.roomies.service.HouseholdAccessService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/chores")
@RequiredArgsConstructor
public class ChoreController {
    private final ChoreService choreService;
    private final ChoreRepository choreRepository;
    private final HouseholdAccessService access;

    @GetMapping("/aggregation/status")
    public ResponseEntity<List<ChoreStatusAggregationDTO>> getStatusAggregation(@RequestParam String householdId) {
        access.checkMembership(householdId);
        try {
            Optional<List<ChoreStatusAggregationDTO>> aggregation = choreService.getStatusAggregation(householdId);
            if (aggregation.isPresent()) {
                return new ResponseEntity<>(aggregation.get(), HttpStatus.OK);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }

    @PostMapping
    public ResponseEntity<Chore> createChore(@RequestBody ChoreCreateDTO choreDTO) {
        access.checkMembership(choreDTO.getHouseholdId());
        try {
            Optional<Chore> chore = choreService.createChore(choreDTO.getTitle(), choreDTO.getPoints(),
                    choreDTO.getDeadline(), choreDTO.getHouseholdId(), choreDTO.getNotes());
            if (chore.isPresent()) {
                return new ResponseEntity<>(chore.get(), HttpStatus.CREATED);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping
    public ResponseEntity<List<Chore>> getAllChores(
            @RequestParam(required = false) String householdId,
            @RequestParam(required = false) String status) {
        ChoreStatus choreStatus = null;
        if (status != null) {
            try {
                choreStatus = ChoreStatus.valueOf(status);
            } catch (IllegalArgumentException e) {
                return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
            }
        }

        if (access.isReal()) {
            if (householdId == null) {
                List<String> ids = access.householdIds();
                if (ids.isEmpty()) {
                    return ResponseEntity.ok(List.of());
                }
                return ResponseEntity.ok(choreStatus == null ? choreRepository.findByHouseholdIdIn(ids)
                        : choreRepository.findByHouseholdIdInAndStatus(ids, choreStatus));
            }
            access.requireMember(householdId);
        }
        List<Chore> chores;
        if (householdId != null && choreStatus != null) {
            chores = choreRepository.findByHouseholdIdAndStatus(householdId, choreStatus);
        } else if (householdId != null) {
            chores = choreRepository.findByHouseholdId(householdId);
        } else if (choreStatus != null) {
            chores = choreRepository.findByStatus(choreStatus);
        } else {
            chores = choreRepository.findAll();
        }

        return new ResponseEntity<>(chores, HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Chore> getChoreById(@PathVariable String id) {
        Optional<Chore> chore = choreRepository.findById(id);
        if (chore.isPresent()) {
            access.checkMembership(chore.get().getHouseholdId());
            return new ResponseEntity<>(chore.get(), HttpStatus.OK);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }

    @PutMapping("/{id}/assign")
    public ResponseEntity<Chore> assignChore(@PathVariable String id, @RequestParam String memberId) {
        if (access.isReal()) {
            String householdId = findChore(id).getHouseholdId();
            access.requireMember(householdId);
            access.requireSameHousehold(access.memberById(memberId), householdId);
        }
        try {
            Optional<Chore> chore = choreService.assignChore(id, memberId);
            if (chore.isPresent()) {
                return new ResponseEntity<>(chore.get(), HttpStatus.OK);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }

    @PutMapping("/{id}/complete")
    public ResponseEntity<Chore> completeChore(@PathVariable String id, @RequestParam String memberId) {
        if (access.isReal()) {
            Chore chore = findChore(id);
            access.requireActingMember(chore.getHouseholdId(), memberId);
            if (!memberId.equals(chore.getAssignedMemberId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
        }
        try {
            Optional<Chore> chore = choreService.completeChore(id, memberId);
            if (chore.isPresent()) {
                return new ResponseEntity<>(chore.get(), HttpStatus.OK);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }

    private Chore findChore(String id) {
        return choreRepository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
