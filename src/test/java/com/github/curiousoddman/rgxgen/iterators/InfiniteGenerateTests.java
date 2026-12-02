package com.github.curiousoddman.rgxgen.iterators;

import com.github.curiousoddman.rgxgen.RgxGen;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

public class InfiniteGenerateTests {
    private static final int ITERATIONS = 100;

    public static Stream<Arguments> data() {
        return Stream.of(
                Arguments.of("a*"),
                Arguments.of("aa+"),
                Arguments.of("a.*"),
                Arguments.of("a+"),
                Arguments.of("za*"),
                Arguments.of("za+")
        );
    }

    /**
     * Lookarounds are zero-width (since 4.0): these patterns have exactly one value.
     */
    @ParameterizedTest
    @ValueSource(strings = {"foo(?!bar)", "(?<!not)foo"})
    public void negativeLookaroundsHaveSingleValueTest(String aRegex) {
        StringIterator stringIterator = RgxGen.parse(aRegex).iterateUnique();
        assertTrue(stringIterator.hasNext());
        assertEquals("foo", stringIterator.next());
        assertFalse(stringIterator.hasNext());
    }


    @ParameterizedTest
    @MethodSource("data")
    public void generateTest(String aRegex) {
        Pattern p = Pattern.compile(aRegex);
        RgxGen rgxGen = RgxGen.parse(aRegex);
        for (int i = 0; i < ITERATIONS; i++) {
            String s = rgxGen.generate();
            assertTrue(p.matcher(s)
                    .matches(), s);
        }
    }

    @ParameterizedTest
    @MethodSource("data")
    public void aLotOfValuesAvailableTest(String aRegex) {
        Pattern p = Pattern.compile(aRegex);
        RgxGen rgxGen = RgxGen.parse(aRegex);
        StringIterator stringIterator = rgxGen.iterateUnique();
        Set<String> set = new HashSet<>();

        for (int i = 0; i < ITERATIONS; i++) {
            String next = stringIterator.next();
            assertTrue(stringIterator.hasNext());
            assertTrue(p.matcher(next)
                    .matches(), next);
            assertFalse(set.contains(next), "Duplicate value: " + next);
            set.add(next);
        }
    }
}
