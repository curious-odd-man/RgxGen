package com.github.curiousoddman.rgxgen;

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
 * Thrown when RgxGen cannot produce a value that satisfies the pattern, for example when lookarounds
 * ({@code (?=...)}, {@code (?!...)}, {@code (?<=...)}, {@code (?<!...)}) are too restrictive or contradictory.
 */
public class RgxGenGenerationException extends RuntimeException {
    public RgxGenGenerationException(String message) {
        super(message);
    }
}
