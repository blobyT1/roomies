package ch.zhaw.roomies.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

@Getter
@NoArgsConstructor
@RequiredArgsConstructor
@Document("choreRotation")
public class ChoreRotation {
    @Id
    private String id;

    @NonNull
    private String householdId;

    @NonNull
    private String title;

    @NonNull
    private Integer points;

    @Setter
    private String notes = "";

    @NonNull
    private DayOfWeek weekday;

    @NonNull
    private List<String> orderedMemberIds;

    @Setter
    private Integer nextMemberIndex = 0;

    @NonNull
    @Setter
    private LocalDate nextDueDate;

    @Setter
    private String currentChoreId;

    private boolean active = true;

    // Prevent two processes from advancing or claiming the same plan independently.
    @Version
    private Long version;

    public void pause() {
        active = false;
    }
}
