package ch.zhaw.roomies.config;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;

import ch.zhaw.roomies.service.HouseholdTipService;
import ch.zhaw.roomies.service.WeatherService;
import io.netty.channel.ChannelOption;
import reactor.netty.http.client.HttpClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WeatherConfig.Settings.class)
public class WeatherConfig {
    @ConfigurationProperties("roomies.weather")
    public record Settings(URI geocodingBaseUrl, URI forecastBaseUrl, int timeoutSeconds,
            int geocodingCacheTtlSeconds, int forecastCacheTtlSeconds) {
    }

    @Bean
    WebClient geocodingClient(WebClient.Builder builder, Settings settings) {
        return client(builder, settings.geocodingBaseUrl(), timeout(settings));
    }

    @Bean
    WebClient forecastClient(WebClient.Builder builder, Settings settings) {
        return client(builder, settings.forecastBaseUrl(), timeout(settings));
    }

    @Bean
    WeatherService weatherService(@Qualifier("geocodingClient") WebClient geocoding,
            @Qualifier("forecastClient") WebClient forecast, HouseholdTipService tips, Clock clock, Settings settings) {
        if (settings.geocodingCacheTtlSeconds() < 1 || settings.forecastCacheTtlSeconds() < 1) {
            throw new IllegalArgumentException("Open-Meteo cache TTLs must be positive.");
        }
        return new WeatherService(geocoding, forecast, tips, clock, timeout(settings),
                Duration.ofSeconds(settings.geocodingCacheTtlSeconds()),
                Duration.ofSeconds(settings.forecastCacheTtlSeconds()));
    }

    private Duration timeout(Settings settings) {
        if (settings.timeoutSeconds() < 1 || settings.timeoutSeconds() > Integer.MAX_VALUE / 1_000) {
            throw new IllegalArgumentException("Invalid Open-Meteo timeout.");
        }
        return Duration.ofSeconds(settings.timeoutSeconds());
    }

    private WebClient client(WebClient.Builder builder, URI baseUrl, Duration timeout) {
        if (baseUrl == null || baseUrl.getHost() == null || baseUrl.getUserInfo() != null
                || baseUrl.getQuery() != null || baseUrl.getFragment() != null
                || !("https".equals(baseUrl.getScheme()) || "http".equals(baseUrl.getScheme()))) {
            throw new IllegalArgumentException("Open-Meteo requires an absolute HTTP(S) base URL.");
        }
        HttpClient http = HttpClient.create().disableRetry(true)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, Math.toIntExact(timeout.toMillis()))
                .responseTimeout(timeout);
        return builder.clone().baseUrl(baseUrl.toString())
                .clientConnector(new ReactorClientHttpConnector(http)).build();
    }
}
