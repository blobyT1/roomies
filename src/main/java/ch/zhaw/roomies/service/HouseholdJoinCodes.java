package ch.zhaw.roomies.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

import ch.zhaw.roomies.model.OnboardingResponses.JoinCode;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class HouseholdJoinCodes {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern CODE = Pattern.compile("[0-9a-f]{32}");
    private final Clock clock;
    private final Duration validity;

    public JoinCode generate() {
        byte[] random = new byte[16];
        RANDOM.nextBytes(random);
        return new JoinCode(HexFormat.of().formatHex(random), clock.instant().plus(validity).truncatedTo(ChronoUnit.MILLIS));
    }

    public String hash(String input) {
        String code = input.strip().toLowerCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Invalid join code format.");
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable.", e);
        }
    }

}
