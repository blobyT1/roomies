package ch.zhaw.roomies.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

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
    private static final Set<Integer> ALLOWED_POINTS = Set.of(1, 3, 5, 10, 15);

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

    public static boolean isAllowedPoints(Integer points) {
        return points != null && ALLOWED_POINTS.contains(points);
    }
}
