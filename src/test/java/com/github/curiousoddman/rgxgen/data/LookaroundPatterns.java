package com.github.curiousoddman.rgxgen.data;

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
 * Patterns with lookarounds. All of them can match something with {@link java.util.regex.Matcher#matches()}.
 */
public enum LookaroundPatterns {
    NEGATIVE_LOOKAHEAD_SINGLE_CHAR("(?!B)[AB]"),
    NEGATIVE_LOOKBEHIND_SINGLE_CHAR("[AB](?<!A)"),
    NEGATIVE_LOOKAHEAD_PAIR("(?!BG)[A-Z]{2}"),
    NEGATIVE_LOOKAHEAD_AT_END("foo(?!bar)"),
    NEGATIVE_LOOKBEHIND_AT_START("(?<!not)fof"),
    POSITIVE_LOOKAHEAD_SET("(?=\\d)\\w"),
    POSITIVE_LOOKAHEAD_INTERIOR("a(?=b)\\w"),
    POSITIVE_LOOKBEHIND_INTERIOR("\\w(?<=c)d"),
    PASSWORD_ONE_RULE("(?=.*\\d)[a-z0-9]{8}"),
    PASSWORD_THREE_RULES("(?=.*\\d)(?=.*[A-Z])(?=.*[a-z])[A-Za-z0-9]{8}"),
    ISSUE_63("^((?!(BG|GB|KN|NK|NT|TN|ZZ)|(D|F|I|Q|U|V)[A-Z]|[A-Z](D|F|I|O|Q|U|V))[A-Z]{2})[0-9]{6}[A-D]?$");

    private final String pattern;

    LookaroundPatterns(String pattern) {
        this.pattern = pattern;
    }

    public String getPattern() {
        return pattern;
    }

    /**
     * Patterns that no string can fully match: generation must fail with an exception.
     */
    public enum Unsatisfiable {
        POSITIVE_LOOKAHEAD_AT_END("foo(?=bar)"),
        POSITIVE_LOOKBEHIND_AT_START("(?<=foo)bar"),
        CONTRADICTION("(?=a)b");

        private final String pattern;

        Unsatisfiable(String pattern) {
            this.pattern = pattern;
        }

        public String getPattern() {
            return pattern;
        }
    }
}
