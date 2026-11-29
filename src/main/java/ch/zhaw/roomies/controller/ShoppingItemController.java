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

import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemCreateDTO;
import ch.zhaw.roomies.model.ShoppingItemStatus;
import ch.zhaw.roomies.repository.ShoppingItemRepository;
import ch.zhaw.roomies.service.ShoppingItemService;
import ch.zhaw.roomies.service.HouseholdAccessService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/shopping-items")
@RequiredArgsConstructor
public class ShoppingItemController {

    private final ShoppingItemRepository shoppingItemRepository;
    private final ShoppingItemService shoppingItemService;
    private final HouseholdAccessService access;

    @PostMapping
    public ResponseEntity<ShoppingItem> createShoppingItem(@RequestBody ShoppingItemCreateDTO shoppingItemDTO) {
        access.checkMembership(shoppingItemDTO.getHouseholdId());
        try {
            Optional<ShoppingItem> shoppingItem = shoppingItemService.createShoppingItem(
                    shoppingItemDTO.getName(), shoppingItemDTO.getQuantity(),
                    shoppingItemDTO.getNotes(), shoppingItemDTO.getHouseholdId());
            if (shoppingItem.isPresent()) {
                return new ResponseEntity<>(shoppingItem.get(), HttpStatus.CREATED);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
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

        if (access.isReal()) {
            if (householdId == null) {
                List<String> ids = access.householdIds();
                if (ids.isEmpty()) {
                    return ResponseEntity.ok(List.of());
                }
                return ResponseEntity.ok(itemStatus == null ? shoppingItemRepository.findByHouseholdIdIn(ids)
                        : shoppingItemRepository.findByHouseholdIdInAndStatus(ids, itemStatus));
            }
            access.requireMember(householdId);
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
            access.checkMembership(shoppingItem.get().getHouseholdId());
            return new ResponseEntity<>(shoppingItem.get(), HttpStatus.OK);
        } else {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }

    @PutMapping("/{id}/buy")
    public ResponseEntity<ShoppingItem> buyShoppingItem(@PathVariable String id) {
        if (access.isReal()) {
            ShoppingItem item = shoppingItemRepository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            access.requireMember(item.getHouseholdId());
        }
        try {
            Optional<ShoppingItem> shoppingItem = shoppingItemService.buyShoppingItem(id);
            if (shoppingItem.isPresent()) {
                return new ResponseEntity<>(shoppingItem.get(), HttpStatus.OK);
            } else {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
    }
}
