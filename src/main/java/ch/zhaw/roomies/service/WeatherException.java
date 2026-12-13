package ch.zhaw.roomies.service;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class WeatherException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final String description;

    static WeatherException unavailable() {
        return new WeatherException(HttpStatus.SERVICE_UNAVAILABLE, "WEATHER_UNAVAILABLE",
                "Wetterdaten sind vorübergehend nicht verfügbar. Bitte versuche es später erneut.");
    }
}
