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

import com.github.curiousoddman.rgxgen.analysis.AnchorAnalysis;
import com.github.curiousoddman.rgxgen.analysis.AnchorContexts;
import com.github.curiousoddman.rgxgen.analysis.AnchorCounting;
import com.github.curiousoddman.rgxgen.config.NotMatchingStrategy;
import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.iterators.FilteringStringIterator;
import com.github.curiousoddman.rgxgen.iterators.StringIterator;
import com.github.curiousoddman.rgxgen.lineages.PathGraph;
import com.github.curiousoddman.rgxgen.lineages.PathGraphBuilder;
import com.github.curiousoddman.rgxgen.nodes.Node;
import com.github.curiousoddman.rgxgen.parsing.NodeCreator;
import com.github.curiousoddman.rgxgen.parsing.dflt.DefaultNodeCreator;
import com.github.curiousoddman.rgxgen.parsing.dflt.DefaultTreeBuilder;
import com.github.curiousoddman.rgxgen.parsing.dflt.PatternDoesNotMatchAnythingException;
import com.github.curiousoddman.rgxgen.visitors.*;

import java.math.BigInteger;
import java.util.Optional;
import java.util.Random;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Stream;

/**
 * String values generator based on regular expression pattern
 */
public class RgxGen {
    private final String pattern;
    private final Node node;
    private final RgxGenProperties properties;
    private PathGraph pathGraph;
    /**
     * Patterns with lookarounds are generated ignoring them, then verified with {@link #verifier}.
     */
    private final boolean hasLookarounds;
    private Pattern verifier;
    /**
     * Analysis of {@code ^} and {@code $} with the repetition ranges of the pattern; {@code null} if there are no anchors.
     */
    private final AnchorAnalysis patternAnchorAnalysis;
    /**
     * Analysis of {@code ^} and {@code $} with the repetition ranges used for random generation. Created on first use.
     */
    private AnchorAnalysis generationAnchorAnalysis;
    private AnchorContexts anchorContexts;

    /**
     * Restarts of a single generation when anchors cannot be satisfied on the chosen path (rare: back references,
     * configured minimum repetitions).
     */
    private static final int ANCHOR_MAX_RESTARTS = 100;

    /**
     * For patterns with lookarounds, how many matching candidates (ignoring the lookarounds) are tried first as not
     * matching values. Often the lookarounds rarely fail, so only a few attempts.
     */
    private static final int LOOKAROUND_VIOLATION_ATTEMPTS = 10;

    /**
     * {@link NotMatchingStrategy#NEAR_MISS}: how many near miss candidates are tried before falling back to
     * {@link NotMatchingStrategy#INVERT} for the remaining attempts.
     */
    private static final int NEAR_MISS_ATTEMPTS = 100;

    RgxGen(RgxGenProperties properties, NodeCreator nodeCreator, String pattern) {
        this.properties = properties;
        if (nodeCreator == null) {
            nodeCreator = new DefaultNodeCreator();
        }
        this.pattern = pattern;
        DefaultTreeBuilder defaultTreeBuilder = new DefaultTreeBuilder(pattern, nodeCreator, this.properties);
        node = defaultTreeBuilder.get();
        hasLookarounds = defaultTreeBuilder.containsLookarounds();
        if (defaultTreeBuilder.containsAnchors() && !AnchorAnalysis.hasOnlyEdgeAnchors(node)) {
            patternAnchorAnalysis = AnchorAnalysis.analyze(node, AnchorAnalysis.Mode.PATTERN, this.properties);
            if (patternAnchorAnalysis.matchesNothing(node)) {
                throw new PatternDoesNotMatchAnythingException("No value can satisfy the positions of ^ and $ in the pattern '" + pattern + "'");
            }
        } else {
            // No anchors, or only `^` at the start and `$` at the end: they never restrict generation
            patternAnchorAnalysis = null;
        }
    }

    public static RgxGenBuilder forPattern(String pattern) {
        return new RgxGenBuilder(pattern);
    }

    /**
     * Parse pattern using DefaultTreeBuilder.
     *
     * @param pattern regex pattern for values generation
     */
    public static RgxGen parse(String pattern) {
        return parse(null, pattern);
    }

    /**
     * Set properties to be used in parsing and generation.
     *
     * @param rgxGenProperties configuration properties.
     * @param pattern          regex pattern for values generation
     * @see com.github.curiousoddman.rgxgen.config.RgxGenOption
     */
    public static RgxGen parse(RgxGenProperties rgxGenProperties, String pattern) {
        return new RgxGen(rgxGenProperties, null, pattern);
    }

