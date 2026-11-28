package com.github.curiousoddman.rgxgen.nodes;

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

import com.github.curiousoddman.rgxgen.nodes.type.SingleChildNode;
import com.github.curiousoddman.rgxgen.visitors.NodeVisitor;

/**
 * @deprecated Used to represent negative lookarounds, which were wrongly generated as non-matching text.
 * Since 3.2 lookarounds are represented by the zero-width {@link Lookaround} node.
 */
@Deprecated(since = "3.2", forRemoval = true)       // TODO
public class NotSymbol extends Node implements SingleChildNode {
    private final Node aNode;

    public NotSymbol(String pattern, Node node) {
        super(pattern);
        aNode = node;
    }

    @Override
    public void visit(NodeVisitor visitor) {
        visitor.visit(this);
    }

    @Override
    public Node getNode() {
        return aNode;
    }

    @Override
    public String toString() {
        return "NotSymbol{}`" + getPattern() + '`';
    }
}
