package ch.zhaw.roomies.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.util.Assert;

@Configuration
public class RoomiesEnvironmentConfiguration {
    @Bean
    @Lazy(false)
    public RoomiesEnvironment roomiesEnvironment(
            @Value("${roomies.mode}") String mode,
            @Value("${ROOMIES_DB_NAME}") String configuredDatabase,
            @Value("${spring.mongodb.database}") String effectiveDatabase,
            @Value("${roomies.demo-sub:}") String demoSub) {
        String expectedDatabase = switch (mode) {
            case "DEMO" -> "Roomies";
            case "REAL" -> "RoomiesReal";
            default -> throw new IllegalArgumentException("ROOMIES_MODE must be DEMO or REAL.");
        };
        Assert.isTrue(expectedDatabase.equals(configuredDatabase),
                "ROOMIES_DB_NAME does not match ROOMIES_MODE.");
        Assert.isTrue(configuredDatabase.equals(effectiveDatabase),
                "spring.mongodb.database must match ROOMIES_DB_NAME.");
        String subject = demoSub.trim();
        if ("DEMO".equals(mode)) {
            Assert.hasText(subject, "ROOMIES_DEMO_SUB is required in DEMO mode.");
            Assert.isTrue(!subject.contains("*") && !subject.contains(",")
                    && subject.chars().noneMatch(Character::isWhitespace),
                    "ROOMIES_DEMO_SUB must contain exactly one explicit Auth0 subject ID.");
        }
        return new RoomiesEnvironment(mode, configuredDatabase, subject);
    }
}
