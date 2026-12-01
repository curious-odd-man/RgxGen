package com.github.curiousoddman.rgxgen.visitors;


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
import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.model.SymbolRange;
import com.github.curiousoddman.rgxgen.nodes.*;
import com.github.curiousoddman.rgxgen.visitors.helpers.SymbolSetIndexer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;

import static com.github.curiousoddman.rgxgen.parsing.dflt.ConstantsProvider.ASCII_SYMBOL_RANGE;

/**
 * Near miss not matching values ({@link com.github.curiousoddman.rgxgen.config.NotMatchingStrategy#NEAR_MISS}).
 * <p>
 * Generates a matching value, recording which part of the pattern produced which part of the value, then breaks exactly
 * one of those parts:
 * <ul>
 *     <li>character class - one character outside of the class, or the character removed;</li>
 *     <li>literal or back reference - one character replaced, removed or inserted;</li>
 *     <li>repetition - one repetition too few (when it repeated the minimum) or too many (when it repeated the maximum);</li>
 *     <li>{@code ^} / {@code $} - a character inserted before / after it;</li>
 *     <li>negative lookaround - text that the lookaround forbids inserted at its position.</li>
 * </ul>
 * The result is a candidate only: the caller verifies that it does not match the whole pattern.
 */
public final class NearMissGenerator implements GenerationRecorder {
    /**
     * Repetitions with a larger maximum are not broken by repeating one more time: the value would become huge.
     */
    private static final int MAX_REPETITIONS_TO_EXCEED = 1000;
    private static final SymbolRange PRINTABLE = ASCII_SYMBOL_RANGE;

    private record BreakPoint(Node node, int start, int end, int[] bounds) {
    }

    private final List<BreakPoint> aBreakPoints = new ArrayList<>();
    private final RandomGenerator aRandom;
    private final RgxGenProperties aProperties;
    private final boolean aCaseInsensitive;

    private NearMissGenerator(RandomGenerator random, RgxGenProperties properties) {
        aRandom = random;
        aProperties = properties;
        aCaseInsensitive = RgxGenOption.CASE_INSENSITIVE.getFromPropertiesOrDefault(properties);
    }

    /**
     * @param anchors analysis in {@link AnchorAnalysis.Mode#GENERATION} mode, or {@code null} when the pattern needs none
     * @return a candidate not matching value, or empty if the generated value has no part that can be broken
     * @throws GenerationVisitor.DeadEndException when anchors cannot be satisfied on the chosen path; the caller retries
     */
    public static Optional<String> generate(Node root, RandomGenerator random, RgxGenProperties properties, AnchorAnalysis anchors) {
        NearMissGenerator generator = new NearMissGenerator(random, properties);
        GenerationVisitor visitor = GenerationVisitor.builder()
                .withRandom(random)
                .withProperties(properties)
                .withAnchorAnalysis(anchors)
                .withRecorder(generator)
                .get();
        root.visit(visitor);
        return generator.breakOnePart(visitor.getString());
    }

    @Override
    public void leaf(Node node, int start, int end) {
        aBreakPoints.add(new BreakPoint(node, start, end, null));
    }

    @Override
    public void repeat(Repeat node, int[] bounds) {
        int count = bounds.length - 1;
        boolean canRemove = count == node.getMin() && count > 0;
        boolean canAdd = count == node.getMax() && count > 0 && node.getMax() <= MAX_REPETITIONS_TO_EXCEED;
        if (canRemove || canAdd) {
            aBreakPoints.add(new BreakPoint(node, bounds[0], bounds[count], bounds));
        }
    }

    @Override
    public void position(Node node, int at) {
        if (node instanceof AnchorNode || node instanceof Lookaround lookaround && lookaround.isNegative()) {
            aBreakPoints.add(new BreakPoint(node, at, at, null));
        }
    }

    private Optional<String> breakOnePart(String value) {
        if (aBreakPoints.isEmpty()) {
            return Optional.empty();
        }
        BreakPoint point = aBreakPoints.get(aRandom.nextInt(aBreakPoints.size()));
        StringBuilder sb = new StringBuilder(value);
        Node node = point.node();
        if (node instanceof SymbolSet symbolSet) {
            breakSymbolSet(sb, point, symbolSet);
        } else if (node instanceof Repeat repeat) {
            breakRepeat(sb, point, repeat);
        } else if (node instanceof Lookaround lookaround) {
            sb.insert(point.start(), generateMatching(lookaround.getNode()));
        } else if (node instanceof AnchorNode) {
            sb.insert(point.start(), randomPrintable());
        } else {
            // Literal or back reference
            breakText(sb, point.start(), point.end());
        }
        return Optional.of(sb.toString());
    }

    private void breakSymbolSet(StringBuilder sb, BreakPoint point, SymbolSet symbolSet) {
        SymbolSet inverted = symbolSet.getInvertedNode();
        SymbolSetIndexer outside = aCaseInsensitive ? inverted.getCaseInsensitiveSymbolSetIndexer() : inverted.getSymbolSetIndexer();
        if (outside.size() > 0 && aRandom.nextBoolean()) {
            sb.replace(point.start(), point.end(), String.valueOf(outside.get(aRandom.nextInt(outside.size()))));
        } else {
            sb.delete(point.start(), point.end());
        }
    }

    private void breakRepeat(StringBuilder sb, BreakPoint point, Repeat repeat) {
        int[] bounds = point.bounds();
        int count = bounds.length - 1;
        boolean canRemove = count == repeat.getMin();
        boolean canAdd = count == repeat.getMax() && repeat.getMax() <= MAX_REPETITIONS_TO_EXCEED;
        int iteration = aRandom.nextInt(count);
        int from = bounds[iteration];
        int to = bounds[iteration + 1];
        if (canRemove && (!canAdd || aRandom.nextBoolean())) {
            sb.delete(from, to);
        } else {
            sb.insert(to, sb.substring(from, to));
        }
    }

    /**
     * Replaces, removes or inserts one character in {@code [start, end)}.
     */
    private void breakText(StringBuilder sb, int start, int end) {
        if (start == end) {
            sb.insert(start, randomPrintable());
            return;
        }
        int pos = start + aRandom.nextInt(end - start);
        switch (aRandom.nextInt(3)) {
            case 0 -> {
                char original = sb.charAt(pos);
                char replacement;
                do {
                    replacement = randomPrintable();
                } while (aCaseInsensitive ? Character.toLowerCase(replacement) == Character.toLowerCase(original) : replacement == original);
                sb.setCharAt(pos, replacement);
            }
            case 1 -> sb.deleteCharAt(pos);
            default -> sb.insert(pos, randomPrintable());
        }
    }

    private char randomPrintable() {
        return (char) (PRINTABLE.from() + aRandom.nextInt(PRINTABLE.size()));
    }

    private String generateMatching(Node node) {
        GenerationVisitor visitor = GenerationVisitor.builder()
                .withRandom(aRandom)
                .withProperties(aProperties)
                .get();
        node.visit(visitor);
        return visitor.getString();
    }
}
