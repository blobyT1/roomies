package ch.zhaw.roomies.model;

public record RoomieScoreLeaderboardEntry(String memberId, String memberName, String householdId, String month,
        int chorePoints, int shoppingPoints, int reliabilityPoints, int totalScore, int rank, boolean monthlyWinner) {
}
