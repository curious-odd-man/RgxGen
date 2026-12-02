package com.github.curiousoddman.rgxgen;

/* **************************************************************************
   Copyright 2019 Vladislavs Varslavans

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
/* **************************************************************************/

import com.github.curiousoddman.rgxgen.config.NotMatchingStrategy;
import com.github.curiousoddman.rgxgen.data.DollarAndCaretPatterns;
import com.github.curiousoddman.rgxgen.data.LookaroundPatterns;
import com.github.curiousoddman.rgxgen.parsing.dflt.PatternDoesNotMatchAnythingException;
import com.github.curiousoddman.rgxgen.testutil.TestingUtilities;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigInteger;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.github.curiousoddman.rgxgen.testutil.RegexOracle.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks RgxGen against {@link java.util.regex} for patterns with zero-width assertions: anchors and lookarounds.
 */
public class AssertionsOracleTests {
    private static final int GENERATIONS = 2_000;

    @Nested
    class TestData {
        /**
         * The expected values in {@link DollarAndCaretPatterns.Optimizable} must be what java.util.regex really matches.
         */
        @ParameterizedTest
        @EnumSource(DollarAndCaretPatterns.Optimizable.class)
        void optimizableExpectedValuesAreTheTruth(DollarAndCaretPatterns.Optimizable p) {
            int maxLen = p.getUniqueValues().stream().mapToInt(String::length).max().orElse(0) + 1;
            Set<String> truth = bruteForce(p.getPattern(), literalAlphabet(p.getPattern()), maxLen);
            assertEquals(new TreeSet<>(truth), new TreeSet<>(p.getUniqueValues()));
        }
    }

    @Nested
    class Anchors {
        @ParameterizedTest
        @EnumSource(DollarAndCaretPatterns.Optimizable.class)
        void generatedValuesMatch(DollarAndCaretPatterns.Optimizable p) {
            assertAllGeneratedMatch(RgxGen.parse(p.getPattern()), p.getPattern(), GENERATIONS, 42);
        }

        @ParameterizedTest
        @EnumSource(DollarAndCaretPatterns.EdgeCasesPotentialTrouble.class)
        void edgeCasesGeneratedValuesMatch(DollarAndCaretPatterns.EdgeCasesPotentialTrouble p) {
            assertAllGeneratedMatch(RgxGen.parse(p.getPattern()), p.getPattern(), GENERATIONS, 42);
        }

        @ParameterizedTest
        @EnumSource(DollarAndCaretPatterns.Optimizable.class)
        void uniqueValuesAreTheTruth(DollarAndCaretPatterns.Optimizable p) {
            List<String> unique = collectUnique(RgxGen.parse(p.getPattern()), p.getPattern(), 1_000);
            assertEquals(new TreeSet<>(p.getUniqueValues()), new TreeSet<>(unique));
        }

        @ParameterizedTest
        @EnumSource(DollarAndCaretPatterns.EdgeCasesPotentialTrouble.class)
        void edgeCasesUniqueValuesMatch(DollarAndCaretPatterns.EdgeCasesPotentialTrouble p) {
            collectUnique(RgxGen.parse(p.getPattern()), p.getPattern(), 1_000);
        }

        @ParameterizedTest
        @EnumSource(DollarAndCaretPatterns.Optimizable.class)
        void estimationIsExact(DollarAndCaretPatterns.Optimizable p) {
            Optional<BigInteger> estimation = RgxGen.parse(p.getPattern()).getUniqueEstimation();
            assertEquals(Optional.of(BigInteger.valueOf(p.getUniqueValues().size())), estimation);
        }

        public static Stream<Arguments> optimizablePatternsWithStrategies() {
            return TestingUtilities.withNotMatchingStrategies(Arrays.stream(DollarAndCaretPatterns.Optimizable.values()).map(Arguments::of));
        }

