package ch.zhaw.roomies.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record WeatherForecastResponseDTO(String timezone, Current current, Daily daily, Boolean error) {
    public record Current(String time,
            @JsonProperty("temperature_2m") Double temperature,
            @JsonProperty("relative_humidity_2m") Integer humidity,
            @JsonProperty("apparent_temperature") Double apparentTemperature,
            @JsonProperty("is_day") Integer isDay,
            Double precipitation,
            @JsonProperty("weather_code") Integer weatherCode,
            @JsonProperty("wind_speed_10m") Double windSpeed) {
    }

    public record Daily(List<String> time,
            @JsonProperty("weather_code") List<Integer> weatherCode,
            @JsonProperty("temperature_2m_max") List<Double> maxTemperature,
            @JsonProperty("temperature_2m_min") List<Double> minTemperature,
            @JsonProperty("precipitation_probability_max") List<Integer> precipitationProbability,
            @JsonProperty("precipitation_sum") List<Double> precipitationSum,
            @JsonProperty("snowfall_sum") List<Double> snowfallSum,
            @JsonProperty("wind_speed_10m_max") List<Double> maxWindSpeed,
            @JsonProperty("wind_gusts_10m_max") List<Double> maxWindGusts) {
    }
}
