package ch.zhaw.roomies.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemStatus;
import ch.zhaw.roomies.repository.MemberRepository;

class ShoppingSearchToolTests {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final ShoppingSearchTool tool = new ShoppingSearchTool(mongo, new HouseholdMemberLookup(members));
    private final ToolContext context = new ToolContext(Map.of(HouseholdMemberLookup.CONTEXT_KEY,
            new HouseholdMemberLookup.Access("wg", null)));

    @BeforeEach
    void configureBuyer() {
        var luca = new Member("Luca Huber", "luca@example.org", "wg");
        setField(luca, "id", "buyer-1");
        when(members.findByHouseholdId("wg")).thenReturn(List.of(luca));
    }

    @Test
    void openShoppingRemainsSharedEvenWhenAMemberIsNamed() {
        var item = new ShoppingItem("Milch", "wg");
        item.setQuantity("2 L");
        when(mongo.find(any(Query.class), eq(ShoppingItem.class))).thenReturn(List.of(item));

        var result = tool.searchShoppingItems(ShoppingItemStatus.OPEN, null, "Luca", context);

        assertTrue(result.sharedOpenList());
        assertEquals(new ShoppingSearchTool.Match("Milch", "2 L", ShoppingItemStatus.OPEN, null, null),
                result.matches().getFirst());
        assertEquals(new Document("householdId", "wg").append("status", "OPEN"), captureQuery());
        verifyNoMoreInteractions(mongo);
    }

    @Test
    void purchasedSearchCombinesBuyerAndArticleAndReturnsPurchaseTime() {
        var item = new ShoppingItem("Hafermilch", "wg");
        item.setStatus(ShoppingItemStatus.BOUGHT);
        setField(item, "boughtByMemberId", "buyer-1");
        setField(item, "boughtAt", LocalDateTime.of(2026, 12, 11, 18, 0));
        when(mongo.find(any(Query.class), eq(ShoppingItem.class))).thenReturn(List.of(item));

        var result = tool.searchShoppingItems(ShoppingItemStatus.BOUGHT, "milch", "LUCA", context);

        assertEquals("Luca Huber", result.matches().getFirst().buyer());
        assertEquals("2026-12-11T18:00", result.matches().getFirst().boughtAt());
        var filter = captureQuery();
        assertEquals("wg", filter.getString("householdId"));
        assertEquals("BOUGHT", filter.getString("status"));
        assertEquals("buyer-1", filter.getString("boughtByMemberId"));
        assertEquals("\\Qmilch\\E", filter.get("name", Pattern.class).pattern());
    }

    @Test
    void preservesOldPurchasesWithoutInventingABuyer() {
        var item = new ShoppingItem("Hafermilch", "wg");
        item.setStatus(ShoppingItemStatus.BOUGHT);
        when(mongo.find(any(Query.class), eq(ShoppingItem.class))).thenReturn(List.of(item));

        var result = tool.searchShoppingItems(ShoppingItemStatus.BOUGHT, "Hafermilch", null, context);

        assertEquals(ShoppingItemStatus.BOUGHT, result.matches().getFirst().status());
        assertNull(result.matches().getFirst().buyer());
        assertNull(result.matches().getFirst().boughtAt());
    }

    private Document captureQuery() {
        var query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(), eq(ShoppingItem.class));
        return query.getValue().getQueryObject();
    }
}