        /**
         * Not matching values of patterns with anchors in the middle, for both strategies.
         */
        @ParameterizedTest(name = "{0} {1}")
        @MethodSource("optimizablePatternsWithStrategies")
        void notMatchingValuesDoNotMatch(DollarAndCaretPatterns.Optimizable p, NotMatchingStrategy strategy) {
            Pattern compiled = Pattern.compile(p.getPattern());
            RgxGen rgxGen = TestingUtilities.parse(p.getPattern(), strategy);
            Random random = new Random(11);
            for (int i = 0; i < 500; i++) {
                String value = rgxGen.generateNotMatching(random);
                assertFalse(compiled.matcher(value).matches(), () -> "Not matching value '" + value + "' matches " + p.getPattern());
            }
        }

        @ParameterizedTest
        @EnumSource(DollarAndCaretPatterns.MatchingNothing.class)
        void matchesNothing(DollarAndCaretPatterns.MatchingNothing p) {
            assertTrue(bruteForce(p.getPattern(), literalAlphabet(p.getPattern()), 4).isEmpty());
            assertThrows(PatternDoesNotMatchAnythingException.class, () -> RgxGen.parse(p.getPattern()));
        }

        /**
         * Patterns that the parser used to accept or reject by looking at the characters around ^ and $.
         * Now RgxGen must reject exactly those that java.util.regex cannot match (no MULTILINE mode).
         */
        @ParameterizedTest
        @ValueSource(strings = {"a$\n^b", "a\n^b", "a$\nb", "(a\n^|c)", "(a$|c)\nx", "a$^b", "$^", "^^", "a$b", "a^b", "a^",
                "$b", "(a^)", "(a^|c^)", "(a^|c)", "(a^|c)\nx", "(a)^x", "x$(a)", "a$\n", "a$\r\n", "a$\n\n", "(^a)+", "(b$)+",
                "a$b?", "a$(b)?", "x?^a", "(x|)^a", "a$(|b)c*"})
        void anchorPlacementsAgreeWithJava(String pattern) {
            Set<String> truth = bruteForce(pattern, literalAlphabet(pattern) + "\n\r", 4);
            if (truth.isEmpty()) {
                assertThrows(PatternDoesNotMatchAnythingException.class, () -> RgxGen.parse(pattern), () -> "Java matches nothing for " + pattern);
            } else {
                assertDoesNotThrow(() -> RgxGen.parse(pattern), () -> "Java matches " + truth + " for " + pattern);
            }
        }

        /**
         * Valid patterns that the parser used to reject with "After dollar only new line is allowed!".
         */
        @ParameterizedTest
        @ValueSource(strings = {"a$b?", "a$(b)?", "a$\\n?", "a$\n?", "a$\r\n", "(a$|b)c?", "x?^a", "(x|)^a", "a$(|b)c*", "$^", "^^", "(a^|c)"})
        void anchorsBeforeOptionalPartsGeneration(String pattern) {
            assertAllGeneratedMatch(RgxGen.parse(pattern), pattern, GENERATIONS, 7);
        }

        @ParameterizedTest
        @ValueSource(strings = {"a$b?", "a$(b)?", "(a$|b)c?", "x?^a", "(x|)^a", "a$(|b)c*", "$^", "^^", "(a^|c)"})
        void anchorsBeforeOptionalPartsUnique(String pattern) {
            assertUniqueEqualsTruth(pattern, literalAlphabet(pattern), 4);
        }

        public static Stream<String> fuzzPatterns() {
            Random random = new Random(2026);
            return IntStream.range(0, 400).mapToObj(i -> PatternFuzzer.pattern(random, 3));
        }

        /**
         * Random small patterns with anchors: every generated value must match, and RgxGen must reject exactly the patterns
         * that java.util.regex cannot match.
         */
        @ParameterizedTest
        @MethodSource("fuzzPatterns")
        void fuzzedPatternsGenerateValidValues(String pattern) {
            Set<String> truth = bruteForce(pattern, "ab", 8);
            RgxGen rgxGen;
            try {
                rgxGen = RgxGen.parse(pattern);
            } catch (PatternDoesNotMatchAnythingException e) {
                assertTrue(truth.isEmpty(), () -> "RgxGen says '" + pattern + "' matches nothing, but Java matches " + truth);
                return;
            }
            assertAllGeneratedMatch(rgxGen, pattern, 300, 1);
        }

