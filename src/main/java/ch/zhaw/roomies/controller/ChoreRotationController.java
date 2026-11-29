package ch.zhaw.roomies.controller;

import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ch.zhaw.roomies.model.ChoreRotation;
import ch.zhaw.roomies.model.ChoreRotationCreateDTO;
import ch.zhaw.roomies.service.ChoreRotationService;
import ch.zhaw.roomies.service.HouseholdAccessService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/chore-rotations")
@RequiredArgsConstructor
public class ChoreRotationController {
    private final ChoreRotationService choreRotationService;
    private final HouseholdAccessService access;

    @PostMapping
    public ResponseEntity<ChoreRotation> createRotation(@RequestBody ChoreRotationCreateDTO dto) {
        access.checkMembership(dto.getHouseholdId());
        try {
            Optional<ChoreRotation> rotation = choreRotationService.createRotation(dto);
            return rotation.map(value -> new ResponseEntity<>(value, HttpStatus.CREATED))
                    .orElseGet(() -> new ResponseEntity<>(HttpStatus.NOT_FOUND));
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping
    public ResponseEntity<List<ChoreRotation>> getRotations(@RequestParam String householdId) {
        access.checkMembership(householdId);
        try {
            Optional<List<ChoreRotation>> rotations = choreRotationService.getRotations(householdId);
            return rotations.map(value -> new ResponseEntity<>(value, HttpStatus.OK))
                    .orElseGet(() -> new ResponseEntity<>(HttpStatus.NOT_FOUND));
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }
}
