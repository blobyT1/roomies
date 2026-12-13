package ch.zhaw.roomies.service;

import org.springframework.stereotype.Service;

@Service
public class HouseholdTipService {
    String tip(WeatherCondition condition, Double maxTemperature, Integer rainProbability,
            Double precipitation, Double snowfall, Double wind, Double gusts) {
        if (condition == WeatherCondition.THUNDERSTORMS || atLeast(wind, 40) || atLeast(gusts, 60)) {
            return "Sichere lose Gegenstände auf dem Balkon und verschiebe Arbeiten im Freien bei unsicherem Wetter.";
        }
        if (condition == WeatherCondition.SNOW || condition == WeatherCondition.SNOW_SHOWERS
                || (snowfall != null && snowfall > 0)) {
            return "Prüfe, ob rund ums Haus Schnee geräumt werden muss.";
        }
        if (switch (condition) {
            case DRIZZLE, FREEZING_DRIZZLE, RAIN, FREEZING_RAIN, RAIN_SHOWERS -> true;
            default -> false;
        } || atLeast(rainProbability, 60) || atLeast(precipitation, 1)) {
            return "Ein guter Tag für Haushaltsarbeiten drinnen.";
        }
        boolean dry = rainProbability != null && rainProbability < 30 && precipitation != null && precipitation < 1;
        boolean calm = wind != null && wind < 25 && gusts != null && gusts < 40;
        if (dry && calm && condition != WeatherCondition.UNKNOWN && snowfall != null && maxTemperature != null) {
            if (maxTemperature >= 18) return "Heute kannst du die Wäsche draussen trocknen.";
            if (maxTemperature >= 10) return "Nutze das milde Wetter zum Lüften der Wohnung.";
            return "Gute Bedingungen für Haushaltsarbeiten im Freien.";
        }
        return "Plane deine Haushaltsarbeiten passend zum lokalen Wetter.";
    }

    private boolean atLeast(Number value, double threshold) {
        return value != null && value.doubleValue() >= threshold;
    }
}
