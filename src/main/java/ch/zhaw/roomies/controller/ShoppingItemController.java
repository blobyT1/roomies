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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemCreateDTO;
import ch.zhaw.roomies.model.ShoppingItemStatus;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.ShoppingItemRepository;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/shopping-items")
@RequiredArgsConstructor
public class ShoppingItemController {
    
    private final ShoppingItemRepository shoppingItemRepository;
    private final HouseholdRepository householdRepository;

    @PostMapping
    public ResponseEntity<ShoppingItem> createShoppingItem(@RequestBody ShoppingItemCreateDTO shoppingItemDTO) {
        if (shoppingItemDTO.getName() == null || shoppingItemDTO.getName().isBlank()
                || shoppingItemDTO.getHouseholdId() == null || shoppingItemDTO.getHouseholdId().isBlank()) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }

        if (!householdRepository.existsById(shoppingItemDTO.getHouseholdId())) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }

        ShoppingItem shoppingItem = new ShoppingItem(shoppingItemDTO.getName(), shoppingItemDTO.getHouseholdId());
        shoppingItem.setQuantity(shoppingItemDTO.getQuantity());
        shoppingItem.setNotes(shoppingItemDTO.getNotes() == null ? "" : shoppingItemDTO.getNotes());

        ShoppingItem savedShoppingItem = shoppingItemRepository.save(shoppingItem);
        return new ResponseEntity<>(savedShoppingItem, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<ShoppingItem>> getAllShoppingItems(
            @RequestParam(required = false) String householdId,
            @RequestParam(required = false) String status) {
        ShoppingItemStatus itemStatus = null;
        if (status != null) {
            try {
                itemStatus = ShoppingItemStatus.valueOf(status);
            } catch (IllegalArgumentException e) {
                return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
            }
        }

        List<ShoppingItem> shoppingItems;
        if (householdId != null && itemStatus != null) {
            shoppingItems = shoppingItemRepository.findByHouseholdIdAndStatus(householdId, itemStatus);
        } else if (householdId != null) {
            shoppingItems = shoppingItemRepository.findByHouseholdId(householdId);
        } else if (itemStatus != null) {
            shoppingItems = shoppingItemRepository.findByStatus(itemStatus);
        } else {
            shoppingItems = shoppingItemRepository.findAll();
        }

        return new ResponseEntity<>(shoppingItems, HttpStatus.OK);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ShoppingItem> getShoppingItemById(@PathVariable String id) {
        Optional<ShoppingItem> shoppingItem = shoppingItemRepository.findById(id);
        if (shoppingItem.isPresent()) {
            return new ResponseEntity<>(shoppingItem.get(), HttpStatus.OK);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }
}
