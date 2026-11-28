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

import com.github.curiousoddman.rgxgen.analysis.AnchorContexts;
import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.iterators.ReferenceIterator;
import com.github.curiousoddman.rgxgen.iterators.StringIterator;
import com.github.curiousoddman.rgxgen.iterators.suppliers.*;
import com.github.curiousoddman.rgxgen.nodes.*;
import com.github.curiousoddman.rgxgen.util.MinMax;
import com.github.curiousoddman.rgxgen.util.Util;

import java.util.*;
import java.util.function.Supplier;

import static com.github.curiousoddman.rgxgen.parsing.dflt.ConstantsProvider.makeAsciiCharacterArray;

public class UniqueGenerationVisitor implements NodeVisitor {
    private final List<Supplier<StringIterator>> aIterators = new ArrayList<>();
    private final Map<Integer, List<ReferenceIterator>> aReferenceIteratorMap;
    private final Map<Integer, StringIterator> aGroupIterators;
    private final RgxGenProperties aProperties;
    /**
     * Used to skip alternatives and repetition counts that can never satisfy {@code ^} and {@code $}; {@code null} if not needed.
     */
    private final AnchorContexts aAnchorContexts;

    public UniqueGenerationVisitor(RgxGenProperties properties) {
        this(new HashMap<>(), new HashMap<>(), properties);
    }

    /**
     * @param anchorContexts anchor contexts of the visited tree, to skip parts that can never satisfy {@code ^} and {@code $}
     */
    public UniqueGenerationVisitor(RgxGenProperties properties, AnchorContexts anchorContexts) {
        this(new HashMap<>(), new HashMap<>(), properties, anchorContexts);
    }

    public UniqueGenerationVisitor(Map<Integer, List<ReferenceIterator>> referenceIteratorMap, Map<Integer, StringIterator> groupIterators, RgxGenProperties properties) {
        this(referenceIteratorMap, groupIterators, properties, null);
    }

    private UniqueGenerationVisitor(Map<Integer, List<ReferenceIterator>> referenceIteratorMap, Map<Integer, StringIterator> groupIterators, RgxGenProperties properties,
                                    AnchorContexts anchorContexts) {
        aReferenceIteratorMap = referenceIteratorMap;
        aGroupIterators = groupIterators;
        aProperties = properties;
        aAnchorContexts = anchorContexts;
    }

    private UniqueGenerationVisitor child() {
        return new UniqueGenerationVisitor(aReferenceIteratorMap, aGroupIterators, aProperties, aAnchorContexts);
    }

    @Override
    public void visit(SymbolSet node) {
        if (RgxGenOption.CASE_INSENSITIVE.getFromPropertiesOrDefault(aProperties)) {
            aIterators.add(new IndexIteratorSupplier(node.getCaseInsensitiveSymbolSetIndexer()));
        } else {
            aIterators.add(new IndexIteratorSupplier(node.getSymbolSetIndexer()));
        }
    }

    @Override
    public void visit(Choice node) {
        List<List<Supplier<StringIterator>>> nodeIterators = new ArrayList<>(node.getNodes().length);
        List<Node> alternatives = Arrays.asList(node.getNodes());
        if (aAnchorContexts != null) {
            List<Node> live = alternatives.stream().filter(aAnchorContexts::isLive).toList();
            if (!live.isEmpty()) {
                alternatives = live;
            }
        }
        for (Node n : alternatives) {
            UniqueGenerationVisitor v = child();
            n.visit(v);
            nodeIterators.add(v.aIterators);
        }

        aIterators.add(new ChoiceIteratorSupplier(nodeIterators));
    }

    @Override
    public void visit(FinalSymbol node) {
        if (RgxGenOption.CASE_INSENSITIVE.getFromPropertiesOrDefault(aProperties)) {
            aIterators.add(new SingleCaseInsensitiveValueIteratorSupplier(node.getValue()));
        } else {
            aIterators.add(new SingleValueIteratorSupplier(node.getValue()));
        }
    }

    @Override
    public void visit(Repeat node) {
        // Getting all possible sub node contents
        UniqueGenerationVisitor v = child();
        node.getNode().visit(v);

        MinMax minMax = Util.getMinMax(node, aProperties);
        int min = minMax.min();
        int max = calculateMaxRepetitions(node);
        if (aAnchorContexts != null) {
            long[] live = aAnchorContexts.liveCountRange(node, min, max);
            min = (int) live[0];
            max = (int) live[1];
        }

        aIterators.add(
                new IncrementalLengthIteratorSupplier(
                        new PermutationsIteratorSupplier(v.aIterators),
                        min,
                        max
                )
        );
    }

    private int calculateMaxRepetitions(Repeat node) {
        if (node.getMax() != -1) {
            return node.getMax();
        }

        Optional<Integer> fromProperties = RgxGenOption.INFINITE_PATTERN_REPETITION.getFromProperties(aProperties);
        return fromProperties.orElse(-1);
    }

    @Override
    public void visit(Sequence node) {
        UniqueGenerationVisitor v = child();
        for (Node n : node.getNodes()) {
            n.visit(v);
        }
        aIterators.add(new PermutationsIteratorSupplier(v.aIterators));
    }

    @Override
    public void visit(NotSymbol node) {
        aIterators.add(new NegativeIteratorSupplier(node.getPattern(), new IncrementalLengthIteratorSupplier(new ArrayIteratorSupplier(makeAsciiCharacterArray()), 0, -1)));
    }

    @Override
    public void visit(GroupRef node) {
        aIterators.add(new ReferenceIteratorSupplier(aReferenceIteratorMap, aGroupIterators, node.getIndex()));
    }

    @Override
    public void visit(Group node) {
        UniqueGenerationVisitor v = child();
        node.getNode()
                .visit(v);

        aIterators.add(new GroupIteratorSupplier(new PermutationsIteratorSupplier(v.aIterators), aReferenceIteratorMap, aGroupIterators, node.getIndex()));
    }

    /**
     * Anchors are zero-width: they contribute an empty string (without it, patterns like {@code ^} or {@code ^$}
     * produced no values at all).
     */
    @Override
    public void visit(AnchorNode anchorNode) {
        aIterators.add(new SingleValueIteratorSupplier(""));
    }

    /**
     * Lookarounds are zero-width: they contribute an empty string. Values are verified against the pattern by {@code RgxGen}.
     */
    @Override
    public void visit(Lookaround node) {
        aIterators.add(new SingleValueIteratorSupplier(""));
    }

    public StringIterator getUniqueStrings() {
        return aIterators.get(0)
                .get();
    }
}
