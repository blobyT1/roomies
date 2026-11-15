package ch.zhaw.roomies.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemStatus;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.ShoppingItemRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ShoppingItemService {
    private final ShoppingItemRepository shoppingItemRepository;
    private final HouseholdRepository householdRepository;

    public Optional<ShoppingItem> createShoppingItem(String name, String quantity, String notes, String householdId) {
        if (name == null || name.isBlank() || householdId == null || householdId.isBlank()) {
            throw new IllegalArgumentException("Name and householdId are required.");
        }

        if (!householdRepository.existsById(householdId)) {
            return Optional.empty();
        }

        ShoppingItem shoppingItem = new ShoppingItem(name, householdId);
        shoppingItem.setQuantity(quantity);
        shoppingItem.setNotes(notes == null ? "" : notes);
        return Optional.of(shoppingItemRepository.save(shoppingItem));
    }

    public Optional<ShoppingItem> buyShoppingItem(String id) {
        Optional<ShoppingItem> result = shoppingItemRepository.findById(id);
        if (result.isEmpty()) {
            return Optional.empty();
        }

        ShoppingItem shoppingItem = result.get();
        if (shoppingItem.getStatus() != ShoppingItemStatus.OPEN) {
            throw new IllegalArgumentException("Only open shopping items can be marked as bought.");
        }

        shoppingItem.setStatus(ShoppingItemStatus.BOUGHT);
        return Optional.of(shoppingItemRepository.save(shoppingItem));
    }
}
