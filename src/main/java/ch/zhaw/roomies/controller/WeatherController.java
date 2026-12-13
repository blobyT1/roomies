package ch.zhaw.roomies.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import ch.zhaw.roomies.model.WeatherDTO;
import ch.zhaw.roomies.repository.HouseholdRepository;
import ch.zhaw.roomies.service.HouseholdAccessService;
import ch.zhaw.roomies.service.WeatherException;
import ch.zhaw.roomies.service.WeatherService;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class WeatherController {
    private final HouseholdAccessService access;
    private final HouseholdRepository households;
    private final WeatherService weather;

    @GetMapping("/api/households/{householdId}/weather")
    public ResponseEntity<WeatherDTO> weather(@PathVariable String householdId) {
        if (householdId.isBlank() || householdId.length() > 128) {
            throw new WeatherException(HttpStatus.BAD_REQUEST, "INVALID_HOUSEHOLD_ID", "Ungültige Haushalts-ID.");
        }
        access.checkMembership(householdId);
        var household = households.findById(householdId).orElseThrow(() ->
                new WeatherException(HttpStatus.NOT_FOUND, "HOUSEHOLD_NOT_FOUND", "Haushalt nicht gefunden."));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
                .body(weather.weatherFor(household.getPlace()));
    }

    @ExceptionHandler(WeatherException.class)
    public ResponseEntity<WeatherError> weatherError(WeatherException failure) {
        return ResponseEntity.status(failure.getStatus()).cacheControl(CacheControl.noStore().cachePrivate())
                .body(new WeatherError(failure.getCode(), failure.getDescription()));
    }

    public record WeatherError(String code, String message) {
    }
}