    /**
     * Returns estimation of unique values that can be generated with the pattern.
     *
     * @return number of unique values or null, if infinite
     * @apiNote This might not be accurate! For example the pattern "(a{0,2}|b{0,2})" will estimate to 6,
     * though actual count is only 5, because right and left part of group can yield same value
     */
    public Optional<BigInteger> getUniqueEstimation() {
        if (patternAnchorAnalysis != null) {
            return AnchorCounting.estimate(node, patternAnchorAnalysis, properties);
        }
        UniqueValuesCountingVisitor v = new UniqueValuesCountingVisitor(properties);
        node.visit(v);
        return v.getEstimation();
    }

    /**
     * Creates infinite stream of randomly generated values.
     *
     * @return stream of randomly generated strings
     * @see RgxGen#generate()
     */
    public Stream<String> stream() {
        return Stream.generate(this::generate);
    }

    /**
     * Creates iterator over unique values.
     *
     * @return Iterator over unique values
     */
    public StringIterator iterateUnique() {
        UniqueGenerationVisitor ugv = patternAnchorAnalysis == null
                ? new UniqueGenerationVisitor(properties)
                : new UniqueGenerationVisitor(properties, anchorContexts());
        node.visit(ugv);
        StringIterator uniqueStrings = ugv.getUniqueStrings();
        // Lookarounds, and anchors whose validity depends on the context (e.g. `(a$|x){1,2}`), are verified
        if (hasLookarounds || patternAnchorAnalysis != null) {
            Pattern p = verifier();
            return new FilteringStringIterator(uniqueStrings, s -> p.matcher(s).matches(),
                    RgxGenOption.UNIQUE_MAX_CONSECUTIVE_REJECTIONS.getFromPropertiesOrDefault(properties));
        }
        return uniqueStrings;
    }

    /**
     * Generate random string from the pattern.
     *
     * @return matching random string
     */
    public String generate() {
        return generate(new Random());
    }

    /**
     * Generate random string from the pattern.
     * Random initialized with same seed will produce same results.
     *
     * @param random random to use for the generation.
     * @return generated string.
     */
    public String generate(RandomGenerator random) {
        if (!hasLookarounds) {
            return generateOnce(random);
        }
        Pattern p = verifier();
        int maxAttempts = lookaroundMaxAttempts();
        for (int i = 0; i < maxAttempts; i++) {
            String candidate = generateOnce(random);
            if (p.matcher(candidate).matches()) {
                return candidate;
            }
        }
        throw new RgxGenGenerationException("Could not generate a value satisfying the lookarounds of '" + pattern + "' in " + maxAttempts
                + " attempts. The lookarounds might be contradictory, or too restrictive - consider increasing "
                + "RgxGenOption.LOOKAROUND_MAX_ATTEMPTS.");
    }

    private String generateOnce(RandomGenerator random) {
        if (patternAnchorAnalysis == null) {
            GenerationVisitor gv = GenerationVisitor.builder()
                    .withRandom(random)
                    .withProperties(properties)
                    .get();
            node.visit(gv);
            return gv.getString();
        }
        AnchorAnalysis anchors = generationAnchorAnalysis();
        for (int i = 0; i < ANCHOR_MAX_RESTARTS; i++) {
            GenerationVisitor gv = GenerationVisitor.builder()
                    .withRandom(random)
                    .withProperties(properties)
                    .withAnchorAnalysis(anchors)
                    .get();
            try {
                node.visit(gv);
            } catch (GenerationVisitor.DeadEndException e) {
                continue;
            }
            assert gv.isAnchorStateConsistent() : "Anchor state is inconsistent with generated value '" + gv.getString() + '\'';
            return gv.getString();
        }
        throw new RgxGenGenerationException("Could not generate a value satisfying ^ and $ in '" + pattern + "'. "
                + "Check the repetition configuration (GENERATION_MINIMUM_REPETITION, INFINITE_PATTERN_REPETITION).");
    }

    private AnchorContexts anchorContexts() {
        if (anchorContexts == null) {
            anchorContexts = AnchorContexts.compute(node, patternAnchorAnalysis);
        }
        return anchorContexts;
    }

    private AnchorAnalysis generationAnchorAnalysis() {
        if (generationAnchorAnalysis == null) {
            generationAnchorAnalysis = AnchorAnalysis.analyze(node, AnchorAnalysis.Mode.GENERATION, properties);
        }
        return generationAnchorAnalysis;
    }

