package com.github.curiousoddman.rgxgen;

import com.github.curiousoddman.rgxgen.config.NotMatchingStrategy;
import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.data.TestPattern;
import com.github.curiousoddman.rgxgen.data.TestPatternCaseInsensitive;
import com.github.curiousoddman.rgxgen.testutil.TestingUtilities;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.github.curiousoddman.rgxgen.testutil.TestingUtilities.newRandom;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The aim of these test is to show that the result of generation was changed by writing values generated with same seed into a text file.
 * When a developer makes a change to a generation algorithm - the generated values will change and will pop up during commit.
 * This is an indication that the generated values changed - there are 2 possible ways to act:
 * 1. Change generation algorithm so that the values stay the same
 * 2. When the change goes to release - make a note, that the generation algorithm changed and the expected values may change as well.
 */
@SuppressWarnings("TestMethodWithoutAssertion")

public class GenerationConsistencyTests {
    private static final int NUM_ITERATIONS = 100;
    private static final Path caseInsensitivePath = Paths.get("testdata/caseinsensitive/");
    private static final Path caseSensitivePath = Paths.get("testdata/casesensitive/");

    public static Stream<Arguments> getCompleteTestsPatterns() {
        return CompleteTests.getData();
    }

    public static Stream<Arguments> getCompleteTestsPatternsWithStrategies() {
        return TestingUtilities.withNotMatchingStrategies(CompleteTests.getData());
    }

    public static Stream<Arguments> getCaseInsensitivePatternsWithStrategies() {
        return TestingUtilities.withNotMatchingStrategies(Arrays.stream(TestPatternCaseInsensitive.values()).map(Arguments::of));
    }

    public static Stream<Arguments> getCaseSensitivePatternsWithStrategies() {
        return TestingUtilities.withNotMatchingStrategies(Arrays.stream(TestPattern.values()).map(Arguments::of));
    }

    /**
     * Golden file for not matching values; each not matching strategy has its own folder.
     */
    private static Path notMatchingFile(Path root, NotMatchingStrategy strategy, String name) throws IOException {
        Path folder = root.resolve(TestingUtilities.notMatchingFolder(strategy));
        Files.createDirectories(folder);
        return folder.resolve(createFileName(name)).toAbsolutePath();
    }

    @BeforeAll
    static void cleanupFiles() throws IOException {
        try (Stream<Path> pathStream = Files.walk(caseInsensitivePath)) {
            pathStream.filter(Files::isRegularFile)
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
        }

        try (Stream<Path> pathStream = Files.walk(caseSensitivePath)) {
            pathStream.filter(Files::isRegularFile)
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
        }
    }

    private static String createFileName(String name) {
        return name.replace('/', '_').replace('\\', '_') + ".txt";
    }

