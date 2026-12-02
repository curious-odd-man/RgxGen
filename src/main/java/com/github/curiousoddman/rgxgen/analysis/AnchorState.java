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

/**
 * Position of the value generated so far, as far as {@code ^} and {@code $} are concerned.
 * <p>
 * Two facts are all anchors depend on: has anything been emitted (only then {@code ^} is impossible), and was a
 * {@code $} passed (after which nothing but one final line terminator may be emitted). That is why anchors can be
 * honoured exactly without looking at the actual characters.
 * <p>
 * Sets of states are represented as {@code int} bit masks, bit {@link #ordinal()} being the state: see {@link #mask()}.
 */
public enum AnchorState {
    /**
     * Nothing emitted, no {@code $} passed: {@code ^} is possible.
     */
    AT_START,
    /**
     * Something emitted, no {@code $} passed.
     */
    AFTER_TEXT,
    /**
     * {@code $} passed while nothing was emitted, e.g. after {@code $} in {@code $^}: {@code ^} is still possible.
     */
    ENDED_AT_START,
    /**
     * {@code $} passed after some text: nothing more may be emitted, except one final line terminator.
     */
    ENDED_AFTER_TEXT,
    /**
     * {@code $} passed and then the single final line terminator was emitted: {@code a$\n} matches {@code "a\n"}.
     */
    ENDED_AFTER_LINE_TERMINATOR;

    private static final AnchorState[] VALUES = values();

    /**
     * Number of states.
     */
    public static final int COUNT = VALUES.length;

    /**
     * Mask of all states.
     */
    public static final int ALL_MASK = (1 << COUNT) - 1;

    /**
     * @return mask containing only this state
     */
    public int mask() {
        return 1 << ordinal();
    }

    /**
     * @return true if nothing was emitted in this state
     */
    public boolean isEmpty() {
        return this == AT_START || this == ENDED_AT_START;
    }

    /**
     * @param index ordinal of a state
     * @return the state
     */
    public static AnchorState fromIndex(int index) {
        return VALUES[index];
    }

    /**
     * @param mask mask with exactly one state
     * @return that state
     */
    public static AnchorState fromSingleStateMask(int mask) {
        if (Integer.bitCount(mask) != 1) {
            throw new IllegalArgumentException("Exactly one state expected: " + maskToString(mask));
        }
        return VALUES[Integer.numberOfTrailingZeros(mask)];
    }

    /**
     * @return readable form of a mask, e.g. {@code {AT_START, AFTER_TEXT}}
     */
    public static String maskToString(int mask) {
        StringBuilder sb = new StringBuilder("{");
        for (AnchorState state : VALUES) {
            if ((mask & state.mask()) != 0) {
                if (sb.length() > 1) {
                    sb.append(", ");
                }
                sb.append(state);
            }
        }
        return sb.append('}').toString();
    }
}
