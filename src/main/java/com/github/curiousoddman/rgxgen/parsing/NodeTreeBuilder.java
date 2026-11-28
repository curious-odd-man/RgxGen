package com.github.curiousoddman.rgxgen.parsing;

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

import com.github.curiousoddman.rgxgen.nodes.Node;

/**
 * Interface for the parser/nodes builder.
 */
public interface NodeTreeBuilder {

    /**
     * @return Root node for the parsed pattern
     */
    Node get();

    /**
     * Whether the parsed pattern contains lookarounds ({@code (?=...)}, {@code (?!...)}, {@code (?<=...)}, {@code (?<!...)}).
     * Patterns with lookarounds are verified after generation.
     * The default is {@code true}, which is always safe (only slower).
     *
     * @return true, if the pattern contains at least one lookaround
     */
    default boolean containsLookarounds() {
        return true;
    }

    /**
     * Whether the parsed pattern contains {@code ^} or {@code $} anchors.
     * Patterns with anchors are analysed so that generated values honour them.
     * The default is {@code true}, which is always safe (only slower).
     *
     * @return true, if the pattern contains at least one anchor
     */
    default boolean containsAnchors() {
        return true;
    }
}
