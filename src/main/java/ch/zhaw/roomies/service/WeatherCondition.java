package ch.zhaw.roomies.service;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
enum WeatherCondition {
    CLEAR("Klar"), MAINLY_CLEAR("Überwiegend klar"), PARTLY_CLOUDY("Teilweise bewölkt"),
    OVERCAST("Bedeckt"), FOG("Nebel"), DRIZZLE("Nieselregen"), FREEZING_DRIZZLE("Gefrierender Nieselregen"),
    RAIN("Regen"), FREEZING_RAIN("Gefrierender Regen"), SNOW("Schnee"), RAIN_SHOWERS("Regenschauer"),
    SNOW_SHOWERS("Schneeschauer"), THUNDERSTORMS("Gewitter"), UNKNOWN("Wetterzustand unbekannt");

    private final String label;

    static WeatherCondition from(Integer code) {
        if (code == null) return UNKNOWN;
        return switch (code) {
            case 0 -> CLEAR;
            case 1 -> MAINLY_CLEAR;
            case 2 -> PARTLY_CLOUDY;
            case 3 -> OVERCAST;
            case 45, 48 -> FOG;
            case 51, 53, 55 -> DRIZZLE;
            case 56, 57 -> FREEZING_DRIZZLE;
            case 61, 63, 65 -> RAIN;
            case 66, 67 -> FREEZING_RAIN;
            case 71, 73, 75, 77 -> SNOW;
            case 80, 81, 82 -> RAIN_SHOWERS;
            case 85, 86 -> SNOW_SHOWERS;
            case 95, 96, 99 -> THUNDERSTORMS;
            default -> UNKNOWN;
        };
    }
}
