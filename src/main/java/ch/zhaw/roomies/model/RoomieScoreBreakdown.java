package ch.zhaw.roomies.model;

import java.time.LocalDateTime;
import java.util.List;

public record RoomieScoreBreakdown(String householdId, String memberId, String month, int chorePoints,
        int shoppingPoints, int reliabilityPoints, int totalScore, List<Entry> entries) {

    public record Entry(String id, LocalDateTime occurredAt, String title, Category category, Reason reason, int points) {
    }

    public enum Category {
        CHORE, SHOPPING, RELIABILITY
    }

    public enum Reason {
        CHORE_COMPLETED, CHORE_ON_TIME, SHOPPING_BOUGHT, PAYMENT_ON_TIME
    }
}
