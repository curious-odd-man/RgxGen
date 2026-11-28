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
 * States of the anchor automaton used to honour {@code ^} and {@code $} anywhere in a pattern.
 * <p>
 * The state answers two questions about the value generated so far: has anything been emitted, and was a {@code $}
 * passed (after which nothing but one final line terminator may be emitted). This is all {@code ^} and {@code $}
 * depend on, which is why anchors can be honoured exactly without looking at the actual characters.
 * <p>
 * Sets of states are represented as bit masks: bit {@code i} is state {@code i}.
 */
public final class AnchorState {
    /**
     * Nothing emitted, no {@code $} passed.
     */
    public static final int S0 = 0;
    /**
     * Something emitted, no {@code $} passed.
     */
    public static final int M = 1;
    /**
     * Nothing emitted, {@code $} passed.
     */
    public static final int E0 = 2;
    /**
     * Something emitted, {@code $} passed.
     */
    public static final int E1 = 3;
    /**
     * {@code $} passed and then the single final line terminator was emitted ({@code a$\n} matches {@code "a\n"}).
     */
    public static final int T = 4;

    public static final int COUNT = 5;
    public static final int ALL = (1 << COUNT) - 1;

    private AnchorState() {
    }

    public static int mask(int state) {
        return 1 << state;
    }

    /**
     * @return true if the emitted value is empty in this state
     */
    public static boolean isEmpty(int state) {
        return state == S0 || state == E0;
    }

    public static String toString(int state) {
        return switch (state) {
            case S0 -> "S0";
            case M -> "M";
            case E0 -> "E0";
            case E1 -> "E1";
            case T -> "T";
            default -> "?" + state;
        };
    }

    public static String maskToString(int mask) {
        StringBuilder sb = new StringBuilder("{");
        for (int s = 0; s < COUNT; s++) {
            if ((mask & mask(s)) != 0) {
                if (sb.length() > 1) {
                    sb.append(',');
                }
                sb.append(toString(s));
            }
        }
        return sb.append('}').toString();
    }
}
