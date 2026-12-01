package com.github.curiousoddman.rgxgen.config;

import com.github.curiousoddman.rgxgen.RgxGen;
import com.github.curiousoddman.rgxgen.RgxGenGenerationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Options limiting the number of attempts: {@link RgxGenOption#ANCHOR_MAX_RESTARTS},
 * {@link RgxGenOption#NOT_MATCHING_NEAR_MISS_ATTEMPTS} and {@link RgxGenOption#NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS}.
 */
class AttemptLimitOptionsTests {
    /**
     * The group can choose {@code \n}, which satisfies {@code $}, but then the back reference repeats it after {@code $}:
     * a dead end found only after the choice, so generation restarts. About half of the generations need a restart.
     */
    private static final String NEEDS_ANCHOR_RESTARTS = "(\\n?)$\\1";
    private static final int ITERATIONS = 200;

    @Test
    void defaultValuesTest() {
        RgxGenProperties properties = new RgxGenProperties();
        assertEquals(100, RgxGenOption.ANCHOR_MAX_RESTARTS.getFromPropertiesOrDefault(properties));
        assertEquals(100, RgxGenOption.NOT_MATCHING_NEAR_MISS_ATTEMPTS.getFromPropertiesOrDefault(properties));
        assertEquals(10, RgxGenOption.NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS.getFromPropertiesOrDefault(properties));
    }

    @Test
    void anchorRestartsSucceedWithDefaultTest() {
        RgxGen rgxGen = RgxGen.parse(NEEDS_ANCHOR_RESTARTS);
        Random random = new Random(1);
        for (int i = 0; i < ITERATIONS; i++) {
            assertEquals("", rgxGen.generate(random));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 0, -5})
    void tooFewAnchorRestartsThrowTest(int restarts) {
        RgxGenProperties properties = new RgxGenProperties();
        RgxGenOption.ANCHOR_MAX_RESTARTS.setInProperties(properties, restarts);
        RgxGen rgxGen = RgxGen.parse(properties, NEEDS_ANCHOR_RESTARTS);
        Random random = new Random(1);
        int succeeded = 0;
        int failed = 0;
        for (int i = 0; i < ITERATIONS; i++) {
            try {
                assertEquals("", rgxGen.generate(random));
                succeeded++;
            } catch (RgxGenGenerationException e) {
                assertTrue(e.getMessage().contains("ANCHOR_MAX_RESTARTS"), e::getMessage);
                failed++;
            }
        }
        // Values below 1 make one attempt, like 1
        assertTrue(succeeded > 0, "No generation succeeded");
        assertTrue(failed > 0, "No generation needed a restart");
    }

    /**
     * Without near misses, {@code NEAR_MISS} generates exactly the values of {@code INVERT}.
     */
    @ParameterizedTest
    @ValueSource(strings = {"\\d{4}-\\d{2}-\\d{2}", "[a-z]{3}\\d{2}", "(cat|dog)s?"})
    void zeroNearMissAttemptsIsInvertTest(String pattern) {
        RgxGenProperties nearMiss = new RgxGenProperties();
        RgxGenOption.NOT_MATCHING_STRATEGY.setInProperties(nearMiss, NotMatchingStrategy.NEAR_MISS);
        RgxGenOption.NOT_MATCHING_NEAR_MISS_ATTEMPTS.setInProperties(nearMiss, 0);
        RgxGenProperties invert = new RgxGenProperties();
        RgxGenOption.NOT_MATCHING_STRATEGY.setInProperties(invert, NotMatchingStrategy.INVERT);

        RgxGen nearMissGen = RgxGen.parse(nearMiss, pattern);
        RgxGen invertGen = RgxGen.parse(invert, pattern);
        Random nearMissRandom = new Random(7);
        Random invertRandom = new Random(7);
        for (int i = 0; i < ITERATIONS; i++) {
            assertEquals(invertGen.generateNotMatching(invertRandom), nearMissGen.generateNotMatching(nearMissRandom));
        }
    }

    /**
     * Half of the values ignoring the lookahead start with {@code a}: with enough lookaround violation attempts, every
     * not matching value violates only the lookahead.
     */
    @Test
    void lookaroundViolationAttemptsTest() {
        RgxGenProperties properties = new RgxGenProperties();
        RgxGenOption.NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS.setInProperties(properties, 1000);
        RgxGen rgxGen = RgxGen.parse(properties, "^(?!a)[ab]{3}$");
        Random random = new Random(3);
        Pattern withoutLookahead = Pattern.compile("a[ab]{2}");
        for (int i = 0; i < ITERATIONS; i++) {
            String value = rgxGen.generateNotMatching(random);
            assertTrue(withoutLookahead.matcher(value).matches(), () -> "'" + value + "' does not violate only the lookahead");
        }
    }

    @Test
    void zeroLookaroundViolationAttemptsTest() {
        RgxGenProperties properties = new RgxGenProperties();
        RgxGenOption.NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS.setInProperties(properties, 0);
        RgxGen rgxGen = RgxGen.parse(properties, "^(?!a)[ab]{3}$");
        Random random = new Random(3);
        Pattern pattern = Pattern.compile("^(?!a)[ab]{3}$");
        Pattern withoutLookahead = Pattern.compile("a[ab]{2}");
        int violatingOnlyLookahead = 0;
        for (int i = 0; i < ITERATIONS; i++) {
            String value = rgxGen.generateNotMatching(random);
            assertFalse(pattern.matcher(value).matches(), () -> "'" + value + "' matches");
            if (withoutLookahead.matcher(value).matches()) {
                violatingOnlyLookahead++;
            }
        }
        // Near misses can produce such values too, but not always
        assertTrue(violatingOnlyLookahead < ITERATIONS, "Every value violates only the lookahead");
    }

    /**
     * Lookaround violation attempts count against {@link RgxGenOption#NOT_MATCHING_MAX_ATTEMPTS}: when they use up all
     * attempts and the lookahead can never be violated, nothing is left for other strategies.
     */
    @Test
    void lookaroundViolationAttemptsCountAgainstMaxAttemptsTest() {
        String pattern = "(?=a)a";
        RgxGenProperties properties = new RgxGenProperties();
        RgxGenOption.NOT_MATCHING_MAX_ATTEMPTS.setInProperties(properties, 10);
        RgxGenOption.NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS.setInProperties(properties, 10);
        RgxGen limited = RgxGen.parse(properties, pattern);
        assertThrows(RgxGenGenerationException.class, () -> limited.generateNotMatching(new Random(5)));

        String value = RgxGen.parse(pattern).generateNotMatching(new Random(5));
        assertNotEquals("a", value);
    }
}
