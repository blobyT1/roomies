package ch.zhaw.roomies.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemStatus;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.repository.ShoppingItemRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ShoppingItemService {
    private final ShoppingItemRepository shoppingItemRepository;
    private final HouseholdRepository householdRepository;
    private final MemberRepository members;
    private final HouseholdAccessService access;
    private final MemberEligibility eligibility;
    private final MongoTemplate mongo;
    private final Clock choreRotationClock;

    public Optional<ShoppingItem> createShoppingItem(String name, String quantity, String notes, String householdId,
            Integer points) {
        if (name == null || name.isBlank() || householdId == null || householdId.isBlank()) {
            throw new IllegalArgumentException("Name and householdId are required.");
        }
        if (!ShoppingItem.isAllowedPoints(points)) {
            throw new IllegalArgumentException("Shopping points must be from 1 to 5.");
        }

        if (!householdRepository.existsById(householdId)) {
            return Optional.empty();
        }

        ShoppingItem shoppingItem = new ShoppingItem(name, householdId);
        shoppingItem.setQuantity(quantity);
        shoppingItem.setNotes(notes == null ? "" : notes);
        shoppingItem.setPoints(points);
        return Optional.of(shoppingItemRepository.save(shoppingItem));
    }

    public Optional<ShoppingItem> buyShoppingItem(String id, String demoMemberId) {
        return eligibility.execute(() -> buy(id, demoMemberId));
    }

    private Optional<ShoppingItem> buy(String id, String demoMemberId) {
        Optional<ShoppingItem> result = shoppingItemRepository.findById(id);
        if (result.isEmpty()) {
            return Optional.empty();
        }

        ShoppingItem shoppingItem = result.get();
        String householdId = shoppingItem.getHouseholdId();
        String buyerId = buyerId(householdId, demoMemberId);
        Query openItem = Query.query(Criteria.where(ShoppingItem::getId).is(id).and(ShoppingItem::getHouseholdId).is(householdId)
                .and(ShoppingItem::getStatus).is(ShoppingItemStatus.OPEN));
        Update purchase = new Update().set(ShoppingItem::getStatus, ShoppingItemStatus.BOUGHT)
                .set(ShoppingItem::getBoughtByMemberId, buyerId)
                .set(ShoppingItem::getBoughtAt, LocalDateTime.now(choreRotationClock));
        ShoppingItem bought = mongo.findAndModify(openItem, purchase,
                FindAndModifyOptions.options().returnNew(true), ShoppingItem.class);
        if (bought == null) {
            throw new IllegalArgumentException("Only open shopping items can be marked as bought.");
        }
        return Optional.of(bought);
    }

    private String buyerId(String householdId, String demoMemberId) {
        if (access.isReal()) {
            String memberId = access.requireMember(householdId).getId();
            eligibility.lockActive(memberId);
            return memberId;
        }
        if (demoMemberId == null) {
            return null;
        }
        return members.findById(demoMemberId).filter(member -> householdId.equals(member.getHouseholdId()))
                .map(Member::getId)
                .orElseThrow(() -> new IllegalArgumentException("Buyer must belong to the shopping item's household."));
    }
}
