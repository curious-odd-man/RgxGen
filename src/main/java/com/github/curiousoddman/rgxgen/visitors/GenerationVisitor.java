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
import com.github.curiousoddman.rgxgen.analysis.AnchorState;
import com.github.curiousoddman.rgxgen.analysis.Transfer;
import com.github.curiousoddman.rgxgen.analysis.TransferPowers;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.nodes.*;
import com.github.curiousoddman.rgxgen.util.MinMax;
import com.github.curiousoddman.rgxgen.util.Util;
import com.github.curiousoddman.rgxgen.visitors.helpers.SymbolSetIndexer;

import java.util.Map;
import java.util.random.RandomGenerator;

public class GenerationVisitor implements NodeVisitor {

    protected final StringBuilder aStringBuilder = new StringBuilder();
    protected final Map<Integer, String> aGroupValues;
    protected final RandomGenerator aRandom;
    protected final RgxGenProperties properties;

    /**
     * Thrown when the anchors ({@code ^}, {@code $}) cannot be satisfied anymore on the path taken.
     * Only possible in rare cases (back references, configured minimum repetitions); generation is restarted.
     */
    public static final class DeadEndException extends RuntimeException {
        public DeadEndException(String message) {
            super(message, null, false, false);
        }
    }

    /**
     * Analysis of {@code ^} and {@code $}; {@code null} when the pattern has no anchors - then generation is unguided.
     */
    private AnchorAnalysis aAnchors;
    /**
     * Anchor state of the value generated so far.
     */
    private AnchorState aState = AnchorState.AT_START;
    /**
     * States the node being visited is allowed to finish in, so that the rest of the pattern can still be generated.
     */
    private int aNeed = AnchorState.ALL_MASK;
    /**
     * Receives where each node's output is; {@code null} when not needed.
     */
    private GenerationRecorder aRecorder;

    protected GenerationVisitor(RandomGenerator random, Map<Integer, String> groupValues, RgxGenProperties properties) {
        aRandom = random;
        aGroupValues = groupValues;
        this.properties = properties;
    }

    public static GenerationVisitorBuilder builder() {
        return new GenerationVisitorBuilder(true);
    }

    /**
     * Enables honouring {@code ^} and {@code $}: choices and repetition counts are restricted to those from which the
     * rest of the pattern can still be generated. Set before visiting; {@code null} disables it.
     *
     * @param anchorAnalysis analysis of the visited tree in {@link AnchorAnalysis.Mode#GENERATION} mode
     */
    void setAnchorAnalysis(AnchorAnalysis anchorAnalysis) {
        aAnchors = anchorAnalysis;
    }

    void setRecorder(GenerationRecorder recorder) {
        aRecorder = recorder;
    }

    /**
     * Reports the output of a leaf, {@code [start, current length)}. Every {@code visit} method that emits characters,
     * including overriding methods in subclasses, should call it after emitting them.
     *
     * @param leaf  a leaf node of the pattern
     * @param start length of the generated value before the leaf was generated
     */
    protected final void recordLeaf(Node leaf, int start) {
        if (aRecorder != null) {
            aRecorder.leaf(leaf, start, aStringBuilder.length());
        }
    }

    /**
     * Moves the anchor state over a leaf node. Must be called by every {@code visit} method that emits characters,
     * including overriding methods in subclasses, before emitting them.
     * Otherwise {@code ^} and {@code $} are not honoured.
     *
     * @param leaf a leaf node of the pattern
     */
    protected final void advanceState(Node leaf) {
        if (aAnchors != null) {
            advanceState(aAnchors.transferOf(leaf), leaf);
        }
    }

    /**
     * Moves the anchor state over a value known only at generation time (group references).
     */
    protected final void advanceStateForValue(String value, Node node) {
        if (aAnchors != null) {
            advanceState(AnchorAnalysis.valueTransfer(value), node);
        }
    }

    private void advanceState(Transfer transfer, Node node) {
        int out = transfer.image(aState) & aNeed;
        if (out == 0) {
            throw new DeadEndException("Anchors cannot be satisfied at " + node);
        }
        // The anchor automaton is deterministic: a leaf leads to a single state
        aState = AnchorState.fromSingleStateMask(out);
    }

    private boolean isFeasible(Node node) {
        return (aAnchors.transferOf(node).image(aState) & aNeed) != 0;
    }

    /**
     * @return true, if the anchor state is consistent with the generated text. Used to detect missing {@link #advanceState(Node)} calls.
     */
    public boolean isAnchorStateConsistent() {
        return aAnchors == null || aState.isEmpty() == aStringBuilder.isEmpty();
    }

