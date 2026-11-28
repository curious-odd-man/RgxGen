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
 * Stored as a bit set of {@code COUNT * COUNT} bits, bit {@code from.ordinal() * COUNT + to.ordinal()}. Immutable.
 * Sets of states (images, pre-images, masks) are {@code int} bit masks, see {@link AnchorState#mask()}.
 */
public final class Transfer {
    public static final Transfer EMPTY = new Transfer(0);
    public static final Transfer IDENTITY = of(AT_START, AT_START, AFTER_TEXT, AFTER_TEXT, ENDED_AT_START, ENDED_AT_START,
            ENDED_AFTER_TEXT, ENDED_AFTER_TEXT, ENDED_AFTER_LINE_TERMINATOR, ENDED_AFTER_LINE_TERMINATOR);
    /**
     * Emits at least one character. Not possible once {@code $} was passed.
     */
    public static final Transfer CHAR = of(AT_START, AFTER_TEXT, AFTER_TEXT, AFTER_TEXT);
    /**
     * Emits exactly one line terminator: an ordinary character, or the final line terminator allowed after {@code $}.
     */
    public static final Transfer LINE_TERMINATOR = of(AT_START, AFTER_TEXT, AFTER_TEXT, AFTER_TEXT,
            ENDED_AT_START, ENDED_AFTER_LINE_TERMINATOR, ENDED_AFTER_TEXT, ENDED_AFTER_LINE_TERMINATOR);
    public static final Transfer CARET = of(AT_START, AT_START, ENDED_AT_START, ENDED_AT_START);
    public static final Transfer DOLLAR = of(AT_START, ENDED_AT_START, AFTER_TEXT, ENDED_AFTER_TEXT, ENDED_AT_START, ENDED_AT_START,
            ENDED_AFTER_TEXT, ENDED_AFTER_TEXT, ENDED_AFTER_LINE_TERMINATOR, ENDED_AFTER_LINE_TERMINATOR);

    private final int aBits;

    private Transfer(int bits) {
        aBits = bits;
    }

    /**
     * @param pairs from/to pairs: {@code of(AT_START, AFTER_TEXT, AFTER_TEXT, AFTER_TEXT)} is
     *              {@code {AT_START->AFTER_TEXT, AFTER_TEXT->AFTER_TEXT}}
     */
    public static Transfer of(AnchorState... pairs) {
        if (pairs.length % 2 != 0) {
            throw new IllegalArgumentException("from/to pairs expected");
        }
        int bits = 0;
        for (int i = 0; i < pairs.length; i += 2) {
            bits |= 1 << (pairs[i].ordinal() * COUNT + pairs[i + 1].ordinal());
        }
        return new Transfer(bits);
    }

    /**
     * @return states reachable from {@code from}, as a mask
     */
    public int image(AnchorState from) {
        return imageAt(from.ordinal());
    }

    /**
     * @param fromIndex ordinal of the from-state
     * @return states reachable from it, as a mask
     */
    int imageAt(int fromIndex) {
        return (aBits >>> (fromIndex * COUNT)) & ALL_MASK;
    }

    /**
     * @return true, if {@code fromIndex -> toIndex} (ordinals) is in the relation
     */
    boolean contains(int fromIndex, int toIndex) {
        return (imageAt(fromIndex) & (1 << toIndex)) != 0;
    }

    /**
     * @return states reachable from any state in {@code fromMask}, as a mask
     */
    public int imageOfMask(int fromMask) {
        int result = 0;
        for (int s = 0; s < COUNT; s++) {
            if ((fromMask & (1 << s)) != 0) {
                result |= imageAt(s);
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
            if ((imageAt(s) & toMask) != 0) {
                result |= 1 << s;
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
            bits |= next.imageOfMask(imageAt(s)) << (s * COUNT);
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
     * Every path possible from any state is also possible from {@link AnchorState#AT_START}, so that state shows all paths.
     *
     * @return true if a path producing an empty value exists
     */
    public boolean canBeEmpty() {
        return (image(AT_START) & (AT_START.mask() | ENDED_AT_START.mask())) != 0;
    }

    /**
     * @return true if a path producing a non-empty value exists
     */
    public boolean canBeNonEmpty() {
        return (image(AT_START) & (AFTER_TEXT.mask() | ENDED_AFTER_TEXT.mask() | ENDED_AFTER_LINE_TERMINATOR.mask())) != 0;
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
        for (AnchorState from : AnchorState.values()) {
            for (AnchorState to : AnchorState.values()) {
                if ((image(from) & to.mask()) != 0) {
                    if (!first) {
                        sb.append(", ");
                    }
                    first = false;
                    sb.append(from).append("->").append(to);
                }
            }
        }
        return sb.append('}').toString();
    }
}
