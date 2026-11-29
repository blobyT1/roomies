package ch.zhaw.roomies.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Document("roomieScore")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class RoomieScore {
    @Id
    private String id;
    private String householdId;
    private String memberId;
    private String month;
    private int chorePoints;
    private int shoppingPoints;
    private int reliabilityPoints;
    private int totalScore;
}
