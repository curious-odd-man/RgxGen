package com.github.curiousoddman.rgxgen.testutil;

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

import com.github.curiousoddman.rgxgen.RgxGen;
import com.github.curiousoddman.rgxgen.iterators.StringIterator;

import java.util.*;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test oracle based on {@link java.util.regex}: the source of truth for what a pattern matches.
 */
public final class RegexOracle {
    private RegexOracle() {
    }

    /**
     * Enumerates every string over {@code alphabet} with length {@code <= maxLen} and returns those that
     * {@link java.util.regex.Matcher#matches()} accepts.
     */
    public static Set<String> bruteForce(String pattern, String alphabet, int maxLen) {
        Pattern p = Pattern.compile(pattern);
        // TODO: Is performance ok? Sort once in the end may be faster.
        Set<String> result = new TreeSet<>(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        List<String> current = List.of("");
        for (int len = 0; len <= maxLen; len++) {
            List<String> next = new ArrayList<>(current.size() * alphabet.length());
            for (String s : current) {
                if (p.matcher(s).matches()) {
                    result.add(s);
                }
                for (int i = 0; i < alphabet.length(); i++) {
                    next.add(s + alphabet.charAt(i));
                }
            }
            current = next;
        }
        return result;
    }

    /**
     * Literal characters a pattern can produce, used as brute-force alphabet: letters, digits and a few punctuation marks.
     */
    public static String literalAlphabet(String pattern) {
        StringBuilder sb = new StringBuilder();
        pattern.chars()
                .filter(c -> Character.isLetterOrDigit(c) || c == ',' || c == ' ' || c == '-' || c == '>')
                .distinct()
                .forEach(c -> sb.append((char) c));
        return sb.toString();
    }

    /**
     * Generates {@code n} values with a seeded random and asserts every one of them fully matches the pattern.
     */
    public static void assertAllGeneratedMatch(RgxGen rgxGen, String pattern, int n, long seed) {
        Pattern p = Pattern.compile(pattern);
        Random random = new Random(seed);
        for (int i = 0; i < n; i++) {
            String value = rgxGen.generate(random);
            assertTrue(p.matcher(value).matches(), () -> "Generated value '" + value + "' does not match " + pattern);
        }
    }

    /**
     * Collects up to {@code limit} values from {@link RgxGen#iterateUnique()} and asserts that all of them match
     * and that there are no duplicates.
     */
    public static List<String> collectUnique(RgxGen rgxGen, String pattern, int limit) {
        return collectUnique(rgxGen, pattern, limit, false);
    }

    /**
     * @param allowDuplicates unique iteration can produce duplicates when several paths produce the same value
     *                        (documented limitation, e.g. {@code (a|a)})
     */
    public static List<String> collectUnique(RgxGen rgxGen, String pattern, int limit, boolean allowDuplicates) {
        Pattern p = Pattern.compile(pattern);
        StringIterator it = rgxGen.iterateUnique();
        List<String> values = new ArrayList<>();
        while (values.size() < limit && it.hasNext()) {
            values.add(it.next());
        }
        for (String value : values) {
            assertTrue(p.matcher(value).matches(), () -> "Unique value '" + value + "' does not match " + pattern + "; all values: " + values);
        }
        if (!allowDuplicates) {
            assertEquals(new HashSet<>(values).size(), values.size(), () -> "Duplicates in unique values: " + values);
        }
        return values;
    }

    /**
     * Asserts that the unique values produced by RgxGen are exactly the brute-force truth.
     */
    public static void assertUniqueEqualsTruth(String pattern, String alphabet, int maxLen) {
        assertUniqueEqualsTruth(pattern, alphabet, maxLen, false);
    }

    public static void assertUniqueEqualsTruth(String pattern, String alphabet, int maxLen, boolean allowDuplicates) {
        Set<String> truth = bruteForce(pattern, alphabet, maxLen);
        List<String> unique = collectUnique(RgxGen.parse(pattern), pattern, 10_000, allowDuplicates);
        Set<String> uniqueWithinLimit = new TreeSet<>(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        for (String s : unique) {
            if (s.length() <= maxLen) {
                uniqueWithinLimit.add(s);
            }
        }
        assertEquals(truth, uniqueWithinLimit, "Unique values differ from java.util.regex truth for " + pattern);
    }
}
