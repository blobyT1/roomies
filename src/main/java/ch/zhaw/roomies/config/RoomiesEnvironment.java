package ch.zhaw.roomies.config;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class RoomiesEnvironment {
    private final String mode;
    private final String databaseName;
    private final String demoSub;

    public boolean allowsSubject(String subject) {
        return subject != null && !subject.isBlank()
                && ("REAL".equals(mode) || demoSub.equals(subject));
    }
}
