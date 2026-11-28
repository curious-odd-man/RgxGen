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

import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;
import com.github.curiousoddman.rgxgen.nodes.*;
import com.github.curiousoddman.rgxgen.util.Util;

import java.math.BigInteger;
import java.util.Optional;

import static com.github.curiousoddman.rgxgen.analysis.AnchorState.AT_START;
import static com.github.curiousoddman.rgxgen.analysis.AnchorState.COUNT;

/**
 * Estimation of unique values for patterns with {@code ^} or {@code $} inside the pattern.
 * <p>
 * Same idea as {@link com.github.curiousoddman.rgxgen.visitors.UniqueValuesCountingVisitor}, but counts are kept per
 * pair of {@link AnchorState}s (a matrix): paths that violate anchors are not counted. Like the visitor, it counts paths,
 * so values produced by several paths are counted several times.
 */
public final class AnchorCounting {
    private final AnchorAnalysis aAnalysis;
    private final boolean aCaseInsensitive;

    private AnchorCounting(AnchorAnalysis analysis, RgxGenProperties properties) {
        aAnalysis = analysis;
        aCaseInsensitive = RgxGenOption.CASE_INSENSITIVE.getFromPropertiesOrDefault(properties);
    }

    /**
     * @param analysis analysis in {@link AnchorAnalysis.Mode#PATTERN} mode
     * @return estimation, or empty if infinite
     */
    public static Optional<BigInteger> estimate(Node root, AnchorAnalysis analysis, RgxGenProperties properties) {
        BigInteger[][] counts = new AnchorCounting(analysis, properties).count(root);
        if (counts == null) {
            return Optional.empty();
        }
        BigInteger total = BigInteger.ZERO;
        for (int to = 0; to < COUNT; to++) {
            total = addCells(total, counts[AT_START.ordinal()][to]);
        }
        return Optional.ofNullable(total);
    }

    // Count matrices, indexed by AnchorState ordinals: cell [from][to] is the number of paths from state `from` to
    // state `to`; null means infinitely many.

    private static BigInteger[][] zero() {
        BigInteger[][] m = new BigInteger[COUNT][COUNT];
        for (BigInteger[] row : m) {
            java.util.Arrays.fill(row, BigInteger.ZERO);
        }
        return m;
    }

    private static BigInteger[][] identity() {
        BigInteger[][] m = zero();
        for (int i = 0; i < COUNT; i++) {
            m[i][i] = BigInteger.ONE;
        }
        return m;
    }

    private static BigInteger[][] scaled(Transfer transfer, BigInteger count) {
        BigInteger[][] m = zero();
        for (int from = 0; from < COUNT; from++) {
            for (int to = 0; to < COUNT; to++) {
                if (transfer.contains(from, to)) {
                    m[from][to] = count;
                }
            }
        }
        return m;
    }

    private static boolean isZero(BigInteger v) {
        return v != null && v.signum() == 0;
    }

    private static BigInteger addCells(BigInteger a, BigInteger b) {
        return a == null || b == null ? null : a.add(b);
    }

    private static BigInteger multiplyCells(BigInteger a, BigInteger b) {
        if (isZero(a) || isZero(b)) {
            return BigInteger.ZERO;
        }
        return a == null || b == null ? null : a.multiply(b);
    }

    private static BigInteger[][] multiply(BigInteger[][] a, BigInteger[][] b) {
        BigInteger[][] r = zero();
        for (int i = 0; i < COUNT; i++) {
            for (int k = 0; k < COUNT; k++) {
                if (isZero(a[i][k])) {
                    continue;
                }
                for (int j = 0; j < COUNT; j++) {
                    r[i][j] = addCells(r[i][j], multiplyCells(a[i][k], b[k][j]));
                }
            }
        }
        return r;
    }

    private static BigInteger[][] add(BigInteger[][] a, BigInteger[][] b) {
        BigInteger[][] r = zero();
        for (int i = 0; i < COUNT; i++) {
            for (int j = 0; j < COUNT; j++) {
                r[i][j] = addCells(a[i][j], b[i][j]);
            }
        }
        return r;
    }

    /**
     * @return transfer of the cells that are not zero
     */
    private static Transfer support(BigInteger[][] m) {
        Transfer t = Transfer.EMPTY;
        for (int i = 0; i < COUNT; i++) {
            for (int j = 0; j < COUNT; j++) {
                if (!isZero(m[i][j])) {
                    t = t.or(Transfer.of(AnchorState.fromIndex(i), AnchorState.fromIndex(j)));
                }
            }
        }
        return t;
    }

    /**
     * @return count matrix, or {@code null} if infinite
     */
    private BigInteger[][] count(Node node) {
        if (node instanceof FinalSymbol finalSymbol) {
            BigInteger variations = aCaseInsensitive ? Util.countCaseInsensitiveVariations(finalSymbol.getValue()) : BigInteger.ONE;
            return scaled(aAnalysis.transferOf(node), variations);
        } else if (node instanceof SymbolSet symbolSet) {
            int size = aCaseInsensitive ? symbolSet.getCaseInsensitiveSymbolSetIndexer().size() : symbolSet.getSymbolSetIndexer().size();
            return scaled(aAnalysis.transferOf(node), BigInteger.valueOf(size));
        } else if (node instanceof AnchorNode) {
            return scaled(aAnalysis.transferOf(node), BigInteger.ONE);
        } else if (node instanceof Sequence sequence) {
            BigInteger[][] result = identity();
            for (Node child : sequence.getNodes()) {
                BigInteger[][] c = count(child);
                if (c == null) {
                    return null;
                }
                result = multiply(result, c);
            }
            return result;
        } else if (node instanceof Choice choice) {
            BigInteger[][] result = zero();
            for (Node alternative : choice.getNodes()) {
                BigInteger[][] c = count(alternative);
                if (c == null) {
                    return null;
                }
                result = add(result, c);
            }
            return result;
        } else if (node instanceof Repeat repeat) {
            BigInteger[][] body = count(repeat.getNode());
            if (body == null) {
                return null;
            }
            int min = repeat.getMin();
            int max = repeat.getMax();
            TransferPowers powers = null;
            if (max < 0) {
                // Unbounded: a cell is infinite if it stays reachable for infinitely many repetitions (periodic tail of
                // the powers); otherwise its paths stop after `prefix` repetitions and the sum is finite.
                powers = new TransferPowers(support(body));
                max = Math.max(min, powers.prefix()) - 1;
            }
            BigInteger[][] power = identity();
            for (int i = 0; i < min; i++) {
                power = multiply(power, body);
            }
            BigInteger[][] result = min <= max ? power : zero();
            for (int i = min + 1; i <= max; i++) {
                power = multiply(power, body);
                result = add(result, power);
            }
            if (powers != null) {
                long tailStart = Math.max(min, powers.prefix());
                Transfer tail = powers.unionRange(tailStart, tailStart + powers.cycle() - 1);
                for (int i = 0; i < COUNT; i++) {
                    for (int j = 0; j < COUNT; j++) {
                        if (tail.contains(i, j)) {
                            result[i][j] = null;
                        }
                    }
                }
            }
            return result;
        } else if (node instanceof Group group) {
            return count(group.getNode());
        } else if (node instanceof Lookaround) {
            // Zero-width
            return identity();
        } else if (node instanceof GroupRef) {
            // A back reference repeats an already chosen value. When the group can be empty and non-empty, both
            // kinds are counted once, so the estimation stays an upper bound.
            return scaled(aAnalysis.transferOf(node), BigInteger.ONE);
        }
        // Unknown node types (custom node creators): cannot estimate
        return null;
    }
}