    @Override
    public void visit(SymbolSet node) {
        advanceState(node);
        int start = aStringBuilder.length();
        SymbolSetIndexer indexer = node.getSymbolSetIndexer();
        int idx = aRandom.nextInt(indexer.size());
        aStringBuilder.append(indexer.get(idx));
        recordLeaf(node, start);
    }

    @Override
    public void visit(Choice node) {
        Node[] nodes = node.getNodes();
        int idx = aRandom.nextInt(nodes.length);
        if (aAnchors != null && !isFeasible(nodes[idx])) {
            // Second draw only when the first one cannot lead to a valid value: uniform over the feasible alternatives
            int[] feasible = new int[nodes.length];
            int count = 0;
            for (int i = 0; i < nodes.length; i++) {
                if (isFeasible(nodes[i])) {
                    feasible[count++] = i;
                }
            }
            if (count == 0) {
                throw new DeadEndException("No alternative can satisfy anchors in " + node);
            }
            idx = feasible[aRandom.nextInt(count)];
        }
        nodes[idx].visit(this);
    }

    @Override
    public void visit(FinalSymbol node) {
        advanceState(node);
        int start = aStringBuilder.length();
        aStringBuilder.append(node.getValue());
        recordLeaf(node, start);
    }

    @Override
    public void visit(Repeat node) {
        MinMax minMax = Util.getMinMax(node, properties);
        int repeat = node.getMin() == minMax.max() ?
                minMax.min() :
                minMax.min() + aRandom.nextInt(minMax.max() + 1 - minMax.min());

        if (aAnchors == null) {
            int[] bounds = aRecorder == null ? null : new int[repeat + 1];
            for (int i = 0; i < repeat; ++i) {
                if (bounds != null) {
                    bounds[i] = aStringBuilder.length();
                }
                node.getNode().visit(this);
            }
            recordRepeat(node, bounds, repeat);
            return;
        }
        TransferPowers powers = aAnchors.repeatRange(node).powers();
        int need = aNeed;
        if (!powers.feasible(repeat, aState, need)) {
            repeat = powers.pickFeasible(aRandom, minMax.min(), minMax.max(), aState, need);
            if (repeat < 0) {
                throw new DeadEndException("No repetition count can satisfy anchors in " + node);
            }
        }
        int[] bounds = aRecorder == null ? null : new int[repeat + 1];
        for (int i = 0; i < repeat; ++i) {
            if (bounds != null) {
                bounds[i] = aStringBuilder.length();
            }
            // The remaining iterations must still be able to finish in one of the needed states
            aNeed = powers.power(repeat - i - 1L).preImage(need);
            node.getNode().visit(this);
        }
        aNeed = need;
        recordRepeat(node, bounds, repeat);
    }

    private void recordRepeat(Repeat node, int[] bounds, int repeat) {
        if (bounds != null) {
            bounds[repeat] = aStringBuilder.length();
            aRecorder.repeat(node, bounds);
        }
    }

    @Override
    public void visit(Sequence node) {
        Node[] nodes = node.getNodes();
        if (aAnchors == null) {
            for (Node n : nodes) {
                n.visit(this);
            }
            return;
        }
        // Right to left: the states each child may finish in, so that the following children can still be generated
        int[] needs = new int[nodes.length];
        int need = aNeed;
        for (int i = nodes.length - 1; i >= 0; i--) {
            needs[i] = need;
            need = aAnchors.transferOf(nodes[i]).preImage(need);
        }
        int savedNeed = aNeed;
        for (int i = 0; i < nodes.length; i++) {
            aNeed = needs[i];
            nodes[i].visit(this);
        }
        aNeed = savedNeed;
    }

    @Override
    public void visit(GroupRef node) {
        String value = aGroupValues.getOrDefault(node.getIndex(), "");
        advanceStateForValue(value, node);
        int start = aStringBuilder.length();
        aStringBuilder.append(value);
        recordLeaf(node, start);
    }

    @Override
    public void visit(Group node) {
        int start = aStringBuilder.length();
        node.getNode().visit(this);
        aGroupValues.put(node.getIndex(), aStringBuilder.substring(start));
    }

    @Override
    public void visit(AnchorNode anchorNode) {
        advanceState(anchorNode);
        if (aRecorder != null) {
            aRecorder.position(anchorNode, aStringBuilder.length());
        }
    }

    /**
     * Lookarounds are zero-width: nothing is generated. Generated values are verified against the pattern by {@code RgxGen}.
     */
    @Override
    public void visit(Lookaround node) {
        if (aRecorder != null) {
            aRecorder.position(node, aStringBuilder.length());
        }
    }

    public String getString() {
        return aStringBuilder.toString();
    }
}
