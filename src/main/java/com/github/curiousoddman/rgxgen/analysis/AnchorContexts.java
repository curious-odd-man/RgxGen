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

import com.github.curiousoddman.rgxgen.nodes.*;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * For every node: the {@link AnchorState}s it can be entered in (starting from {@code AT_START} at the root) and the states it
 * may finish in so that the rest of the pattern can still be completed - united over all contexts the node appears in.
 * <p>
 * Used to prune alternatives and repetition counts that can never be part of a matching value (for example {@code a$} in
 * {@code (a$|b)c}) before iterating unique values.
 */
public final class AnchorContexts {
    private final AnchorAnalysis aAnalysis;
    private final Map<Node, Integer> aEntries = new IdentityHashMap<>();
    private final Map<Node, Integer> aNeeds = new IdentityHashMap<>();

    private AnchorContexts(AnchorAnalysis analysis) {
        aAnalysis = analysis;
    }

    /**
     * @param analysis analysis of the tree under {@code root}
     */
    public static AnchorContexts compute(Node root, AnchorAnalysis analysis) {
        AnchorContexts contexts = new AnchorContexts(analysis);
        contexts.visit(root, AnchorState.AT_START.mask(), AnchorState.ALL_MASK);
        return contexts;
    }

    public AnchorAnalysis analysis() {
        return aAnalysis;
    }

    /**
     * @return true, if the node can be part of at least one value satisfying the anchors
     */
    public boolean isLive(Node node) {
        Integer entry = aEntries.get(node);
        Integer need = aNeeds.get(node);
        return entry != null && (aAnalysis.transferOf(node).imageOfMask(entry) & need) != 0;
    }

    /**
     * @return true, if repeating the body of {@code node} exactly {@code k} times can be part of a matching value
     */
    public boolean isLiveCount(Repeat node, long k) {
        Integer entry = aEntries.get(node);
        Integer need = aNeeds.get(node);
        return entry != null && (aAnalysis.repeatRange(node).powers().power(k).imageOfMask(entry) & need) != 0;
    }

    /**
     * Narrows the repetition range {@code [min, max]} of {@code node} to the counts that can be part of a matching value.
     *
     * @param max {@code -1} means unbounded
     * @return {@code {min, max}} narrowed; unchanged if no count is live
     */
    public long[] liveCountRange(Repeat node, long min, long max) {
        TransferPowers powers = aAnalysis.repeatRange(node).powers();
        long periodStart = Math.max(min, powers.prefix());
        long scanEnd = periodStart + powers.cycle() - 1;
        long liveMin = -1;
        for (long k = min; k <= (max < 0 ? scanEnd : Math.min(max, scanEnd)); k++) {
            if (isLiveCount(node, k)) {
                liveMin = k;
                break;
            }
        }
        if (liveMin < 0) {
            return new long[]{min, max};
        }
        long liveMax = -1;
        if (max < 0) {
            for (long k = periodStart; k <= scanEnd; k++) {
                if (isLiveCount(node, k)) {
                    return new long[]{liveMin, -1};
                }
            }
            for (long k = periodStart - 1; k >= liveMin; k--) {
                if (isLiveCount(node, k)) {
                    liveMax = k;
                    break;
                }
            }
        } else {
            long lowest = Math.max(liveMin, max - powers.prefix() - powers.cycle());
            for (long k = max; k >= lowest; k--) {
                if (isLiveCount(node, k)) {
                    liveMax = k;
                    break;
                }
            }
        }
        return new long[]{liveMin, liveMax < 0 ? liveMin : liveMax};
    }

    private void record(Node node, int entry, int need) {
        aEntries.merge(node, entry, (a, b) -> a | b);
        aNeeds.merge(node, need, (a, b) -> a | b);
    }

    private void visit(Node node, int entry, int need) {
        if (entry == 0) {
            return;
        }
        record(node, entry, need);
        if (node instanceof Sequence sequence) {
            Node[] nodes = sequence.getNodes();
            int[] needs = new int[nodes.length];
            int n = need;
            for (int i = nodes.length - 1; i >= 0; i--) {
                needs[i] = n;
                n = aAnalysis.transferOf(nodes[i]).preImage(n);
            }
            int e = entry;
            for (int i = 0; i < nodes.length; i++) {
                visit(nodes[i], e, needs[i]);
                e = aAnalysis.transferOf(nodes[i]).imageOfMask(e) & needs[i];
            }
        } else if (node instanceof Choice choice) {
            for (Node alternative : choice.getNodes()) {
                visit(alternative, entry, need);
            }
        } else if (node instanceof Repeat repeat) {
            AnchorAnalysis.RepeatRange range = aAnalysis.repeatRange(repeat);
            if (range.max() == 0) {
                return;
            }
            long lastIteration = range.max() < 0 ? -1 : range.max() - 1L;
            Transfer beforeOrAfterIterations = range.powers().unionRange(0, lastIteration);
            // Entered after any number of previous iterations; must leave the remaining iterations a chance to finish
            visit(repeat.getNode(), beforeOrAfterIterations.imageOfMask(entry), beforeOrAfterIterations.preImage(need));
        } else if (node instanceof Group group) {
            visit(group.getNode(), entry, need);
        }
        // Leaves, group references and lookarounds (zero-width; bodies are not generated) have no children to visit
    }
}
