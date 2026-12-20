package ch.zhaw.roomies.config;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
@AllArgsConstructor
public class RoomiesEnvironment {
    private final String mode;
    private final String databaseName;
    private final String demoSub;
    private String superAdminSub;

    public boolean allowsSubject(String subject) {
        return subject != null && !subject.isBlank()
                && ("REAL".equals(mode) || demoSub.equals(subject));
    }

    public boolean isSuperAdmin(String subject) {
        return "REAL".equals(mode) && subject != null && !subject.isBlank() && subject.equals(superAdminSub);
    }
}
