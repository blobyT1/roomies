package ch.zhaw.roomies.model;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ShoppingItemCreateDTO {

    private String name;
    private String quantity;
    private String notes = "";
    private String householdId;
    
}
