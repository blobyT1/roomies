package ch.zhaw.roomies.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemStatus;

public interface ShoppingItemRepository extends MongoRepository<ShoppingItem, String> {
    List<ShoppingItem> findByHouseholdIdIn(Collection<String> householdIds);

    List<ShoppingItem> findByHouseholdIdInAndStatus(Collection<String> householdIds, ShoppingItemStatus status);

    List<ShoppingItem> findByHouseholdId(String householdId);

    List<ShoppingItem> findByStatus(ShoppingItemStatus status);

    List<ShoppingItem> findByHouseholdIdAndStatus(String householdId, ShoppingItemStatus status);

    Page<ShoppingItem> findByHouseholdId(String householdId, Pageable page);

    Page<ShoppingItem> findByHouseholdIdAndStatus(String householdId, ShoppingItemStatus status, Pageable page);

    @Query("{ 'householdId': ?0, 'status': 'BOUGHT', 'boughtAt': { '$gte': ?1, '$lt': ?2 } }")
    List<ShoppingItem> findBoughtInPeriod(String householdId, LocalDateTime start, LocalDateTime end);
}
