package ch.zhaw.roomies.model;

import java.time.LocalDateTime;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

@NoArgsConstructor
@RequiredArgsConstructor
@Getter
@Document("shoppingItem")
public class ShoppingItem {

    @Id
    private String id;

    @NonNull
    private String name;

    //optional field
    @Setter
    private String quantity;

    //optional field
    @Setter
    private String notes = "";

    //cannot be set by user, default value is OPEN
    @Setter
    private ShoppingItemStatus status = ShoppingItemStatus.OPEN;

    @NonNull
    private String householdId;

    @Setter
    private Integer points;
    private String boughtByMemberId;
    private LocalDateTime boughtAt;

    public static boolean isAllowedPoints(Integer points) {
        return points != null && points >= 1 && points <= 5;
    }
}
