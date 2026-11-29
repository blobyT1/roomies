package ch.zhaw.roomies.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import tools.jackson.databind.annotation.JsonDeserialize;

@Getter
@NoArgsConstructor
public class ShoppingItemCreateDTO {

    private String name;
    private String quantity;
    private String notes = "";
    private String householdId;
    @JsonDeserialize(using = IntegerPointsDeserializer.class)
    private Integer points = 1;
}
