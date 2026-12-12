package ch.zhaw.roomies.controller;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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

    @GetMapping("/paged")
    public Page<Chore> getPagedChores(
            @RequestParam String householdId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String assignedMemberId,
            @RequestParam(defaultValue = "1") int pageNumber,
            @RequestParam(defaultValue = "5") int pageSize) {
        if (householdId.isBlank() || pageNumber < 1 || pageSize < 1 || pageSize > 50
                || (assignedMemberId != null && assignedMemberId.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid household, member or page parameters.");
        }
        ChoreStatus choreStatus;
        try {
            choreStatus = status == null ? null : ChoreStatus.valueOf(status);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid chore status.");
        }

        if (assignedMemberId == null) {
            access.checkMembership(householdId);
        } else if (access.isReal()) {
            access.requireActingMember(householdId, assignedMemberId);
        } else {
            access.requireSameHousehold(access.memberById(assignedMemberId), householdId);
        }

        Sort sort = Sort.by(Chore::getDeadline, Chore::getId);
        Pageable page = PageRequest.of(pageNumber - 1, pageSize, sort);
        if (page.getOffset() <= Integer.MAX_VALUE) {
            return findChorePage(householdId, choreStatus, assignedMemberId, page);
        }
        // MongoDB's find cursor uses a 32-bit skip. Read at most one row to obtain the filtered total.
        long total = findChorePage(householdId, choreStatus, assignedMemberId, PageRequest.of(0, 1, sort))
                .getTotalElements();
        if (page.getOffset() < total) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page offset is too large.");
        }
        return new PageImpl<>(List.of(), page, total);
    }

    private Page<Chore> findChorePage(String householdId, ChoreStatus status, String assignedMemberId, Pageable page) {
        if (assignedMemberId == null) {
            return status == null ? choreRepository.findByHouseholdId(householdId, page)
                    : choreRepository.findByHouseholdIdAndStatus(householdId, status, page);
        }
        return status == null ? choreRepository.findByHouseholdIdAndAssignedMemberId(householdId, assignedMemberId, page)
                : choreRepository.findByHouseholdIdAndStatusAndAssignedMemberId(householdId, status, assignedMemberId, page);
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
