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

import com.github.curiousoddman.rgxgen.model.GroupType;
import com.github.curiousoddman.rgxgen.nodes.type.SingleChildNode;
import com.github.curiousoddman.rgxgen.visitors.NodeVisitor;

/**
 * Lookahead or lookbehind: {@code (?=...)}, {@code (?!...)}, {@code (?<=...)}, {@code (?<!...)}.
 * <p>
 * A lookaround is a zero-width assertion: it never produces characters by itself. It only restricts which values
 * are valid around it. Generators therefore treat it as an empty string, and values are verified against the
 * pattern afterwards.
 */
public class Lookaround extends Node implements SingleChildNode {
    private final GroupType aType;
    private final Node aNode;

    /**
     * @param pattern the lookaround text including its parentheses, e.g. {@code (?!BG)}
     * @param type    one of the four lookaround group types
     * @param node    the body of the lookaround
     */
    public Lookaround(String pattern, GroupType type, Node node) {
        super(pattern);
        if (!type.isLookaround()) {
            throw new IllegalArgumentException("Not a lookaround group type: " + type);
        }
        aType = type;
        aNode = node;
    }

    public GroupType getType() {
        return aType;
    }

    public boolean isAhead() {
        return aType == GroupType.POSITIVE_LOOKAHEAD || aType == GroupType.NEGATIVE_LOOKAHEAD;
    }

    public boolean isNegative() {
        return aType.isNegative();
    }

    @Override
    public Node getNode() {
        return aNode;
    }

    @Override
    public void visit(NodeVisitor visitor) {
        visitor.visit(this);
    }

    @Override
    public String toString() {
        return "Lookaround[" + aType + "]`" + getPattern() + '`';
    }
}
