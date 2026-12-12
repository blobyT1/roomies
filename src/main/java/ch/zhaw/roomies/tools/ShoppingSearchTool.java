package ch.zhaw.roomies.tools;

import static org.springframework.data.mongodb.core.query.Criteria.where;

import java.util.List;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import ch.zhaw.roomies.model.ShoppingItem;
import ch.zhaw.roomies.model.ShoppingItemStatus;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ShoppingSearchTool {
    private final MongoTemplate mongo;
    private final HouseholdMemberLookup members;

    @Tool(name = "search_shopping_items", description = "Find articles on the shared shopping list and recorded purchases.")
    public Result searchShoppingItems(
            @ToolParam(required = false, description = "OPEN for shared outstanding items, BOUGHT for purchases.") ShoppingItemStatus status,
            @ToolParam(required = false, description = "Literal search in article names, up to 80 characters.") String keyword,
            @ToolParam(required = false, description = "Buyer name or @self. Open items are shared, even when a name is given.") String memberName,
            ToolContext context) {
        var scope = members.load(context);
        if (SearchSupport.invalidKeyword(keyword)) {
            return new Result(List.of(), false, false, "INVALID_KEYWORD");
        }
        var buyer = scope.resolve(memberName);
        if (buyer.clarification() != null) {
            return new Result(List.of(), false, false, buyer.clarification());
        }

        var query = SearchSupport.householdQuery(scope, ShoppingItem::getHouseholdId)
                .with(Sort.by(Sort.Order.desc(ShoppingItem::getBoughtAt), Sort.Order.asc(ShoppingItem::getId)));
        var filter = status == null && buyer.memberId() != null ? ShoppingItemStatus.BOUGHT : status;
        if (filter != null) {
            query.addCriteria(where(ShoppingItem::getStatus).is(filter.name()));
        }
        if (filter == ShoppingItemStatus.BOUGHT && buyer.memberId() != null) {
            query.addCriteria(where(ShoppingItem::getBoughtByMemberId).is(buyer.memberId()));
        }
        var literal = SearchSupport.keyword(keyword);
        if (literal != null) {
            query.addCriteria(where(ShoppingItem::getName).regex(literal));
        }
        query.fields().include(ShoppingItem::getName, ShoppingItem::getQuantity, ShoppingItem::getStatus,
                ShoppingItem::getBoughtAt, ShoppingItem::getBoughtByMemberId).exclude(ShoppingItem::getId);
        var found = mongo.find(query, ShoppingItem.class);
        var matches = found.stream().limit(SearchSupport.LIMIT).map(item -> new Match(
                SearchSupport.display(item.getName()), SearchSupport.display(item.getQuantity()), item.getStatus(),
                item.getBoughtAt() == null ? null : item.getBoughtAt().toString(),
                scope.displayName(item.getBoughtByMemberId()))).toList();
        return new Result(matches, found.size() > SearchSupport.LIMIT, filter == ShoppingItemStatus.OPEN, null);
    }

    public record Match(String name, String quantity, ShoppingItemStatus status, String boughtAt, String buyer) {}

    public record Result(List<Match> matches, boolean truncated, boolean sharedOpenList, String clarification) {}
}
