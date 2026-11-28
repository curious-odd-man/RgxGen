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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Transfer} and {@link TransferPowers} against a naive boolean-matrix model.
 */
public class TransferTest {
    private static final int RANDOM_CASES = 5_000;

    private static boolean[][] toMatrix(Transfer t) {
        boolean[][] m = new boolean[COUNT][COUNT];
        for (int f = 0; f < COUNT; f++) {
            for (int to = 0; to < COUNT; to++) {
                m[f][to] = (t.image(f) & mask(to)) != 0;
            }
        }
        return m;
    }

    private static Transfer fromMatrix(boolean[][] m) {
        Transfer t = Transfer.EMPTY;
        for (int f = 0; f < COUNT; f++) {
            for (int to = 0; to < COUNT; to++) {
                if (m[f][to]) {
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
            int toMask = random.nextInt(ALL + 1);
            int fromMask = random.nextInt(ALL + 1);
            boolean[][] m = toMatrix(t);
            int expectedPre = 0;
            int expectedImage = 0;
            for (int f = 0; f < COUNT; f++) {
                for (int to = 0; to < COUNT; to++) {
                    if (m[f][to] && (toMask & mask(to)) != 0) {
                        expectedPre |= mask(f);
                    }
                    if (m[f][to] && (fromMask & mask(f)) != 0) {
                        expectedImage |= mask(to);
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
            int k = powers.pickFeasible(random, 0, 100, S0, mask(E1));
            assertTrue(k >= 1 && k <= 100);
        }
        // Only zero repetitions are feasible once the value ended
        assertEquals(0, powers.pickFeasible(random, 0, 100, E1, mask(E1)));
        assertEquals(-1, powers.pickFeasible(random, 1, 100, E1, ALL));
    }

    @Test
    void anchorTransfersTest() {
        assertEquals(mask(M), Transfer.CHAR.image(S0));
        assertEquals(0, Transfer.CHAR.image(E1));
        assertEquals(mask(T), Transfer.LINE_TERMINATOR.image(E1));
        assertEquals(0, Transfer.CARET.image(M));
        assertEquals(mask(E1), Transfer.DOLLAR.image(M));
        // `a$b` matches nothing
        assertEquals(0, Transfer.CHAR.then(Transfer.DOLLAR).then(Transfer.CHAR).image(S0));
        // `$^` matches the empty string
        assertEquals(mask(E0), Transfer.DOLLAR.then(Transfer.CARET).image(S0));
    }
}