    @ParameterizedTest
    @EnumSource(TestPatternCaseInsensitive.class)
    void verifyThatAllCaseInsensitivePatternsStaysTheSameTest(TestPatternCaseInsensitive data) throws IOException {
        String name = data.name();
        Path fileName = caseInsensitivePath.resolve("matching").resolve(createFileName(name)).toAbsolutePath();
        RgxGenProperties properties = new RgxGenProperties();
        RgxGenOption.CASE_INSENSITIVE.setInProperties(properties, true);
        RgxGen rgxGen = RgxGen.parse(properties, data.getPattern());
        RandomGenerator random = newRandom(17);
        for (int i = 0; i < NUM_ITERATIONS; i++) {
            String generated = rgxGen.generate(random);
            Files.write(fileName, singletonList(generated), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }

    @ParameterizedTest(name = "{1}: {0}")
    @MethodSource("getCaseInsensitivePatternsWithStrategies")
    void verifyThatAllCaseInsensitivePatternsStaysTheSameNotMatchingTest(TestPatternCaseInsensitive data, NotMatchingStrategy strategy) throws IOException {
        String name = data.name();
        Path fileName = notMatchingFile(caseInsensitivePath, strategy, name);
        RgxGenProperties properties = TestingUtilities.withNotMatchingStrategy(new RgxGenProperties(), strategy);
        RgxGenOption.CASE_INSENSITIVE.setInProperties(properties, true);
        RgxGen rgxGen = RgxGen.parse(properties, data.getPattern());
        RandomGenerator random = newRandom(17);
        for (int i = 0; i < NUM_ITERATIONS; i++) {
            String generated = rgxGen.generateNotMatching(random);
            Files.write(fileName, singletonList(generated), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }

    @ParameterizedTest
    @EnumSource(TestPattern.class)
    void verifyThatAllCaseSensitivePatternsStaysTheSameTest(TestPattern data) throws IOException {
        String name = data.name();
        Path fileName = caseSensitivePath.resolve("matching").resolve(createFileName(name)).toAbsolutePath();
        RgxGen rgxGen = RgxGen.parse(data.getPattern());
        RandomGenerator random = newRandom(17);
        for (int i = 0; i < NUM_ITERATIONS; i++) {
            String generated = rgxGen.generate(random);
            Files.write(fileName, singletonList(generated), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }

    @ParameterizedTest(name = "{1}: {0}")
    @MethodSource("getCaseSensitivePatternsWithStrategies")
    void verifyThatAllCaseSensitivePatternsStaysTheSameNotMatchingTest(TestPattern data, NotMatchingStrategy strategy) throws IOException {
        String name = data.name();
        Path fileName = notMatchingFile(caseSensitivePath, strategy, name);
        RgxGen rgxGen = TestingUtilities.parse(data.getPattern(), strategy);
        RandomGenerator random = newRandom(17);
        for (int i = 0; i < NUM_ITERATIONS; i++) {
            String generated = rgxGen.generateNotMatching(random);
            try {
                Files.write(fileName, singletonList(generated), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (MalformedInputException e) {
                System.out.println("Failed to write a text " + e.getMessage());
                System.out.println(generated.chars().mapToObj(String::valueOf).collect(Collectors.toList()));
                System.out.println(generated);
                fail(e);
            }
        }
    }

    @Test
    void verifyCompletePatternsHaveDifferentNames() {
        assertDoesNotThrow(() -> {
            getCompleteTestsPatterns()
                    .filter(arguments -> (int) arguments.get()[3] == 0)   // Seed is 0
                    .map(arguments -> arguments.get()[0])
                    .map(Object::toString)
                    .collect(Collectors.toMap(Function.identity(), Function.identity()));
        });
    }

    @ParameterizedTest(name = "{index}: {0}")
    @MethodSource("getCompleteTestsPatterns")
    public void generateTest(String name, boolean aUseFind, String aRegex, int aSeed) throws IOException {
        Path fileName = caseSensitivePath.resolve("matching").resolve(createFileName(name)).toAbsolutePath();
        RgxGen rgxGen = RgxGen.parse(aRegex);
        String generated = rgxGen.generate(newRandom(aSeed));
        try {
            Files.write(fileName, singletonList(generated), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (MalformedInputException e) {
            System.out.println("Failed to write a text " + e.getMessage());
            System.out.println(generated.chars().mapToObj(String::valueOf).collect(Collectors.toList()));
            System.out.println(generated);
            fail(e);
        }
    }

    @ParameterizedTest(name = "{index}: {0} {4}")
    @MethodSource("getCompleteTestsPatternsWithStrategies")
    public void generateNotMatchingTest(String name, boolean aUseFind, String aRegex, int aSeed, NotMatchingStrategy strategy) throws IOException {
        Path fileName = notMatchingFile(caseSensitivePath, strategy, name);
        RgxGen rgxGen = TestingUtilities.parse(aRegex, strategy);
        String generated = rgxGen.generateNotMatching(newRandom(aSeed));
        try {
            Files.write(fileName, singletonList(generated), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (MalformedInputException e) {
            System.out.println("Failed to write a text " + e.getMessage());
            System.out.println(generated.chars().mapToObj(String::valueOf).collect(Collectors.toList()));
            System.out.println(generated);
            fail(e);
        }
    }
}
