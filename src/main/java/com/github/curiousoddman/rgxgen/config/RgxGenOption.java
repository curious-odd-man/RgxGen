package com.github.curiousoddman.rgxgen.config;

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

import com.github.curiousoddman.rgxgen.model.RgxGenCharsDefinition;
import com.github.curiousoddman.rgxgen.model.WhitespaceChar;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Enum of keys for available configuration options.
 */
public class RgxGenOption<T> {
    /**
     * For infinite patterns, such as {@code a+}, {@code a*} and {@code a{n,}} defines max limit for the repetitions.
     * Assuming:
     * - {@code a+} is equivalent to {@code a{1,}}
     * - {@code a*} is equivalent to {@code a{0,}}
     * Given that X is value for {@code INFINITE_PATTERN_REPETITION}, or default if not specified
     * <ul>
     *     <li>For {@code a{n,}}:</li>
     *     <li><ul>
     *         <li>Becomes {@code a{n,X}}</li>
     *     </ul></li>
     *     <li>For {@code a{n,m}}:</li>
     *     <li><ul>
     *         <li>Stays {@code a{n,m}}</li>
     *     </ul></li>
     * </ul>
     *
     * @defaultValue 100
     */
    public static final RgxGenOption<Integer> INFINITE_PATTERN_REPETITION = new RgxGenOption<>("generation.infinite.repeat", 100);

    /**
     * For patterns with repetition, such as {@code a+}, {@code a*}, {@code a{n,}} and {@code a{n,m}} defines min limit for the repetitions.
     * Note, in contrast to {@code INFINITE_PATTERN_REPETITION}, min repetition config overrides min repetition value if it is greater than defined in pattern.
     * Assuming:
     * - {@code a+} is equivalent to {@code a{1,}}
     * - {@code a*} is equivalent to {@code a{0,}}
     * Given that X is value for {@code GENERATION_MINIMUM_REPETITION}
     * <ul>
     *     <li>For {@code a{n,}}:</li>
     *     <li><ul>
     *         <li>X &lt; n stays {@code a{n,}}</li>
     *         <li>X &gt; n turns into {@code a{X,}}</li>
     *     </ul></li>
     *     <li>For {@code a{n,m}}:</li>
     *     <li><ul>
     *         <li>X &gt; m - RgxGenConfigurationException is thrown at generation time</li>
     *         <li>X &lt; n stays {@code a{n,m}}</li>
     *         <li>X &gt; n turns into {@code a{X,m}}</li>
     *     </ul></li>
     * </ul>
     *
     * @defaultValue 0
     */
    public static final RgxGenOption<Integer> GENERATION_MINIMUM_REPETITION = new RgxGenOption<>("generation.repeat.min", 0);

    /**
     * Flag to use case-insensitive matching.
     *
     * @defaultValue false
     */
    public static final RgxGenOption<Boolean> CASE_INSENSITIVE = new RgxGenOption<>("matching.case.insensitive", false);

    /**
     * Choose which characters dot pattern could generate.
     *
     * @defaultValue null
     */
    public static final RgxGenOption<RgxGenCharsDefinition> DOT_MATCHES_ONLY = new RgxGenOption<>("dot.matches.only", null);

    /**
     * Choose which characters \s pattern could generate.
     *
     * @defaultValue SPACE, TAB
     */
    public static final RgxGenOption<List<WhitespaceChar>> WHITESPACE_DEFINITION = new RgxGenOption<>("whitespace.matches", Arrays.asList(WhitespaceChar.SPACE, WhitespaceChar.TAB));

    /**
     * Maximum number of times a single generation is restarted when the {@code ^} and {@code $} anchors cannot be
     * satisfied on the path chosen so far.
     * <p>
     * For patterns with {@code ^} or {@code $} in the middle, RgxGen only chooses alternatives and repetition counts that
     * can still produce a matching value, so a restart is rarely needed. It is needed when a choice cannot be steered,
     * for example a back reference ({@code \1}) repeating text that contains an anchor, or a repetition count forced by
     * {@link #GENERATION_MINIMUM_REPETITION}. Each restart discards the partial value and generates from the beginning.
     * If all restarts fail, a {@link com.github.curiousoddman.rgxgen.RgxGenGenerationException} is thrown.
     * <p>
     * Patterns without anchors are never restarted. Values below 1 are treated as 1.
     *
     * @defaultValue 100
     */
    public static final RgxGenOption<Integer> ANCHOR_MAX_RESTARTS = new RgxGenOption<>("generation.anchor.max.restarts", 100);