    /**
     * Generate random string that does not match a pattern.
     *
     * @return not matching random string.
     */
    public String generateNotMatching() {
        return generateNotMatching(new Random());
    }

    /**
     * Generate random string that does not match a pattern.
     * Random initialized with same seed will produce same results.
     *
     * @param random random to use for the generation.
     * @return generated string.
     */
    public String generateNotMatching(RandomGenerator random) {
        if (!hasLookarounds && !isJavaVerificationReliable()) {
            return generateNotMatchingOnce(random);
        }
        Pattern p = verifier();
        if (hasLookarounds) {
            // A value generated ignoring the lookarounds that fails verification is a plausible not matching value:
            // it satisfies everything but the lookarounds.
            for (int i = 0; i < LOOKAROUND_VIOLATION_ATTEMPTS; i++) {
                String candidate = generateOnce(random);
                if (!p.matcher(candidate).matches()) {
                    return candidate;
                }
            }
        }
        int maxAttempts = RgxGenOption.NOT_MATCHING_MAX_ATTEMPTS.getFromPropertiesOrDefault(properties);
        boolean nearMiss = RgxGenOption.NOT_MATCHING_STRATEGY.getFromPropertiesOrDefault(properties) == NotMatchingStrategy.NEAR_MISS;
        for (int i = 0; i < maxAttempts; i++) {
            // NEAR_MISS: the first attempts break one part of a matching value; then (or if there is nothing to break) INVERT
            String candidate = nearMiss && i < NEAR_MISS_ATTEMPTS
                    ? generateNearMissOnce(random).orElseGet(() -> generateNotMatchingOnce(random))
                    : generateNotMatchingOnce(random);
            if (!p.matcher(candidate).matches()) {
                return candidate;
            }
        }
        throw new RgxGenGenerationException("Could not generate a value not matching '" + pattern + "' in " + maxAttempts
                + " attempts - consider increasing RgxGenOption.NOT_MATCHING_MAX_ATTEMPTS.");
    }

    /**
     * Java's verdict equals RgxGen's only if Java can compile the pattern and no option changes what character classes mean.
     */
    private boolean isJavaVerificationReliable() {
        if (RgxGenOption.DOT_MATCHES_ONLY.getFromProperties(properties).isPresent()
                || RgxGenOption.WHITESPACE_DEFINITION.getFromProperties(properties).isPresent()) {
            return false;
        }
        try {
            verifier();
            return true;
        } catch (RgxGenGenerationException e) {
            return false;
        }
    }

    private Optional<String> generateNearMissOnce(RandomGenerator random) {
        try {
            return NearMissGenerator.generate(node, random, properties, patternAnchorAnalysis == null ? null : generationAnchorAnalysis());
        } catch (GenerationVisitor.DeadEndException e) {
            return Optional.empty();
        }
    }

    private String generateNotMatchingOnce(RandomGenerator random) {
        GenerationVisitor nmgv = NotMatchingGenerationVisitor.builder()
                .withRandom(random)
                .get();
        node.visit(nmgv);
        return nmgv.getString();
    }

    private int lookaroundMaxAttempts() {
        return RgxGenOption.LOOKAROUND_MAX_ATTEMPTS.getFromPropertiesOrDefault(properties);
    }

    /**
     * @return java.util.regex pattern used to verify generated values of patterns with lookarounds
     */
    private Pattern verifier() {
        if (verifier == null) {
            int flags = 0;
            if (RgxGenOption.CASE_INSENSITIVE.getFromPropertiesOrDefault(properties)) {
                flags |= Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
            }
            if (RgxGenOption.DOT_MATCHES_ONLY.getFromProperties(properties).isPresent()) {
                // User explicitly defined what '.' generates - do not reject line terminators chosen by the user
                flags |= Pattern.DOTALL;
            }
            try {
                verifier = Pattern.compile(pattern, flags);
            } catch (PatternSyntaxException e) {
                throw new RgxGenGenerationException("Pattern with lookarounds or anchors must be a valid java.util.regex pattern to verify generated values: "
                        + e.getMessage());
            }
        }
        return verifier;
    }

    public void visit(NodeVisitor customVisitor) {
        node.visit(customVisitor);
    }

    /**
     * Graph of all paths through the pattern, for debugging and visualisation ({@link PathGraph#toPlantUml()}).
     * Built on first use.
     */
    public PathGraph getPathGraph() {
        if (pathGraph == null) {
            pathGraph = PathGraphBuilder.build(node);
        }
        return pathGraph;
    }
}
