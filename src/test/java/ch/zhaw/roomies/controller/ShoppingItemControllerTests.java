package ch.zhaw.roomies.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ch.zhaw.roomies.config.RoomiesEnvironmentConfiguration;
import ch.zhaw.roomies.config.SecurityConfiguration;
import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemStatus;
import ch.zhaw.roomies.repository.MemberRepository;
import ch.zhaw.roomies.repository.ShoppingItemRepository;
import ch.zhaw.roomies.service.HouseholdAccessService;
import ch.zhaw.roomies.service.ShoppingItemService;

@WebMvcTest(controllers = ShoppingItemController.class,
        properties = {"ROOMIES_MODE=DEMO", "ROOMIES_DB_NAME=Roomies", "ROOMIES_DEMO_SUB=auth0|demo-user",
                "AUTH0_DOMAIN=roomies-test.invalid", "AUTH0_AUDIENCE=https://api.roomies.example"})
@Import({SecurityConfiguration.class, RoomiesEnvironmentConfiguration.class, HouseholdAccessService.class})
class ShoppingItemControllerTests {
    private static final String PATH = "/api/shopping-items";

    @Autowired private MockMvc mvc;
    @MockitoBean private ShoppingItemService service;
    @MockitoBean private ShoppingItemRepository items;
    @MockitoBean private MemberRepository members;
    @MockitoBean private JwtDecoder decoder;

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5})
    void createBindsExplicitShoppingPointsAndReturnsTheNewItem(int points) throws Exception {
        ShoppingItem created = item(points);
        when(service.createShoppingItem("Milk", "2 L", "Oat only", "wg", points)).thenReturn(Optional.of(created));

        mvc.perform(post(PATH).with(demoUser()).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Milk","quantity":"2 L","notes":"Oat only","householdId":"wg","points":%d}
                """.formatted(points)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("item-1"))
                .andExpect(jsonPath("$.name").value("Milk"))
                .andExpect(jsonPath("$.quantity").value("2 L"))
                .andExpect(jsonPath("$.notes").value("Oat only"))
                .andExpect(jsonPath("$.householdId").value("wg"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.points").value(points));
    }

    @Test
    void listCombinesHouseholdAndStatusFilters() throws Exception {
        ShoppingItem bought = boughtItem("anna");
        when(items.findByHouseholdIdAndStatus("wg", ShoppingItemStatus.BOUGHT)).thenReturn(List.of(bought));

        mvc.perform(get(PATH).with(demoUser()).param("householdId", "wg").param("status", "BOUGHT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("item-1"))
                .andExpect(jsonPath("$[0].status").value("BOUGHT"));

        verify(items).findByHouseholdIdAndStatus("wg", ShoppingItemStatus.BOUGHT);
        verifyNoMoreInteractions(items);
    }

    @Test
    void listRejectsAnUnknownStatusBeforeQuerying() throws Exception {
        mvc.perform(get(PATH).with(demoUser()).param("status", "SOLD")).andExpect(status().isBadRequest());
        verifyNoInteractions(items);
    }

    @Test
    void pagedShoppingIncludesStatusAndReturnsFiveItemsPerPageByDefault() throws Exception {
        var page = PageRequest.of(1, 5, Sort.by("id"));
        when(items.findByHouseholdIdAndStatus("wg", ShoppingItemStatus.BOUGHT, page))
                .thenReturn(new PageImpl<>(List.of(boughtItem("anna")), page, 6));

        mvc.perform(get(PATH + "/paged").with(demoUser()).param("householdId", "wg")
                .param("status", "BOUGHT").param("pageNumber", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("BOUGHT"))
                .andExpect(jsonPath("$.number").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void pagedShoppingRejectsAnInvalidStatusOrPageBeforeQuerying() throws Exception {
        mvc.perform(get(PATH + "/paged").with(demoUser()).param("householdId", "wg").param("status", "SOLD"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(PATH + "/paged").with(demoUser()).param("householdId", "wg").param("pageSize", "51"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(items);
    }

    @Test
    void getUnknownShoppingItemReturnsNotFound() throws Exception {
        mvc.perform(get(PATH + "/missing").with(demoUser())).andExpect(status().isNotFound());
        verify(items).findById("missing");
    }

    @Test
    void demoPurchaseBindsSelectedMemberAndReturnsBuyerAndTimestamp() throws Exception {
        when(service.buyShoppingItem("item-1", "anna")).thenReturn(Optional.of(boughtItem("anna")));

        mvc.perform(put(PATH + "/item-1/buy").with(demoUser()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"memberId\":\"anna\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("item-1"))
                .andExpect(jsonPath("$.status").value("BOUGHT"))
                .andExpect(jsonPath("$.points").value(5))
                .andExpect(jsonPath("$.boughtByMemberId").value("anna"))
                .andExpect(jsonPath("$.boughtAt").value("2026-11-30T18:20:00"));
    }

    @Test
    void demoPurchaseAllowsAnOmittedBody() throws Exception {
        when(service.buyShoppingItem("item-1", null)).thenReturn(Optional.of(boughtItem(null)));

        mvc.perform(put(PATH + "/item-1/buy").with(demoUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BOUGHT"))
                .andExpect(jsonPath("$.boughtByMemberId").doesNotExist());

        verify(service).buyShoppingItem("item-1", null);
    }

    @Test
    void purchaseWithAnInvalidBuyerJsonTypeReturnsBadRequest() throws Exception {
        mvc.perform(put(PATH + "/item-1/buy").with(demoUser()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"memberId\":{\"id\":\"anna\"}}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void purchaseOfAnUnknownItemReturnsNotFound() throws Exception {
        when(service.buyShoppingItem("missing", null)).thenReturn(Optional.empty());

        mvc.perform(put(PATH + "/missing/buy").with(demoUser())).andExpect(status().isNotFound());
        verify(service).buyShoppingItem("missing", null);
    }

    private ShoppingItem item(int points) {
        ShoppingItem item = new ShoppingItem("Milk", "wg");
        setField(item, "id", "item-1");
        item.setQuantity("2 L");
        item.setNotes("Oat only");
        item.setPoints(points);
        return item;
    }

    private ShoppingItem boughtItem(String memberId) {
        ShoppingItem item = item(5);
        item.setStatus(ShoppingItemStatus.BOUGHT);
        setField(item, "boughtByMemberId", memberId);
        setField(item, "boughtAt", LocalDateTime.of(2026, 11, 30, 18, 20));
        return item;
    }

    private RequestPostProcessor demoUser() {
        return jwt().jwt(token -> token.subject("auth0|demo-user"));
    }
}