        /**
         * Random small patterns with anchors; RgxGen must agree with java.util.regex on every one of them.
         */
        @ParameterizedTest
        @MethodSource("fuzzPatterns")
        void fuzzedPatternsAgreeWithJava(String pattern) {
            Set<String> truth = bruteForce(pattern, "ab", 6);
            RgxGen rgxGen;
            try {
                rgxGen = RgxGen.parse(pattern);
            } catch (PatternDoesNotMatchAnythingException e) {
                // Truth is computed up to length 6 only; generated fuzz patterns are short enough for that to be conclusive.
                assertTrue(truth.isEmpty(), () -> "RgxGen says '" + pattern + "' matches nothing, but Java matches " + truth);
                return;
            }
            assertAllGeneratedMatch(rgxGen, pattern, 300, 1);
            // Fuzzed patterns are highly ambiguous ((a|), nested optionals): duplicates are a known limitation of unique iteration
            assertUniqueEqualsTruth(pattern, "ab", 6, true);
        }
    }

    @Nested
    class Lookarounds {
        @ParameterizedTest
        @EnumSource(LookaroundPatterns.class)
        void generatedValuesMatch(LookaroundPatterns p) {
            assertAllGeneratedMatch(RgxGen.parse(p.getPattern()), p.getPattern(), GENERATIONS, 42);
        }

        @ParameterizedTest
        @EnumSource(LookaroundPatterns.class)
        void uniqueValuesMatch(LookaroundPatterns p) {
            collectUnique(RgxGen.parse(p.getPattern()), p.getPattern(), 200);
        }

        public static Stream<Arguments> lookaroundPatternsWithStrategies() {
            return TestingUtilities.withNotMatchingStrategies(Arrays.stream(LookaroundPatterns.values()).map(Arguments::of));
        }

        @ParameterizedTest(name = "{0} {1}")
        @MethodSource("lookaroundPatternsWithStrategies")
        void notMatchingValuesDoNotMatch(LookaroundPatterns p, NotMatchingStrategy strategy) {
            Pattern compiled = Pattern.compile(p.getPattern());
            RgxGen rgxGen = TestingUtilities.parse(p.getPattern(), strategy);
            Random random = new Random(3);
            for (int i = 0; i < 500; i++) {
                String value = rgxGen.generateNotMatching(random);
                assertFalse(compiled.matcher(value).matches(), () -> "Not matching value '" + value + "' matches " + p.getPattern());
            }
        }

        @ParameterizedTest
        @EnumSource(LookaroundPatterns.Unsatisfiable.class)
        void unsatisfiableLookaroundsThrow(LookaroundPatterns.Unsatisfiable p) {
            RgxGen rgxGen = RgxGen.parse(p.getPattern());
            assertThrows(RgxGenGenerationException.class, rgxGen::generate);
        }

        @ParameterizedTest
        @ValueSource(strings = {"(?!B)[AB]", "[AB](?<!A)", "(?=a)[ab]{2}", "[ab](?<=b)[ab]", "(?!ab)[ab]{2}"})
        void uniqueValuesAreTheTruth(String pattern) {
            assertUniqueEqualsTruth(pattern, "AB".equals(literalAlphabet(pattern)) ? "AB" : literalAlphabet(pattern), 3);
        }
    }

    /**
     * Builds random small regex patterns over the alphabet {a, b} with anchors, optional parts, alternations and
     * bounded repetitions.
     */
    static final class PatternFuzzer {
        private PatternFuzzer() {
        }

        static String pattern(Random random, int depth) {
            int parts = 1 + random.nextInt(3);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts; i++) {
                sb.append(term(random, depth));
            }
            return sb.toString();
        }

        private static String term(Random random, int depth) {
            int kind = depth <= 0 ? random.nextInt(4) : random.nextInt(8);
            return switch (kind) {
                case 0, 1 -> random.nextBoolean() ? "a" : "b";
                case 2 -> "^";
                case 3 -> "$";
                case 4 -> "(" + pattern(random, depth - 1) + "|" + pattern(random, depth - 1) + ")";
                case 5 -> "(" + pattern(random, depth - 1) + ")?";
                case 6 -> "(" + pattern(random, depth - 1) + "){0,2}";
                default -> "(" + pattern(random, depth - 1) + "|)";
            };
        }
    }
}
