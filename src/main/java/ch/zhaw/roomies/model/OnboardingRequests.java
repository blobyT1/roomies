package ch.zhaw.roomies.model;

public final class OnboardingRequests {
    public record CreateHousehold(String name, String address, String place, String displayName, String email) {
    }

    public record JoinHousehold(String joinCode, String displayName, String email) {
        @Override
        public String toString() {
            return "JoinHousehold[redacted]";
        }
    }
}
