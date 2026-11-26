package ch.zhaw.roomies.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChoreRotationConfiguration {
    public static final String TIME_ZONE = "Europe/Zurich";

    @Bean
    public Clock choreRotationClock() {
        return Clock.system(ZoneId.of(TIME_ZONE));
    }
}
