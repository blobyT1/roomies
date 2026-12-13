package ch.zhaw.roomies.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record WeatherDTO(Location location, Current current, List<Day> forecast, Instant updatedAt, String source) {
    public record Location(String name, String country, String region, String timezone) {
    }

    public record Current(Double temperature, Double apparentTemperature, Integer humidity, Double windSpeed,
            Double precipitation, Integer weatherCode, String condition, String conditionCategory, Boolean isDay,
            OffsetDateTime observedAt) {
    }

    public record Day(LocalDate date, Double minTemperature, Double maxTemperature, Integer weatherCode,
            String condition, String conditionCategory, Integer precipitationProbability, Double precipitationSum,
            Double snowfallSum, Double maxWindSpeed, Double maxWindGusts, String householdTip) {
    }
}
