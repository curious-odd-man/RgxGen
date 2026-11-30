package com.github.curiousoddman.rgxgen;

import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.iterators.StringIterator;
import com.github.curiousoddman.rgxgen.parsing.dflt.RgxGenParseException;
import com.github.curiousoddman.rgxgen.testutil.TestingUtilities;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigInteger;
import java.util.*;
import java.util.regex.Pattern;

import static com.github.curiousoddman.rgxgen.parsing.dflt.ConstantsProvider.BIG_INTEGER_TWO;
import static org.junit.jupiter.api.Assertions.*;

public class RegressionTests {

    @Test
    public void bug23_parseEscapeCharacterInSquareBracketsTest() {
        String pattern = "[A-Z0-9'\\-/\\.\\s]{0,2}";
        Pattern compile = Pattern.compile(pattern);
        RgxGen rgxGen = RgxGen.parse(pattern);
        assertNotNull(rgxGen); // Not throwing an exception is a success
        StringIterator stringIterator = rgxGen.iterateUnique();
        while (stringIterator.hasNext()) {
            assertTrue(compile.matcher(stringIterator.next())
                    .matches());
        }
    }

    @Test
    public void bug31_topLevelChoiceIsNotRecognizedTest() {
        String pattern = "1|2";
        RgxGen rgxGen = RgxGen.parse(pattern);
        assertNotNull(rgxGen); // Not throwing an exception is a success
        StringIterator stringIterator = rgxGen.iterateUnique();
        assertEquals(BIG_INTEGER_TWO, rgxGen.getUniqueEstimation()
                .orElse(null));
        assertEquals("1", stringIterator.next());
        assertEquals("2", stringIterator.next());
        assertFalse(stringIterator.hasNext());
    }

    @Test
    public void bug32_capAndDollarInTheMiddleAreNotHandledTest() {
        String pattern = "(^x|y$)";
        final RgxGen rgxGen = RgxGen.parse(pattern);
        assertNotNull(rgxGen); // Not throwing an exception is a success
        final StringIterator stringIterator = rgxGen.iterateUnique();
        assertEquals(BigInteger.valueOf(2), rgxGen.getUniqueEstimation()
                .orElse(null));
        assertEquals("x", stringIterator.next());
        assertEquals("y", stringIterator.next());
        assertFalse(stringIterator.hasNext());
    }

    @Test
    public void bug53_incorrectHandlingOfDashInSquareBracketsTest() {
        String pattern = "^[a-zA-Z0-9-._:]*$";
        Pattern compile = Pattern.compile(pattern);
        RgxGen rgxGen = RgxGen.parse(pattern);
        assertNotNull(rgxGen); // Not throwing an exception is a success
        for (int i = 0; i < 100; i++) {
            String generated = rgxGen.generate();
            assertTrue(compile.matcher(generated)
                    .matches(), '\'' + generated + "' for pattern '" + pattern + '\'');
        }
    }

    @Test
    public void bug53_incorrectHandlingOfDashInSquareBracketsVariation1Test() {
        String pattern = "[\\s-a]";
        Pattern compile = Pattern.compile(pattern);
        RgxGen rgxGen = RgxGen.parse(pattern);
        assertNotNull(rgxGen); // Not throwing an exception is a success
        for (int i = 0; i < 100; i++) {
            String generated = rgxGen.generate();
            assertTrue(compile.matcher(generated)
                    .matches(), '\'' + generated + "' for pattern '" + pattern + '\'');
        }
    }

    @Test
    public void bug61_iterateUniqueProducesIncorrectPatternTest() {
        RgxGen rgxGen = RgxGen.parse("a?b|c");
        StringIterator noGroupIterator = rgxGen.iterateUnique();
        RgxGen rgxGen1 = RgxGen.parse("(a?b)|c");
        StringIterator withGroupIterator = rgxGen1.iterateUnique();
        while (noGroupIterator.hasNext()) {
            assertTrue(withGroupIterator.hasNext());
            String next = noGroupIterator.next();
            String next1 = withGroupIterator.next();
            System.out.println('\'' + next + "' : '" + next1 + '\'');
            assertEquals(next, next1);
        }

        assertFalse(withGroupIterator.hasNext());
    }

