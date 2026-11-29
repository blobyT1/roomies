package ch.zhaw.roomies.controller;

import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ch.zhaw.roomies.model.Household;
import ch.zhaw.roomies.model.HouseholdCreateDTO;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.service.HouseholdAccessService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/households")
@RequiredArgsConstructor
public class HouseholdController {
    private final HouseholdRepository householdRepository;
    private final HouseholdAccessService access;

    @PostMapping
    public ResponseEntity<Household> createHousehold(@RequestBody HouseholdCreateDTO householdDTO) {
        if (householdDTO.getName() == null || householdDTO.getName().isBlank()
                || householdDTO.getAddress() == null || householdDTO.getAddress().isBlank()
                || householdDTO.getPlace() == null || householdDTO.getPlace().isBlank()) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }

        Household household = new Household(householdDTO.getName(), householdDTO.getAddress(), householdDTO.getPlace());
        Household savedHousehold = householdRepository.save(household);
        return new ResponseEntity<>(savedHousehold, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<Household>> getAllHouseholds() {
        List<Household> households;
        if (access.isReal()) {
            var ids = access.householdIds();
            households = ids.isEmpty() ? List.of() : householdRepository.findAllById(ids);
        } else {
            households = householdRepository.findAll();
        }
        return new ResponseEntity<>(households, HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Household> getHouseholdById(@PathVariable String id) {
        access.checkMembership(id);
        Optional<Household> household = householdRepository.findById(id);
        if (household.isPresent()) {
            return new ResponseEntity<>(household.get(), HttpStatus.OK);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }
}
