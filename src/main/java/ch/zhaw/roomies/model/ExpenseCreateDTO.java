package ch.zhaw.roomies.model;

import java.time.LocalDate;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ExpenseCreateDTO {
    private String title;
    private Double amount;
    private LocalDate date;
    private LocalDate deadline;
    private String notes = "";
    private String createdByMemberId;
}
