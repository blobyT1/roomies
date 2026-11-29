package ch.zhaw.roomies.model;

import java.time.LocalDate;

import lombok.Getter;
import lombok.NoArgsConstructor;
import tools.jackson.databind.annotation.JsonDeserialize;

@Getter
@NoArgsConstructor
public class ChoreCreateDTO {
    private String title;
    @JsonDeserialize(using = IntegerPointsDeserializer.class)
    private Integer points;
    private LocalDate deadline;
    private String householdId;
    private String notes = "";
}
