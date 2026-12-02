package com.github.curiousoddman.rgxgen.iterators;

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

import java.util.NoSuchElementException;
import java.util.function.Predicate;

/**
 * Iterator that returns only values accepted by a predicate.
 * <p>
 * To avoid endless loops over values that are never accepted, the iteration stops once {@code maxConsecutiveRejections}
 * values in a row were rejected.
 */
public class FilteringStringIterator implements StringIterator {
    private final StringIterator aIterator;
    private final Predicate<String> aPredicate;
    private final int aMaxConsecutiveRejections;

    private String aCurrent;
    private String aNext;
    private boolean aNextComputed;

    public FilteringStringIterator(StringIterator iterator, Predicate<String> predicate, int maxConsecutiveRejections) {
        aIterator = iterator;
        aPredicate = predicate;
        aMaxConsecutiveRejections = maxConsecutiveRejections;
    }

    private void computeNext() {
        aNextComputed = true;
        aNext = null;
        int rejections = 0;
        while (aIterator.hasNext()) {
            String candidate = aIterator.next();
            if (aPredicate.test(candidate)) {
                aNext = candidate;
                return;
            }
            if (++rejections >= aMaxConsecutiveRejections) {
                return;
            }
        }
    }

    @Override
    public boolean hasNext() {
        if (!aNextComputed) {
            computeNext();
        }
        return aNext != null;
    }

    @Override
    public String next() {
        if (!hasNext()) {
            throw new NoSuchElementException("No more unique values");
        }
        aCurrent = aNext;
        aNextComputed = false;
        aNext = null;
        return aCurrent;
    }

    @Override
    public void reset() {
        aIterator.reset();
        aCurrent = null;
        aNext = null;
        aNextComputed = false;
    }

    @Override
    public String current() {
        return aCurrent;
    }
}
