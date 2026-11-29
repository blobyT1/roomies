package ch.zhaw.roomies.model;

import java.time.Instant;

public final class OnboardingResponses {
    public record Membership(String householdId, String householdName, String memberId, String memberName, MemberRole role) {
    }

    public record JoinCode(String code, Instant expiresAt) {
        @Override
        public String toString() {
            return "JoinCode[expiresAt=" + expiresAt + "]";
        }
    }

    public record CreatedHousehold(Household household, Membership membership, JoinCode joinCode) {
    }

    public record JoinedHousehold(Household household, Membership membership) {
    }
}
