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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Powers {@code T^0, T^1, ...} of the transfer of a repeated node.
 * <p>
 * There are finitely many transfers, so the sequence of powers is eventually periodic: after {@code prefix} elements
 * it repeats with period {@code cycle}. Any power, and any union of powers over a range of repetitions (even an
 * unbounded one), is therefore answered from a short table.
 */
public final class TransferPowers {
    /**
     * {@link #pickFeasible} draws this many random counts before scanning for the smallest feasible one. Not an option:
     * both ways return a valid count. The scan is practically only reached when very few counts of the range are feasible
     * (with 1 feasible count in 200, in under 1% of the picks), so it only affects how counts are distributed in such
     * rare cases, never whether values match.
     */
    private static final int RANDOM_PICK_ATTEMPTS = 1_000;

    private final List<Transfer> aPowers = new ArrayList<>();
    private final int aPrefix;
    private final int aCycle;

    public TransferPowers(Transfer body) {
        Map<Transfer, Integer> seen = new HashMap<>();
        Transfer current = Transfer.IDENTITY;
        while (!seen.containsKey(current)) {
            seen.put(current, aPowers.size());
            aPowers.add(current);
            current = current.then(body);
        }
        aPrefix = seen.get(current);
        aCycle = aPowers.size() - aPrefix;
    }

    /**
     * @return number of powers before the sequence of powers becomes periodic
     */
    public int prefix() {
        return aPrefix;
    }

    /**
     * @return period of the sequence of powers
     */
    public int cycle() {
        return aCycle;
    }

    /**
     * @return {@code T^k}
     */
    public Transfer power(long k) {
        if (k < aPowers.size()) {
            return aPowers.get((int) k);
        }
        return aPowers.get((int) (aPrefix + (k - aPrefix) % aCycle));
    }

    /**
     * Last repetition count that has to be inspected to cover every distinct power in {@code [min, max]}.
     *
     * @param max {@code -1} means unbounded
     */
    private long coveringBound(long min, long max) {
        long bound = Math.max(min, aPrefix) + aCycle - 1;
        return max < 0 ? bound : Math.min(max, bound);
    }

    /**
     * @param max {@code -1} means unbounded
     * @return union of {@code T^k} for {@code min <= k <= max}
     */
    public Transfer unionRange(long min, long max) {
        Transfer result = Transfer.EMPTY;
        long bound = coveringBound(min, max);
        for (long k = min; k <= bound; k++) {
            result = result.or(power(k));
        }
        return result;
    }

    /**
     * @return true, if repeating {@code k} times from state {@code from} can end in one of the {@code needMask} states
     */
    public boolean feasible(long k, AnchorState from, int needMask) {
        return (power(k).image(from) & needMask) != 0;
    }

    /**
     * Picks a repetition count uniformly among the feasible ones in {@code [min, max]} (both inclusive).
     *
     * @return the count, or {@code -1} if no count is feasible
     */
    public int pickFeasible(RandomGenerator random, int min, int max, AnchorState from, int needMask) {
        long range = (long) max - min + 1;
        // Uniform rejection sampling: exactly uniform over the feasible counts
        for (int attempt = 0; attempt < RANDOM_PICK_ATTEMPTS; attempt++) {
            int k = (int) (min + random.nextLong(range));
            if (feasible(k, from, needMask)) {
                return k;
            }
        }
        // Feasible counts are very sparse: fall back to a deterministic scan of the distinct powers
        long bound = coveringBound(min, max);
        for (long k = min; k <= bound; k++) {
            if (feasible(k, from, needMask)) {
                return (int) k;
            }
        }
        return -1;
    }
}
