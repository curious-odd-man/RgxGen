package com.github.curiousoddman.rgxgen.visitors;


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
import com.github.curiousoddman.rgxgen.nodes.Repeat;

/**
 * Receives where in the generated value each node's output is. Generation only appends, so recorded positions stay valid.
 */
interface GenerationRecorder {
    /**
     * A leaf (character class, literal, back reference) produced {@code value[start, end)}.
     */
    void leaf(Node node, int start, int end);

    /**
     * A repetition produced {@code bounds.length - 1} iterations; iteration {@code i} is {@code value[bounds[i], bounds[i + 1])}.
     */
    void repeat(Repeat node, int[] bounds);

    /**
     * A zero-width node (anchor, lookaround) is at position {@code at}.
     */
    void position(Node node, int at);
}
