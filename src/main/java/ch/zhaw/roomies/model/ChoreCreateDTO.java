package ch.zhaw.roomies.model;

import java.time.LocalDate;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ChoreCreateDTO {
    private String title;
    private Integer points;
    private LocalDate deadline;
    private String householdId;
    private String notes = "";
}
