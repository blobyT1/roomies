package ch.zhaw.roomies.model;

import java.time.LocalDate;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;

@NoArgsConstructor
@AllArgsConstructor
@Getter
@Document("expense")
public class Expense {
    @Id
    private String id;

    @NonNull
    private String title;

    @NonNull
    private Double amount;

    @NonNull
    private LocalDate date;

    private LocalDate deadline;

    private String notes = "";

    @NonNull
    private String createdByMemberId;
}
