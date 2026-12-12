package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoExceptionTranslator;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.QueryMapper;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.util.ReflectionTestUtils;

import ch.zhaw.roomies.config.RoomiesEnvironment;
import ch.zhaw.roomies.model.Member;
import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemStatus;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.repository.ShoppingItemRepository;

class ShoppingItemServiceTests {
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T23:00:00Z"), ZoneId.of("Europe/Zurich"));
    private final MemberRepository members = mock(MemberRepository.class);
    private final HouseholdRepository households = mock(HouseholdRepository.class);
    private final ShoppingItemRepository items = mock(ShoppingItemRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final RoomiesEnvironment environment = new RoomiesEnvironment("DEMO", "Roomies", "auth0|demo");
    private final ShoppingItemService service = new ShoppingItemService(items, households, members,
            new HouseholdAccessService(environment, members), new MemberEligibility(environment, members, Optional.empty()),
            mongo, clock);
    private final AtomicReference<ShoppingItem> document = new AtomicReference<>(identified(new ShoppingItem("Milk", "wg"), "item"));

    @Test
    void createShoppingItemAcceptsTheUpperPointLimit() {
        when(households.existsById("wg")).thenReturn(true);
        when(items.save(any(ShoppingItem.class))).thenAnswer(call -> call.getArgument(0));

        ShoppingItem item = service.createShoppingItem("Milk", "2 L", "Oat", "wg", 5).orElseThrow();

        assertEquals(5, item.getPoints());
        assertEquals(ShoppingItemStatus.OPEN, item.getStatus());
        verify(items).save(item);
    }

    @Test
    void legacyDemoPurchaseWithoutBuyerStaysUnattributed() {
        stubAtomicPurchase(null);

        ShoppingItem bought = service.buyShoppingItem("item", null).orElseThrow();

        assertEquals("item", bought.getId());
        assertEquals(ShoppingItemStatus.BOUGHT, bought.getStatus());
        assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0), bought.getBoughtAt());
        assertNull(bought.getBoughtByMemberId());
        assertNull(bought.getPoints());
        verifyNoInteractions(members);
        assertThrows(IllegalArgumentException.class, () -> service.buyShoppingItem("item", null));
    }

    @Test
    void demoRejectsBuyerFromAnotherHouseholdOrUnknownMember() {
        when(items.findById("item")).thenReturn(Optional.of(document.get()));
        when(members.findById("outsider")).thenReturn(Optional.of(member("outsider", "foreign")));
        assertThrows(IllegalArgumentException.class, () -> service.buyShoppingItem("item", "outsider"));
        assertThrows(IllegalArgumentException.class, () -> service.buyShoppingItem("item", "missing"));
        verifyNoInteractions(mongo);
    }

    @Test
    void onlyOneOfTwoConcurrentDemoPurchasesStoresItsMemberAndTimestamp() throws Exception {
        document.get().setPoints(4);
        when(members.findById("anna")).thenReturn(Optional.of(member("anna", "wg")));
        when(members.findById("max")).thenReturn(Optional.of(member("max", "wg")));
        stubAtomicPurchase(new CyclicBarrier(2));

        try (var pool = Executors.newFixedThreadPool(2)) {
            var anna = pool.submit(() -> buy("anna"));
            var max = pool.submit(() -> buy("max"));
            var successful = List.of(anna.get(10, TimeUnit.SECONDS), max.get(10, TimeUnit.SECONDS)).stream()
                    .flatMap(Optional::stream).toList();
            assertEquals(1, successful.size());
            assertSame(successful.getFirst(), document.get());
            assertTrue(List.of("anna", "max").contains(document.get().getBoughtByMemberId()));
            assertEquals(4, document.get().getPoints());
            assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0), document.get().getBoughtAt());
        }
        verify(items, never()).save(any());
    }

    private Optional<ShoppingItem> buy(String memberId) {
        try {
            return service.buyShoppingItem("item", memberId);
        } catch (IllegalArgumentException e) {
            assertEquals("Only open shopping items can be marked as bought.", e.getMessage());
            return Optional.empty();
        }
    }

    private void stubAtomicPurchase(CyclicBarrier barrier) {
        var factory = mock(MongoDatabaseFactory.class);
        when(factory.getExceptionTranslator()).thenReturn(new MongoExceptionTranslator());
        var converter = new MongoTemplate(factory).getConverter();
        var entity = converter.getMappingContext().getRequiredPersistentEntity(ShoppingItem.class);
        var mapper = new QueryMapper(converter);
        when(items.findById("item")).thenAnswer(call -> Optional.of(document.get()));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ShoppingItem.class)))
                .thenAnswer(call -> {
                    Document filter = mapper.getMappedObject(call.<Query>getArgument(0).getQueryObject(), entity);
                    assertEquals(new Document("_id", "item").append("householdId", "wg")
                            .append("status", "OPEN"), filter);
                    var fields = call.<Update>getArgument(1).getUpdateObject().get("$set", Document.class);
                    assertTrue(call.<FindAndModifyOptions>getArgument(2).isReturnNew());
                    ShoppingItem expected = document.get();
                    if (barrier != null) {
                        barrier.await(5, TimeUnit.SECONDS);
                    }
                    if (expected.getStatus() != ShoppingItemStatus.OPEN) {
                        return null;
                    }
                    ShoppingItem bought = identified(new ShoppingItem(expected.getName(), expected.getHouseholdId()), expected.getId());
                    bought.setPoints(expected.getPoints());
                    bought.setStatus(fields.get("status", ShoppingItemStatus.class));
                    ReflectionTestUtils.setField(bought, "boughtByMemberId", fields.get("boughtByMemberId"));
                    ReflectionTestUtils.setField(bought, "boughtAt", fields.get("boughtAt"));
                    return document.compareAndSet(expected, bought) ? bought : null;
                });
    }

    private static Member member(String id, String household) {
        return identified(new Member(id, id + "@example.com", household), id);
    }

    private static <T> T identified(T document, String id) {
        ReflectionTestUtils.setField(document, "id", id);
        return document;
    }
}