    /**
     * Maximum number of attempts to generate a value for a pattern with lookarounds ({@code (?=...)}, {@code (?!...)},
     * {@code (?<=...)}, {@code (?<!...)}).
     * <p>
     * Lookarounds are zero-width assertions. RgxGen generates a candidate value ignoring them and then verifies it with
     * {@link java.util.regex.Pattern}. If none of the attempts satisfies the pattern, a
     * {@link com.github.curiousoddman.rgxgen.RgxGenGenerationException} is thrown.
     * Very restrictive lookarounds might need a higher value.
     *
     * @defaultValue 1000
     */
    public static final RgxGenOption<Integer> LOOKAROUND_MAX_ATTEMPTS = new RgxGenOption<>("generation.lookaround.max.attempts", 1000);

    /**
     * Maximum number of attempts to generate a not matching value.
     * <p>
     * Not matching values are verified with {@link java.util.regex.Pattern} against the whole pattern. If none of the
     * attempts produces a not matching value, a {@link com.github.curiousoddman.rgxgen.RgxGenGenerationException} is thrown.
     * The attempts are made in this order, all counted against this limit:
     * <ol>
     *     <li>{@link #NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS} values violating only a lookaround (patterns with
     *     lookarounds only),</li>
     *     <li>{@link #NOT_MATCHING_NEAR_MISS_ATTEMPTS} near misses ({@link NotMatchingStrategy#NEAR_MISS} only),</li>
     *     <li>{@link NotMatchingStrategy#INVERT} values for the remaining attempts.</li>
     * </ol>
     * Verification is skipped when Java cannot compile the pattern, or when {@link #DOT_MATCHES_ONLY} or
     * {@link #WHITESPACE_DEFINITION} is set (except for patterns with lookarounds, which are always verified).
     *
     * @defaultValue 1000
     */
    public static final RgxGenOption<Integer> NOT_MATCHING_MAX_ATTEMPTS = new RgxGenOption<>("generation.not.matching.max.attempts", 1000);

    /**
     * How not matching values are generated, see {@link NotMatchingStrategy}.
     * <p>
     * {@link NotMatchingStrategy#NEAR_MISS} falls back to {@link NotMatchingStrategy#INVERT} when Java's verdict cannot be
     * used to verify values (see {@link #NOT_MATCHING_MAX_ATTEMPTS}), or when no near miss is found.
     *
     * @defaultValue {@link NotMatchingStrategy#NEAR_MISS}
     */
    public static final RgxGenOption<NotMatchingStrategy> NOT_MATCHING_STRATEGY = new RgxGenOption<>("generation.not.matching.strategy", NotMatchingStrategy.NEAR_MISS);

    /**
     * {@link NotMatchingStrategy#INVERT}: how many times an alternative ({@code a|b|c}) is regenerated while its value
     * still matches the alternative.
     * <p>
     * {@code INVERT} breaks an alternative by generating a not matching value of a random branch and checking it against
     * the whole alternative, e.g. for {@code (\d|[a-z])} the inverted {@code \d} might produce {@code k}, which still
     * matches {@code [a-z]}, so another value is generated. Some alternatives match every value of the generated length,
     * such as {@code (\s|\S)}: no attempt can succeed, so after this many attempts the last value is kept and the
     * verification of the whole value (see {@link #NOT_MATCHING_MAX_ATTEMPTS}) decides. A higher value finds a not
     * matching branch more often in nested alternatives, at the cost of time on alternatives that always match.
     * Before 4.0 there was no limit, and such alternatives never finished.
     * <p>
     * Applies to {@code INVERT} values only, which includes the fallback of {@link NotMatchingStrategy#NEAR_MISS}.
     * Values below 1 are treated as 1.
     *
     * @defaultValue 100
     */
    public static final RgxGenOption<Integer> NOT_MATCHING_CHOICE_ATTEMPTS = new RgxGenOption<>("generation.not.matching.choice.attempts", 100);

