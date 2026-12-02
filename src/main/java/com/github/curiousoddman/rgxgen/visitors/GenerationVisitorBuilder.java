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

import com.github.curiousoddman.rgxgen.analysis.AnchorAnalysis;
import com.github.curiousoddman.rgxgen.config.RgxGenOption;
import com.github.curiousoddman.rgxgen.config.RgxGenProperties;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.random.RandomGenerator;

public class GenerationVisitorBuilder {
    private final boolean aGenerateMatching;

    private RandomGenerator aRandom;
    private Map<Integer, String> aGroupsValues;
    private RgxGenProperties aProperties;
    private AnchorAnalysis aAnchorAnalysis;
    private GenerationRecorder aRecorder;


    public GenerationVisitorBuilder(boolean generateMatching) {
        aGenerateMatching = generateMatching;
    }

    public GenerationVisitorBuilder withRandom(RandomGenerator random) {
        aRandom = random;
        return this;
    }

    public GenerationVisitor get() {
        if (aRandom == null) {
            aRandom = new Random();
        }

        if (aGroupsValues == null) {
            aGroupsValues = new HashMap<>();
        }

        if (aGenerateMatching) {
            GenerationVisitor visitor;
            if (RgxGenOption.CASE_INSENSITIVE.getFromPropertiesOrDefault(aProperties)) {
                visitor = new GenerationVisitorCaseInsensitive(aRandom, aGroupsValues, aProperties);
            } else {
                visitor = new GenerationVisitor(aRandom, aGroupsValues, aProperties);
            }
            visitor.setAnchorAnalysis(aAnchorAnalysis);
            visitor.setRecorder(aRecorder);
            return visitor;
        } else {
            if (RgxGenOption.CASE_INSENSITIVE.getFromPropertiesOrDefault(aProperties)) {
                return new NotMatchingCaseInsensitiveGenerationVisitor(aRandom, aGroupsValues, aProperties);
            } else {
                return new NotMatchingGenerationVisitor(aRandom, aGroupsValues, aProperties);
            }
        }
    }

    /**
     * Anchor analysis (in {@link AnchorAnalysis.Mode#GENERATION} mode) used to honour {@code ^} and {@code $}.
     * Only used for matching values.
     */
    public GenerationVisitorBuilder withAnchorAnalysis(AnchorAnalysis anchorAnalysis) {
        aAnchorAnalysis = anchorAnalysis;
        return this;
    }

    /**
     * Receives where each node's output is in the generated value. Only used for matching values.
     */
    GenerationVisitorBuilder withRecorder(GenerationRecorder recorder) {
        aRecorder = recorder;
        return this;
    }

    public GenerationVisitorBuilder withProperties(RgxGenProperties properties) {
        aProperties = properties;
        return this;
    }
}
