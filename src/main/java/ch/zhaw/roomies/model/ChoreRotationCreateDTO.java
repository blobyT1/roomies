package ch.zhaw.roomies.model;

import java.time.DayOfWeek;
import java.util.List;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ChoreRotationCreateDTO {
    private String title;
    private Integer points;
    private String notes = "";
    private String householdId;
    private DayOfWeek weekday;
    private List<String> memberIds;
}