    /**
     * {@link NotMatchingStrategy#NEAR_MISS}: how many of the {@link #NOT_MATCHING_MAX_ATTEMPTS} attempts break one part
     * of a matching value. The remaining attempts use {@link NotMatchingStrategy#INVERT}.
     * <p>
     * A near miss can still match the pattern, for example deleting a character from {@code a+b+} that repeats {@code a}
     * twice gives a value that matches. Such values are rejected and another near miss is tried. For patterns where
     * most near misses still match, a lower value reaches the {@code INVERT} fallback sooner.
     * {@code 0} makes {@code NEAR_MISS} behave as {@code INVERT}. Ignored for {@link NotMatchingStrategy#INVERT}.
     *
     * @defaultValue 100
     */
    public static final RgxGenOption<Integer> NOT_MATCHING_NEAR_MISS_ATTEMPTS = new RgxGenOption<>("generation.not.matching.near.miss.attempts", 100);

    /**
     * For patterns with lookarounds ({@code (?=...)}, {@code (?!...)}, {@code (?<=...)}, {@code (?<!...)}): how many of
     * the {@link #NOT_MATCHING_MAX_ATTEMPTS} attempts are spent first on values that violate only a lookaround.
     * <p>
     * Such a value is generated like a matching value, but ignoring the lookarounds. If it does not satisfy the
     * lookarounds, it is returned as the not matching value: everything but a lookaround matches, e.g. {@code BG123456}
     * for {@code ^(?!BG)[A-Z]{2}[0-9]{6}$}. When lookarounds are rarely violated (here: in 1 of 676 values), these
     * attempts are mostly wasted, so the default is low. The remaining attempts are made according to
     * {@link #NOT_MATCHING_STRATEGY}. {@code 0} disables this step.
     *
     * @defaultValue 10
     */
    public static final RgxGenOption<Integer> NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS = new RgxGenOption<>("generation.not.matching.lookaround.violation.attempts", 10);

    /**
     * Unique values iteration for patterns with lookarounds or with anchors ({@code ^}, {@code $}) in the middle of the
     * pattern might need to skip values that do not match. This option limits how many values in a row can be skipped.
     * When the limit is reached, the iteration stops: {@code hasNext()} returns {@code false}.
     *
     * @defaultValue 10000
     */
    public static final RgxGenOption<Integer> UNIQUE_MAX_CONSECUTIVE_REJECTIONS = new RgxGenOption<>("generation.unique.max.rejections", 10_000);


    private final String key;
    private final T defaultValue;

    /**
     * Create an option with specific key and default value
     *
     * @param key          unique identifier of the option
     * @param defaultValue default value
     */
    public RgxGenOption(String key, T defaultValue) {
        this.key = key;
        this.defaultValue = defaultValue;
    }

    /**
     * Get value from the properties object.
     *
     * @param properties object to get value from
     * @return value from properties, if present. Default otherwise.
     */
    public T getFromPropertiesOrDefault(RgxGenProperties properties) {
        return Optional.ofNullable(properties)
                .map(props -> (T) props.get(key))
                .orElse(defaultValue);
    }

    /**
     * Get value from the properties object.
     *
     * @param properties object to get value from
     * @return value from properties, if present
     */
    public Optional<T> getFromProperties(RgxGenProperties properties) {
        return Optional.ofNullable(properties)
                .map(props -> (T) props.get(key));
    }

    /**
     * Associates {@code value} for this option in the properties
     *
     * @param properties properties to add to
     * @param value      a value
     */
    public void setInProperties(RgxGenProperties properties, T value) {
        Objects.requireNonNull(value);
        properties.put(key, value);
    }

    @Override
    public String toString() {
        return key;
    }
}