    @Test
    void bug112_infinitePatternRepetitionPropertyDoesNotWorkInGenerateUniqueTest() {
        RgxGenProperties rgxGenProperties = new RgxGenProperties();
        RgxGenOption.INFINITE_PATTERN_REPETITION.setInProperties(rgxGenProperties, 1);
        RgxGen rgxGen = RgxGen.parse(rgxGenProperties, "[0-9]+");

        StringIterator stringIterator = rgxGen.iterateUnique();
        List<String> values = new ArrayList<>();

        int count = 0;
        while (stringIterator.hasNext()) {
            values.add(stringIterator.next());
            count++;
            if (count > 10) {
                fail("Expected only 10 unique values, due to INFINITE_PATTERN_REPETITION limit");
            }
        }
        assertEquals(List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9"), values);
    }

    @Test
    void bug116_supportForNamedCaptureGroupTest() {
        String pattern = "^(?<parliamentaryTerm>[0-9]{1,2})$";
        assertDoesNotThrow(() -> RgxGen.parse(pattern));
    }

    @Test
    void feature124_optionForMinRepetitionTest() {
        RgxGenProperties rgxGenProperties = new RgxGenProperties();
        RgxGenOption.INFINITE_PATTERN_REPETITION.setInProperties(rgxGenProperties, 1);
        RgxGenOption.GENERATION_MINIMUM_REPETITION.setInProperties(rgxGenProperties, 1);

        RgxGen parse = RgxGen.parse(rgxGenProperties, ".*");
        for (int i = 0; i < 10; i++) {
            assertEquals(
                    1,
                    parse.generate(new Random(1234)).length()
            );
        }
    }

    @Test
    void bug120_dollarInsideTheExpressionTest() throws IOException {
        String pattern = "(axx$|byy)czz";       // NOTE: axx$ can never be used for a matching pattern
        RgxGen rgxGen = RgxGen.parse(pattern);
        Random random = new Random(99);
        for (int i = 0; i < 10; i++) {
            assertEquals("byyczz", rgxGen.generate(random));
        }
    }

    @Test
    void bug120_caretInsideTheExpressionTest() {
        String pattern = "czz(^axx|byy)";       // NOTE: ^axx can never be used for a matching pattern
        RgxGen rgxGen = RgxGen.parse(pattern);
        Random random = new Random(101);
        for (int i = 0; i < 10; i++) {
            assertEquals("czzbyy", rgxGen.generate(random));
        }
    }

    @Test
    void bug120_originalExpressionSubmittedTest() throws IOException {
        String pattern = "^((1$|1,){0,1}(2$|2,){0,1}(3$|3,){0,1}(4$|4,){0,1}(5$|5,){0,1}(6$|6,){0,1}(7$|7,){0,1}(8$|8,){0,1}(9$|9,){0,1}(10$|10,){0,1}(11$|11,){0,1}(12$){0,1})$";
        RgxGen rgxGen = RgxGen.parse(pattern);
        for (int i = 0; i < 1000; i++) {
            String generate = rgxGen.generate();
            assertTrue(Pattern.compile(pattern).matcher(generate).matches(), generate);
            if (generate.isEmpty()) {
                continue;   // An empty list is a valid value as well
            }
            List<Integer> list = Arrays.stream(generate.split(",")).map(Integer::valueOf).toList();
            List<Integer> orderedList = list.stream().sorted().toList();
            assertEquals(orderedList, list);
            IntSummaryStatistics intSummaryStatistics = list.stream().mapToInt(v -> v).summaryStatistics();
            assertTrue(intSummaryStatistics.getMin() >= 1);
            assertTrue(intSummaryStatistics.getMax() <= 12);
        }
    }

    @Test
    void bug63_negativeLookaheadProducesInvalidValuesTest() {
        String pattern = "^((?!(BG|GB|KN|NK|NT|TN|ZZ)|(D|F|I|Q|U|V)[A-Z]|[A-Z](D|F|I|O|Q|U|V))[A-Z]{2})[0-9]{6}[A-D]?$";
        RgxGen rgxGen = RgxGen.parse(pattern);
        Pattern compiled = Pattern.compile(pattern);
        Random random = new Random(63);
        for (int i = 0; i < 1000; i++) {
            String generated = rgxGen.generate(random);
            assertTrue(compiled.matcher(generated).matches(), generated);
        }
    }

    /**
     * Unique iteration of zero repetitions used to return one repetition as well: `ab{0}` produced "a" and "ab".
     */
    @Test
    void zeroRepetitionsUniqueValuesTest() {
        assertEquals(List.of("a"), TestingUtilities.iteratorToList(RgxGen.parse("ab{0}").iterateUnique()));
        assertEquals(List.of("ac"), TestingUtilities.iteratorToList(RgxGen.parse("a(b){0}c").iterateUnique()));
        assertEquals(List.of(""), TestingUtilities.iteratorToList(RgxGen.parse("(b){0}").iterateUnique()));
    }

    /**
     * Anchors produced no unique values at all: `^` failed with IndexOutOfBoundsException and `^$` returned nothing.
     */
    @Test
    void anchorsOnlyUniqueValuesTest() {
        assertEquals(List.of(""), TestingUtilities.iteratorToList(RgxGen.parse("^").iterateUnique()));
        assertEquals(List.of(""), TestingUtilities.iteratorToList(RgxGen.parse("^$").iterateUnique()));
    }

    /**
     * #107: generate() returned values that do not match, e.g. {@code abc(dfCxVLcJ P1&y~pw|Te...}.
     * Lookarounds are zero-width: this pattern consumes nothing, while both lookaheads need text after the position,
     * so no string can fully match it. RgxGen must say so instead of returning a non-matching value.
     */
    @Test
    void bug107_lookaroundsProduceNotMatchingValuesTest() {
        String pattern = "(?=(abc.*))(?=([a-z0-5]*))";
        RgxGen rgxGen = RgxGen.parse(pattern);
        assertThrows(RgxGenGenerationException.class, () -> rgxGen.generate(new Random(1234)));
    }

    /**
     * #90: a reversed character range failed with {@code IllegalArgumentException: Illegal Capacity: -24} for {@code [z-a]}
     * (today: {@code IllegalArgumentException: bound must be positive}, thrown from generate()).
     * Java rejects it as "Illegal character range"; RgxGen should reject it while parsing, with a parse exception.
     */
    @Disabled("Open bug #90: reversed character range is not rejected while parsing")
    @Test
    void bug90_reversedCharacterRangeIsRejectedTest() {
        assertThrows(RgxGenParseException.class, () -> RgxGen.parse("[z-a]"));
    }

    /**
     * #90: the pattern from the issue no longer throws, but generates values Java does not match (e.g. {@code :]\]]]]}):
     * nested character classes ({@code [\\i-[:]]} is the union of {@code \ i -} and {@code [:]}) are not supported.
     */
    @Disabled("Open bug #90: nested character classes such as [a-[:]] are not supported")
    @Test
    void bug90_nestedCharacterClassTest() {
        String pattern = "[\\\\i-[:]][\\\\c-[:]]*";
        RgxGen rgxGen = RgxGen.parse(pattern);
        Pattern compiled = Pattern.compile(pattern);
        Random random = new Random(90);
        for (int i = 0; i < 100; i++) {
            String generated = rgxGen.generate(random);
            assertTrue(compiled.matcher(generated).matches(), generated);
        }
    }

    /**
     * #70: a malformed pattern with a chain of quantifiers ({@code :+++++...}) is accepted and each {@code +} becomes
     * another nested repetition, so generate() fails with {@code OutOfMemoryError}.
     * Java rejects a quantifier after a possessive quantifier ("Dangling meta character '+'"); RgxGen should reject it
     * while parsing as well.
     */
    @Disabled("Open bug #70: chained quantifiers (a+++) are accepted and generation runs out of memory")
    @Test
    void bug70_chainedQuantifiersAreRejectedTest() {
        byte[] bytes = {40, -37, -91, 41, 42, 48, 58, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 43, 47, 42, -17, 1, 0, 0, 43, -3, 46};
        String pattern = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        assertThrows(RgxGenParseException.class, () -> RgxGen.parse(pattern));
        assertThrows(RgxGenParseException.class, () -> RgxGen.parse("a+++"));
        assertThrows(RgxGenParseException.class, () -> RgxGen.parse("a**"));
    }

    /**
     * #106: the negative lookahead was generated as extra characters, e.g. {@code yl[>B4BemOeLW2...} for an identifier
     * pattern. Lookarounds are zero-width now, and values are verified.
     */
    @Test
    void bug106_lookaheadBreaksPatternTest() {
        String pattern = "^(?!(False|True)$)[a-zA-Z_][\\w]*$";
        RgxGen rgxGen = RgxGen.parse(pattern);
        Pattern compiled = Pattern.compile(pattern);
        Random random = new Random(106);
        for (int i = 0; i < 1000; i++) {
            String generated = rgxGen.generate(random);
            assertTrue(compiled.matcher(generated).matches(), generated);
        }

        // The excluded values are rarely generated at random: check the exclusion itself on a narrowed pattern
        String narrowed = "^(?!(False|True)$)(False|True|Maybe)$";
        RgxGen narrowedRgxGen = RgxGen.parse(narrowed);
        for (int i = 0; i < 100; i++) {
            assertEquals("Maybe", narrowedRgxGen.generate(random));
        }
        assertEquals(List.of("Maybe"), TestingUtilities.iteratorToList(narrowedRgxGen.iterateUnique()));
    }
}
