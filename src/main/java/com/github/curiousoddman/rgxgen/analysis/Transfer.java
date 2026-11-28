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

import static com.github.curiousoddman.rgxgen.analysis.AnchorState.*;

/**
 * Relation between {@link AnchorState}s: "entering a node in state {@code from}, it can be left in state {@code to}".
 * <p>
 * Stored as a bit set of {@code COUNT * COUNT} bits, bit {@code from * COUNT + to}. Immutable.
 */
public final class Transfer {
    public static final Transfer EMPTY = new Transfer(0);
    public static final Transfer IDENTITY = of(S0, S0, M, M, E0, E0, E1, E1, T, T);
    /**
     * Emits at least one character. Not possible once {@code $} was passed.
     */
    public static final Transfer CHAR = of(S0, M, M, M);
    /**
     * Emits exactly one line terminator: an ordinary character, or the final line terminator allowed after {@code $}.
     */
    public static final Transfer LINE_TERMINATOR = of(S0, M, M, M, E0, T, E1, T);
    public static final Transfer CARET = of(S0, S0, E0, E0);
    public static final Transfer DOLLAR = of(S0, E0, M, E1, E0, E0, E1, E1, T, T);

    private final int aBits;

    private Transfer(int bits) {
        aBits = bits;
    }

    /**
     * @param pairs from/to pairs: {@code of(S0, M, M, M)} is {@code {S0->M, M->M}}
     */
    public static Transfer of(int... pairs) {
        int bits = 0;
        for (int i = 0; i < pairs.length; i += 2) {
            bits |= 1 << (pairs[i] * COUNT + pairs[i + 1]);
        }
        return new Transfer(bits);
    }

    /**
     * @return states reachable from {@code from}, as a mask
     */
    public int image(int from) {
        return (aBits >>> (from * COUNT)) & ALL;
    }

    /**
     * @return states reachable from any state in {@code fromMask}, as a mask
     */
    public int imageOfMask(int fromMask) {
        int result = 0;
        for (int s = 0; s < COUNT; s++) {
            if ((fromMask & mask(s)) != 0) {
                result |= image(s);
            }
        }
        return result;
    }

    /**
     * @return states from which at least one state of {@code toMask} is reachable, as a mask
     */
    public int preImage(int toMask) {
        int result = 0;
        for (int s = 0; s < COUNT; s++) {
            if ((image(s) & toMask) != 0) {
                result |= mask(s);
            }
        }
        return result;
    }

    /**
     * Relational composition: this node followed by {@code next}.
     */
    public Transfer then(Transfer next) {
        int bits = 0;
        for (int s = 0; s < COUNT; s++) {
            bits |= next.imageOfMask(image(s)) << (s * COUNT);
        }
        return new Transfer(bits);
    }

    public Transfer or(Transfer other) {
        return new Transfer(aBits | other.aBits);
    }

    public boolean isEmpty() {
        return aBits == 0;
    }

    /**
     * @return true if from the {@code S0} state a path producing an empty value exists
     */
    public boolean canBeEmpty() {
        int image = image(S0);
        return (image & (mask(S0) | mask(E0))) != 0;
    }

    /**
     * @return true if from the {@code S0} state a path producing a non-empty value exists
     */
    public boolean canBeNonEmpty() {
        int image = image(S0);
        return (image & (mask(M) | mask(E1) | mask(T))) != 0;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Transfer t && t.aBits == aBits;
    }

    @Override
    public int hashCode() {
        return aBits;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("Transfer{");
        boolean first = true;
        for (int from = 0; from < COUNT; from++) {
            for (int to = 0; to < COUNT; to++) {
                if ((image(from) & mask(to)) != 0) {
                    if (!first) {
                        sb.append(", ");
                    }
                    first = false;
                    sb.append(AnchorState.toString(from)).append("->").append(AnchorState.toString(to));
                }
            }
        }
        return sb.append('}').toString();
    }
}
