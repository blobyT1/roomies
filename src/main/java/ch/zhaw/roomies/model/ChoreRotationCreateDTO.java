package ch.zhaw.roomies.model;

import java.time.DayOfWeek;
import java.util.List;

import lombok.Getter;
import lombok.NoArgsConstructor;
import tools.jackson.databind.annotation.JsonDeserialize;

@Getter
@NoArgsConstructor
public class ChoreRotationCreateDTO {
    private String title;
    @JsonDeserialize(using = IntegerPointsDeserializer.class)
    private Integer points;
    private String notes = "";
    private String householdId;
    private DayOfWeek weekday;
    private List<String> memberIds;
}
