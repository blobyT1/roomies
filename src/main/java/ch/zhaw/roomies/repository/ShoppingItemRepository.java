package ch.zhaw.roomies.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemStatus;

public interface ShoppingItemRepository extends MongoRepository<ShoppingItem, String> {
    List<ShoppingItem> findByHouseholdIdIn(Collection<String> householdIds);

    List<ShoppingItem> findByHouseholdIdInAndStatus(Collection<String> householdIds, ShoppingItemStatus status);

    List<ShoppingItem> findByHouseholdId(String householdId);

    List<ShoppingItem> findByStatus(ShoppingItemStatus status);

    List<ShoppingItem> findByHouseholdIdAndStatus(String householdId, ShoppingItemStatus status);
}
