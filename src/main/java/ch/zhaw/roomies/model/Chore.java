package ch.zhaw.roomies.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

@NoArgsConstructor
@RequiredArgsConstructor
@AllArgsConstructor
@Getter
@Document("chore")
public class Chore {
    @Id
    private String id;

    @NonNull
    private String title;

    @NonNull
    private Integer points;

    @NonNull
    private LocalDate deadline;

    @Setter
    private String notes = "";

    @Setter
    private ChoreStatus status = ChoreStatus.OPEN;

    @NonNull
    private String householdId;

    @Setter
    private String assignedMemberId;

    @Setter
    private LocalDateTime completedAt;

    private String rotationId;
}
