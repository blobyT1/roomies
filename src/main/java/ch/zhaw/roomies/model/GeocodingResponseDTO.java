package ch.zhaw.roomies.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record GeocodingResponseDTO(List<Result> results, Boolean error,
        @JsonProperty("generationtime_ms") Double generationTime) {
    public record Result(Long id, String name, Double latitude, Double longitude, String country,
            @JsonProperty("country_code") String countryCode, String admin1, String timezone,
            @JsonProperty("feature_code") String featureCode,
            List<String> postcodes) {
    }
}
