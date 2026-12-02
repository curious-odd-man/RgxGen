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

import org.junit.jupiter.api.Test;

import java.util.Random;

import static com.github.curiousoddman.rgxgen.analysis.AnchorState.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link Transfer} and {@link TransferPowers} against a naive boolean-matrix model.
 */
public class TransferTest {
    private static final int RANDOM_CASES = 5_000;

    private static boolean[][] toMatrix(Transfer t) {
        boolean[][] m = new boolean[COUNT][COUNT];
        for (AnchorState f : AnchorState.values()) {
            for (AnchorState to : AnchorState.values()) {
                m[f.ordinal()][to.ordinal()] = (t.image(f) & to.mask()) != 0;
            }
        }
        return m;
    }

    private static Transfer fromMatrix(boolean[][] m) {
        Transfer t = Transfer.EMPTY;
        for (AnchorState f : AnchorState.values()) {
            for (AnchorState to : AnchorState.values()) {
                if (m[f.ordinal()][to.ordinal()]) {
                    t = t.or(Transfer.of(f, to));
                }
            }
        }
        return t;
    }

    private static boolean[][] multiply(boolean[][] a, boolean[][] b) {
        boolean[][] r = new boolean[COUNT][COUNT];
        for (int i = 0; i < COUNT; i++) {
            for (int j = 0; j < COUNT; j++) {
                for (int k = 0; k < COUNT; k++) {
                    r[i][j] |= a[i][k] && b[k][j];
                }
            }
        }
        return r;
    }

    private static Transfer random(Random random) {
        boolean[][] m = new boolean[COUNT][COUNT];
        int density = 1 + random.nextInt(4);
        for (int f = 0; f < COUNT; f++) {
            for (int to = 0; to < COUNT; to++) {
                m[f][to] = random.nextInt(5) < density;
            }
        }
        return fromMatrix(m);
    }

    @Test
    void compositionMatchesMatrixProductTest() {
        Random random = new Random(1);
        for (int i = 0; i < RANDOM_CASES; i++) {
            Transfer a = random(random);
            Transfer b = random(random);
            assertEquals(fromMatrix(multiply(toMatrix(a), toMatrix(b))), a.then(b));
        }
    }

    @Test
    void imagesAndPreImagesTest() {
        Random random = new Random(2);
        for (int i = 0; i < RANDOM_CASES; i++) {
            Transfer t = random(random);
            int toMask = random.nextInt(ALL_MASK + 1);
            int fromMask = random.nextInt(ALL_MASK + 1);
            boolean[][] m = toMatrix(t);
            int expectedPre = 0;
            int expectedImage = 0;
            for (int f = 0; f < COUNT; f++) {
                for (int to = 0; to < COUNT; to++) {
                    if (m[f][to] && (toMask & (1 << to)) != 0) {
                        expectedPre |= 1 << f;
                    }
                    if (m[f][to] && (fromMask & (1 << f)) != 0) {
                        expectedImage |= 1 << to;
                    }
                }
            }
            assertEquals(expectedPre, t.preImage(toMask));
            assertEquals(expectedImage, t.imageOfMask(fromMask));
        }
    }

    @Test
    void powersMatchRepeatedCompositionTest() {
        Random random = new Random(3);
        for (int i = 0; i < 500; i++) {
            Transfer body = random(random);
            TransferPowers powers = new TransferPowers(body);
            Transfer naive = Transfer.IDENTITY;
            Transfer naiveUnion = Transfer.EMPTY;
            for (int k = 0; k <= 200; k++) {
                assertEquals(naive, powers.power(k), "power " + k + " of " + body);
                naiveUnion = naiveUnion.or(naive);
                assertEquals(naiveUnion, powers.unionRange(0, k));
                naive = naive.then(body);
            }
            // Unbounded and huge ranges terminate and cover everything
            assertEquals(naiveUnion, powers.unionRange(0, -1));
            assertEquals(naiveUnion, powers.unionRange(0, Integer.MAX_VALUE));
            assertEquals(powers.power(1_000_003L), powers.power(1_000_003L % 2 == 0 ? 1_000_002L + 2 : 1_000_003L));
        }
    }

    @Test
    void pickFeasibleOnlyReturnsFeasibleCountsTest() {
        Random random = new Random(4);
        // (a$|x): `a$` can only be the last iteration
        Transfer body = Transfer.CHAR.or(Transfer.CHAR.then(Transfer.DOLLAR));
        TransferPowers powers = new TransferPowers(body);
        for (int i = 0; i < 1000; i++) {
            int k = powers.pickFeasible(random, 0, 100, AT_START, ENDED_AFTER_TEXT.mask());
            assertTrue(k >= 1 && k <= 100);
        }
        // Only zero repetitions are feasible once the value ended
        assertEquals(0, powers.pickFeasible(random, 0, 100, ENDED_AFTER_TEXT, ENDED_AFTER_TEXT.mask()));
        assertEquals(-1, powers.pickFeasible(random, 1, 100, ENDED_AFTER_TEXT, ALL_MASK));
    }

    @Test
    void anchorTransfersTest() {
        assertEquals(AFTER_TEXT.mask(), Transfer.CHAR.image(AT_START));
        assertEquals(0, Transfer.CHAR.image(ENDED_AFTER_TEXT));
        assertEquals(ENDED_AFTER_LINE_TERMINATOR.mask(), Transfer.LINE_TERMINATOR.image(ENDED_AFTER_TEXT));
        assertEquals(0, Transfer.CARET.image(AFTER_TEXT));
        assertEquals(ENDED_AFTER_TEXT.mask(), Transfer.DOLLAR.image(AFTER_TEXT));
        // `a$b` matches nothing
        assertEquals(0, Transfer.CHAR.then(Transfer.DOLLAR).then(Transfer.CHAR).image(AT_START));
        // `$^` matches the empty string
        assertEquals(ENDED_AT_START.mask(), Transfer.DOLLAR.then(Transfer.CARET).image(AT_START));
    }

    @Test
    void anchorStateMasksTest() {
        assertEquals("{AT_START, ENDED_AFTER_TEXT}", AnchorState.maskToString(AT_START.mask() | ENDED_AFTER_TEXT.mask()));
        for (AnchorState state : AnchorState.values()) {
            assertEquals(state, AnchorState.fromSingleStateMask(state.mask()));
            assertEquals(state, AnchorState.fromIndex(state.ordinal()));
        }
        assertThrows(IllegalArgumentException.class, () -> AnchorState.fromSingleStateMask(AT_START.mask() | AFTER_TEXT.mask()));
        assertThrows(IllegalArgumentException.class, () -> AnchorState.fromSingleStateMask(0));
        assertEquals("Transfer{AT_START->AT_START, ENDED_AT_START->ENDED_AT_START}", Transfer.CARET.toString());
    }
}
