package com.github.curiousoddman.rgxgen.config;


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
 * How {@link com.github.curiousoddman.rgxgen.RgxGen#generateNotMatching()} builds not matching values.
 *
 * @see RgxGenOption#NOT_MATCHING_STRATEGY
 */
public enum NotMatchingStrategy {
    /**
     * Generate a matching value and break exactly one part of it: one character outside its character class, a changed
     * literal, one repetition too few or too many, text before {@code ^} or after {@code $}, or text that a negative
     * lookaround forbids. Values look like the matching ones, e.g. {@code 256.1.1.1} or {@code 2024-1-05}, which makes them
     * useful to test validators.
     */
    NEAR_MISS,
    /**
     * Break every part of the pattern: each literal, character class and repetition is replaced by something that does
     * not match it. Values have little in common with the matching ones. This was the only strategy before 4.0.
     */
    INVERT
}
