package com.github.curiousoddman.rgxgen.analysis;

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

import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.nodes.*;
import com.github.curiousoddman.rgxgen.nodes.type.ArrayChildNode;
import com.github.curiousoddman.rgxgen.nodes.type.SingleChildNode;
import com.github.curiousoddman.rgxgen.util.MinMax;
import com.github.curiousoddman.rgxgen.util.Util;
import com.github.curiousoddman.rgxgen.visitors.NodeVisitor;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import static com.github.curiousoddman.rgxgen.analysis.AnchorState.S0;

/**
 * Static analysis of {@code ^} and {@code $} anchors.
 * <p>
 * Computes for every node its {@link Transfer}: in which {@link AnchorState} the node can be left, given the state it
 * was entered in. Generators use it to choose only alternatives and repetition counts from which the rest of the
 * pattern can still be completed, so anchors are honoured anywhere in a pattern without retries.
 */
public final class AnchorAnalysis {
    /**
     * Which repetition ranges to analyse.
     */
    public enum Mode {
        /**
         * Ranges exactly as written in the pattern ({@code a*} is unbounded). Used to decide whether a pattern can match anything.
         */
        PATTERN,
        /**
         * Ranges as used by random generation, see {@link Util#getMinMax(Repeat, RgxGenProperties)}.
         */
        GENERATION
    }

    /**
     * Repetition range used for a {@link Repeat} node in the analysis.
     *
     * @param max {@code -1} means unbounded
     */
    public record RepeatRange(TransferPowers powers, int min, int max) {
    }

    private static final Set<String> LINE_TERMINATORS = Set.of("\n", "\r", "\r\n", "\u0085", " ", " ");

    private final Map<Node, Transfer> aTransfers = new IdentityHashMap<>();
    private final Map<Repeat, RepeatRange> aRepeats = new IdentityHashMap<>();
    private final Map<Integer, Transfer> aGroupTransfers = new HashMap<>();
    private final Mode aMode;
    private final RgxGenProperties aProperties;

    private AnchorAnalysis(Mode mode, RgxGenProperties properties) {
        aMode = mode;
        aProperties = properties;
    }

    /**
     * Analyses the tree under {@code root}.
     *
     * @param properties used for repetition ranges in {@link Mode#GENERATION} mode
     */
    public static AnchorAnalysis analyze(Node root, Mode mode, RgxGenProperties properties) {
        AnchorAnalysis analysis = new AnchorAnalysis(mode, properties);
        analysis.compute(root);
        return analysis;
    }

    /**
     * Transfer of a leaf that emits exactly {@code value}.
     */
    public static Transfer valueTransfer(String value) {
        if (value.isEmpty()) {
            return Transfer.IDENTITY;
        }
        if (LINE_TERMINATORS.contains(value)) {
            return Transfer.LINE_TERMINATOR;
        }
        return Transfer.CHAR;
    }

    /**
     * @return transfer of a node of the analysed tree
     */
    public Transfer transferOf(Node node) {
        Transfer transfer = aTransfers.get(node);
        if (transfer == null) {
            throw new IllegalArgumentException("Node is not part of the analysed tree: " + node);
        }
        return transfer;
    }

    public RepeatRange repeatRange(Repeat node) {
        return aRepeats.get(node);
    }

    /**
     * Whether all anchors are trivially satisfied: {@code ^} only at the very beginning and {@code $} only at the very end
     * of the pattern, as in {@code ^[a-z]+$}. Such patterns need no anchor analysis at all.
     */
    public static boolean hasOnlyEdgeAnchors(Node root) {
        Node[] nodes = root instanceof Sequence sequence ? sequence.getNodes() : new Node[]{root};
        int start = 0;
        while (start < nodes.length && nodes[start] instanceof AnchorNode anchor && anchor.isCaret()) {
            start++;
        }
        int end = nodes.length;
        while (end > start && nodes[end - 1] instanceof AnchorNode anchor && anchor.isDollar()) {
            end--;
        }
        for (int i = start; i < end; i++) {
            if (containsAnchor(nodes[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsAnchor(Node node) {
        if (node instanceof AnchorNode) {
            return true;
        }
        if (node instanceof Lookaround) {
            // Anchors inside lookarounds are verified with the lookaround, they do not affect generation
            return false;
        }
        if (node instanceof ArrayChildNode arrayChildNode) {
            for (Node child : arrayChildNode.getNodes()) {
                if (containsAnchor(child)) {
                    return true;
                }
            }
            return false;
        }
        if (node instanceof SingleChildNode singleChildNode) {
            return singleChildNode.getNode() != null && containsAnchor(singleChildNode.getNode());
        }
        return false;
    }

    /**
     * @return true, if no value can satisfy the anchors of the tree under {@code root}
     */
    public boolean matchesNothing(Node root) {
        return transferOf(root).image(S0) == 0;
    }

    private Transfer compute(Node node) {
        Calculator calculator = new Calculator();
        node.visit(calculator);
        aTransfers.put(node, calculator.aResult);
        return calculator.aResult;
    }

    private final class Calculator implements NodeVisitor {
        private Transfer aResult;

        @Override
        public void visit(SymbolSet node) {
            aResult = Transfer.CHAR;
        }

        @Override
        public void visit(FinalSymbol node) {
            aResult = valueTransfer(node.getValue());
        }

        @Override
        public void visit(AnchorNode anchorNode) {
            aResult = anchorNode.isCaret() ? Transfer.CARET : Transfer.DOLLAR;
        }

        @Override
        public void visit(Choice node) {
            Transfer result = Transfer.EMPTY;
            for (Node alternative : node.getNodes()) {
                result = result.or(compute(alternative));
            }
            aResult = result;
        }

        @Override
        public void visit(Sequence node) {
            Transfer result = Transfer.IDENTITY;
            for (Node child : node.getNodes()) {
                result = result.then(compute(child));
            }
            aResult = result;
        }

        @Override
        public void visit(Repeat node) {
            TransferPowers powers = new TransferPowers(compute(node.getNode()));
            int min;
            int max;
            if (aMode == Mode.GENERATION) {
                MinMax minMax = Util.getMinMax(node, aProperties);
                min = minMax.min();
                max = minMax.max();
            } else {
                min = node.getMin();
                max = node.getMax();
            }
            aRepeats.put(node, new RepeatRange(powers, min, max));
            aResult = powers.unionRange(min, max);
        }

        @Override
        public void visit(Group node) {
            aResult = compute(node.getNode());
            aGroupTransfers.put(node.getIndex(), aResult);
        }

        /**
         * A reference repeats the captured value, which contains no anchors: it is either empty or not.
         * This over-approximates when the group can be both; generators check the actual captured value at runtime.
         */
        @Override
        public void visit(GroupRef node) {
            Transfer group = aGroupTransfers.get(node.getIndex());
            if (group == null) {
                aResult = Transfer.IDENTITY.or(Transfer.CHAR);
                return;
            }
            Transfer result = Transfer.EMPTY;
            if (group.canBeEmpty()) {
                result = result.or(Transfer.IDENTITY);
            }
            if (group.canBeNonEmpty()) {
                result = result.or(Transfer.CHAR);
            }
            aResult = result;
        }

        @Override
        public void visit(Lookaround node) {
            // Zero-width; its body is verified separately and never generated
            compute(node.getNode());
            aResult = Transfer.IDENTITY;
        }

        @SuppressWarnings("removal")
        @Override
        public void visit(NotSymbol node) {
            compute(node.getNode());
            aResult = Transfer.IDENTITY.or(Transfer.CHAR);
        }
    }
}
