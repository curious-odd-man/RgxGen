package com.github.curiousoddman.rgxgen;

import com.github.curiousoddman.rgxgen.config.NotMatchingStrategy;
import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.testutil.TestingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link NotMatchingStrategy#NEAR_MISS}: not matching values differ from a matching value in one place only.
 */
public class NearMissGenerationTests {
    private static final int ITERATIONS = 300;
    private static final char FIRST_PRINTABLE = ' ';
    private static final char LAST_PRINTABLE = '~';

    @Test
    void nearMissIsTheDefaultStrategyTest() {
        assertEquals(NotMatchingStrategy.NEAR_MISS, RgxGenOption.NOT_MATCHING_STRATEGY.getFromPropertiesOrDefault(new RgxGenProperties()));
    }

    /**
     * For patterns whose repetitions repeat single characters, every near miss is exactly one character edit
     * (removal, replacement or insertion) away from a matching value.
     */
    @ParameterizedTest
    @ValueSource(strings = {"\\d{4}-\\d{2}-\\d{2}", "[a-z]{3}\\d{2}", "abc", "#[a-z0-9]{2,5}", "[A-Z][a-z]{1,8}", "(cat|dog)s?", "^\\w+$", "x(a$|b)c?"})
    void nearMissIsOneEditAwayFromAMatchTest(String pattern) {
        Pattern compiled = Pattern.compile(pattern);
        RgxGen rgxGen = TestingUtilities.parse(pattern, NotMatchingStrategy.NEAR_MISS);
        Random random = new Random(pattern.hashCode());
        for (int i = 0; i < ITERATIONS; i++) {
            String value = rgxGen.generateNotMatching(random);
            assertFalse(compiled.matcher(value).matches(), () -> "'" + value + "' matches " + pattern);
            assertTrue(isOneEditAwayFromMatch(compiled, value), () -> "'" + value + "' is not a near miss for " + pattern);
        }
    }

    /**
     * A repetition of a longer part breaks by one repetition too few or too many: an IPv4 address gets 3 or 5 parts.
     */
    @Test
    void repetitionNearMissTest() {
        String octet = "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
        String pattern = "(" + octet + "\\.){3}" + octet;
        Pattern compiled = Pattern.compile(pattern);
        RgxGen rgxGen = TestingUtilities.parse(pattern, NotMatchingStrategy.NEAR_MISS);
        Random random = new Random(4);
        int wrongPartCount = 0;
        for (int i = 0; i < ITERATIONS; i++) {
            String value = rgxGen.generateNotMatching(random);
            assertFalse(compiled.matcher(value).matches(), () -> "'" + value + "' matches " + pattern);
            boolean partsChanged = value.split("\\.", -1).length != 4;
            if (partsChanged) {
                wrongPartCount++;
            }
            assertTrue(partsChanged || isOneEditAwayFromMatch(compiled, value), () -> "'" + value + "' is not a near miss for " + pattern);
        }
        assertTrue(wrongPartCount > 0, "No value with one part too few or too many");
    }

    /**
     * A repetition at its maximum is broken by one more repetition, however large the maximum is.
     */
    @Test
    void largeRepetitionGetsOneMoreTest() {
        String pattern = "(ab){1200}";
        Pattern compiled = Pattern.compile(pattern);
        Pattern oneMore = Pattern.compile("(ab){1201}");
        RgxGen rgxGen = TestingUtilities.parse(pattern, NotMatchingStrategy.NEAR_MISS);
        Random random = new Random(12);
        int oneMoreCount = 0;
        for (int i = 0; i < 100; i++) {
            String value = rgxGen.generateNotMatching(random);
            assertFalse(compiled.matcher(value).matches(), () -> "'" + value + "' matches " + pattern);
            if (oneMore.matcher(value).matches()) {
                oneMoreCount++;
            }
        }
        assertTrue(oneMoreCount > 0, "No value repeats one more time");
    }

    @Test
    void caseInsensitiveNearMissTest() {
        String pattern = "[a-c]{2}x";
        Pattern compiled = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
        RgxGenProperties properties = TestingUtilities.withNotMatchingStrategy(new RgxGenProperties(), NotMatchingStrategy.NEAR_MISS);
        RgxGenOption.CASE_INSENSITIVE.setInProperties(properties, true);
        RgxGen rgxGen = RgxGen.parse(properties, pattern);
        Random random = new Random(7);
        for (int i = 0; i < ITERATIONS; i++) {
            String value = rgxGen.generateNotMatching(random);
            assertFalse(compiled.matcher(value).matches(), () -> "'" + value + "' matches " + pattern);
            assertTrue(isOneEditAwayFromMatch(compiled, value), () -> "'" + value + "' is not a near miss for " + pattern);
        }
    }

    /**
     * Patterns where nothing can be broken locally still get a not matching value (fallback to INVERT).
     */
    @ParameterizedTest
    @ValueSource(strings = {"", "a?", "(a|)", "(ab)*"})
    void fallsBackWhenNoNearMissExistsTest(String pattern) {
        Pattern compiled = Pattern.compile(pattern);
        RgxGen rgxGen = TestingUtilities.parse(pattern, NotMatchingStrategy.NEAR_MISS);
        Random random = new Random(3);
        for (int i = 0; i < 50; i++) {
            String value = rgxGen.generateNotMatching(random);
            assertFalse(compiled.matcher(value).matches(), () -> "'" + value + "' matches " + pattern);
        }
    }

    /**
     * {@code [^\\n]*} matches every string of printable characters: a not matching value needs a line break, which neither
     * strategy generates. RgxGen says so instead of returning a matching value.
     */
    @ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("com.github.curiousoddman.rgxgen.testutil.TestingUtilities#notMatchingStrategies")
    void patternMatchingAllPrintableValuesThrowsTest(NotMatchingStrategy strategy) {
        RgxGen rgxGen = TestingUtilities.parse("[^\\n]*", strategy);
        assertThrows(RgxGenGenerationException.class, () -> rgxGen.generateNotMatching(new Random(1)));
    }

    private static boolean isOneEditAwayFromMatch(Pattern compiled, String value) {
        StringBuilder sb = new StringBuilder(value);
        for (int pos = 0; pos <= value.length(); pos++) {
            if (pos < value.length()) {
                char original = sb.charAt(pos);
                sb.deleteCharAt(pos);
                if (compiled.matcher(sb).matches()) {
                    return true;
                }
                sb.insert(pos, original);
                for (char c = FIRST_PRINTABLE; c <= LAST_PRINTABLE; c++) {
                    sb.setCharAt(pos, c);
                    if (compiled.matcher(sb).matches()) {
                        return true;
                    }
                }
                sb.setCharAt(pos, original);
            }
            for (char c = FIRST_PRINTABLE; c <= LAST_PRINTABLE; c++) {
                sb.insert(pos, c);
                if (compiled.matcher(sb).matches()) {
                    return true;
                }
                sb.deleteCharAt(pos);
            }
        }
        return false;
    }
}
