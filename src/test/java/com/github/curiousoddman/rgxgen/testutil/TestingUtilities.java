package com.github.curiousoddman.rgxgen.testutil;


import com.github.curiousoddman.rgxgen.RgxGen;
import com.github.curiousoddman.rgxgen.config.NotMatchingStrategy;
import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import org.junit.jupiter.params.provider.Arguments;

import java.math.BigInteger;
import java.util.*;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

import static com.github.curiousoddman.rgxgen.parsing.dflt.ConstantsProvider.MAX_UNICODE_CHARACTER;
import static com.github.curiousoddman.rgxgen.parsing.dflt.ConstantsProvider.SPACE_ASCII_CODE;

public final class TestingUtilities {
    public static final BigInteger BIG_INTEGER_MINUS_ONE = BigInteger.valueOf(-1);

    public static <T> List<T> iteratorToList(Iterator<T> it) {
        List<T> lst = new ArrayList<>(100);

        while (it.hasNext()) {
            T next = it.next();
            lst.add(next);
        }

        return lst;
    }

    /**
     * This method helps to overcome the issue that is described here: StrangeBehaviourTests::randomIsNotSoRandomTest
     *
     * @param seed seed value
     * @return new Random()
     */
    /**
     * @return all not matching strategies: tests of {@link RgxGen#generateNotMatching()} run once per strategy
     */
    public static Stream<NotMatchingStrategy> notMatchingStrategies() {
        return Arrays.stream(NotMatchingStrategy.values());
    }

    /**
     * Appends each not matching strategy to each set of arguments, so that a test runs once per strategy.
     */
    public static Stream<Arguments> withNotMatchingStrategies(Stream<Arguments> arguments) {
        return arguments.flatMap(args -> notMatchingStrategies().map(strategy -> {
            Object[] original = args.get();
            Object[] extended = Arrays.copyOf(original, original.length + 1);
            extended[original.length] = strategy;
            return Arguments.of(extended);
        }));
    }

    /**
     * @param properties properties to extend, or {@code null}
     * @return properties with the not matching strategy set
     */
    public static RgxGenProperties withNotMatchingStrategy(RgxGenProperties properties, NotMatchingStrategy strategy) {
        RgxGenProperties result = properties == null ? new RgxGenProperties() : properties;
        RgxGenOption.NOT_MATCHING_STRATEGY.setInProperties(result, strategy);
        return result;
    }

    public static RgxGen parse(String pattern, NotMatchingStrategy strategy) {
        return RgxGen.parse(withNotMatchingStrategy(null, strategy), pattern);
    }

    /**
     * Golden files folder for not matching values: the default strategy keeps {@code notmatching}.
     */
    public static String notMatchingFolder(NotMatchingStrategy strategy) {
        return strategy == RgxGenOption.NOT_MATCHING_STRATEGY.getFromPropertiesOrDefault(null)
                ? "notmatching"
                : "notmatching-" + strategy.name().toLowerCase().replace('_', '-');
    }

    public static RandomGenerator newRandom(int seed) {
        RandomGenerator random = new Random(seed);
        random.nextInt();
        return random;
    }

    public static Character[] makeUnicodeCharacterArray() {
        Character[] characters = new Character[MAX_UNICODE_CHARACTER - SPACE_ASCII_CODE];
        for (int i = SPACE_ASCII_CODE; i < MAX_UNICODE_CHARACTER; ++i) {
            characters[i - SPACE_ASCII_CODE] = (char) i;
        }
        return characters;
    }
}
