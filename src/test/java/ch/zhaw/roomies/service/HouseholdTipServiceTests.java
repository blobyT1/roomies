package ch.zhaw.roomies.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class HouseholdTipServiceTests {
    private final HouseholdTipService tips = new HouseholdTipService();

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "CLEAR,18,0,0,0,10,20,Wäsche", "CLEAR,10,20,0,0,10,20,Lüften",
        "CLEAR,9.9,29,0.9,0,24.9,39.9,im Freien", "CLEAR,20,30,0,0,10,20,Plane",
        "CLEAR,20,29,0,0,25,20,Plane", "CLEAR,20,29,0,0,10,40,Plane",
        "CLEAR,20,60,0,0,10,20,drinnen", "RAIN,20,0,0,0,10,20,drinnen",
        "SNOW,0,80,1,1,39,59,Schnee", "CLEAR,0,20,0,0.1,10,20,Schnee",
        "THUNDERSTORMS,25,1,0,0,5,10,Balkon", "SNOW,0,90,1,1,40,30,Balkon",
        "RAIN,20,90,2,0,20,60,Balkon", "UNKNOWN,null,null,null,null,null,null,Plane",
        "CLEAR,25,5,0,0,null,10,Plane",
    })
    void prioritizesConditionsAndUsesDocumentedBoundaries(WeatherCondition condition, Double maxTemperature,
            Integer probability, Double precipitation, Double snow, Double wind, Double gusts, String expected) {
        assertTrue(tips.tip(condition, maxTemperature, probability, precipitation, snow, wind, gusts).contains(expected));
    }
}
