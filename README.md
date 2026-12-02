# Regex: generate matching and non-matching strings

This is a java library that, given a regex pattern, allows to:

1. Generate matching strings
1. Iterate through unique matching strings
1. Generate not matching strings

# Table of contents

[Status](https://github.com/curious-odd-man/RgxGen#status) <br>
[Try it now](https://github.com/curious-odd-man/RgxGen#try-it-now) <br>
[Usage](https://github.com/curious-odd-man/RgxGen#usage) <br>
[Supported Syntax](https://github.com/curious-odd-man/RgxGen#supported-syntax) <br>
[Configuration](https://github.com/curious-odd-man/RgxGen#configuration) <br>
[Limitations](https://github.com/curious-odd-man/RgxGen#limitations) <br>
[Other similar libraries](https://github.com/curious-odd-man/RgxGen#other-tools-to-generate-values-by-regex-and-why-this-might-be-better) <br>
[Support](https://github.com/curious-odd-man/RgxGen#support)

## Status

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg?style=plastic)](https://opensource.org/licenses/Apache-2.0)
![Maven Central Version](https://img.shields.io/maven-central/v/com.github.curious-odd-man/rgxgen?style=plastic)
[![javadoc](https://javadoc.io/badge2/com.github.curious-odd-man/rgxgen/javadoc.svg?style=plastic)](https://javadoc.io/doc/com.github.curious-odd-man/rgxgen)

Build status:

|                                                                                                   Latest Release                                                                                                    |                                                                                                 Latest snapshot                                                                                                  |
|:-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------:|:----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------:|
| [![CodeQL](https://github.com/curious-odd-man/RgxGen/actions/workflows/codeql-analysis.yml/badge.svg?branch=master&style=plastic)](https://github.com/curious-odd-man/RgxGen/actions/workflows/codeql-analysis.yml) | [![CodeQL](https://github.com/curious-odd-man/RgxGen/actions/workflows/codeql-analysis.yml/badge.svg?branch=dev&style=plastic)](https://github.com/curious-odd-man/RgxGen/actions/workflows/codeql-analysis.yml) |
|                                       [![codecov](https://codecov.io/gh/curious-odd-man/RgxGen/branch/master/graph/badge.svg)](https://codecov.io/gh/curious-odd-man/RgxGen)                                        |                                       [![codecov](https://codecov.io/gh/curious-odd-man/RgxGen/branch/dev/graph/badge.svg)](https://codecov.io/gh/curious-odd-man/RgxGen)                                        |

## Try it now!!!

Follow the link to Online IDE with created project: [JDoodle](https://www.jdoodle.com/ia/X63).
Enter your pattern and see the results.

## Usage

### Maven dependency

#### The Latest RELEASE:

[mvnrepository.com](https://mvnrepository.com/artifact/com.github.curious-odd-man/rgxgen)

```xml

<dependency>
    <groupId>com.github.curious-odd-man</groupId>
    <artifactId>rgxgen</artifactId>
    <version>3.1</version>
</dependency>
```

---

### Code:

Note - RgxGen is not thread safe - there were reports on errors -
see [#91](https://github.com/curious-odd-man/RgxGen/issues/91).

```java
public class Main {
    public static void main(String[] args) {
        RgxGen               rgxGen        = RgxGen.parse("[^0-9]*[12]?[0-9]{1,2}[^0-9]*");       // Create generator
        String               s             = rgxGen.generate();                                        // Generate new random value
        Optional<BigInteger> estimation    = rgxGen.getUniqueEstimation();      // The estimation (not accurate, see Limitations) how much unique values can be generated with that pattern.
        StringIterator       uniqueStrings = rgxGen.iterateUnique();               // Iterate over unique values (not accurate, see Limitations)
        String               notMatching   = rgxGen.generateNotMatching();                   // Generate not matching string
    }
}
```

```java
public class Main {
    public static void main(String[] args) {
        RgxGen rgxGen      = RgxGen.parse("[^0-9]*[12]?[0-9]{1,2}[^0-9]*");       // Create generator
        Random rnd         = new Random(1234);
        String s           = rgxGen.generate(rnd);                                     // Generate first value
        String s1          = rgxGen.generate(rnd);                                    // Generate second value
        String s2          = rgxGen.generate(rnd);                                    // Generate third value
        String notMatching = rgxGen.generateNotMatching(rnd);                // Generate not matching string
        // On each launch s, s1 and s2 will be the same
    }
}
```

## Supported syntax

<details>
<summary><b>Supported syntax</b></summary>

|                  Pattern | Description                                                                                                                  |
|-------------------------:|------------------------------------------------------------------------------------------------------------------------------|
|                      `.` | Any symbol. See below details - `Dot pattern generated symbols` section.                                                     |
|                      `?` | One or zero occurrences                                                                                                      |
|                      `+` | One or more occurrences                                                                                                      |
|                      `*` | Zero or more occurrences                                                                                                     |
|                     `\r` | Carriage return `CR` character                                                                                               |
|                     `\t` | Tab `	` character                                                                                                            |
|                     `\n` | Line feed `LF` character.                                                                                                    |
|                     `\d` | A digit. Equivalent to `[0-9]`                                                                                               |
|                     `\D` | Not a digit. Equivalent to `[^0-9]`                                                                                          |
|                     `\s` | Configurable. By default: Space or Tab. See `WHITESPACE_DEFINITION` property.                                                |
|                     `\S` | Anything, but Carriage Return, Space, Tab, Newline, Vertical Tab, Form Feed                                                  |
|                     `\w` | Any word character. Equivalent to `[a-zA-Z0-9_]`                                                                             |
|                     `\W` | Anything but a word character. Equivalent to `[^a-zA-Z0-9_]`                                                                 |
|                     `\i` | Places same value as capture group with index `i`. `i` is any integer number.                                                |
|            `\Q` and `\E` | Any characters between `\Q` and `\E`, including metacharacters, will be treated as literals.                                 |
|            `\b` and `\B` | These characters are ignored. No validation is performed!                                                                    |
|    `\xXX` and `\x{XXXX}` | Hexadecimal value of unicode characters 2 or 4 hexadecimal digits                                                            |
|                 `\uXXXX` | Hexadecimal value of unicode characters 4 hexadecimal digits                                                                 |
|                `\p{...}` | Any character in class. See details below before use.                                                                        |
|                `\P{...}` | Any character not in class. See details below before use.                                                                    |
|        `{a}` and `{a,b}` | Repeat a; or min a max b times. Use {n,} to repeat at least n times.                                                         |
|                  `[...]` | Single character from ones that are inside brackets. `[a-zA-Z]` (dash) also supported                                        |
|                 `[^...]` | Single character except the ones in brackets. `[^a]` - any symbol except 'a'                                                 |
|                  `(...)` | To group multiple characters for the repetitions                                                                             |
|           `(?<name>...)` | Named group                                                                                                                  |
|              `^` and `$` | Start and end of input. Supported anywhere in the pattern, e.g. `(a$\|b)c` only generates `bc`. See `Anchors` section.       |
| `(?=...)` and `(?<=...)` | Positive lookahead and lookbehind. Zero-width: generated values are verified. Please see `Lookahead and Lookbehind` section. |
| `(?!...)` and `(?<!...)` | Negative lookahead and lookbehind. Zero-width: generated values are verified. Please see `Lookahead and Lookbehind` section. |
|  <code>(a&#124;b)</code> | Alternatives                                                                                                                 |
|                       \\ | Escape character (use \\\\ (double backslash) to generate single \ character)                                                |

RgxGen treats any other characters as literals - those are generated as is.

</details>

## Configuration

RgxGen can be configured per instance.

Please refer to the following enum for all available
properties: [
`com.github.curiousoddman.rgxgen.config.RgxGenOption`](src/main/java/com/github/curiousoddman/rgxgen/config/RgxGenOption.java).

### Create and Use Configuration Properties

Use `new RgxGenProperties()` to create properties object.

<details>
<summary><b>Code example</b></summary>

```java
public class Main {
    public static void main(String[] args) {
        // Create properties object (RgxGenProperties extends java.util.Properties)
        RgxGenProperties properties = new RgxGenProperties();
        // Set value "20" for INFINITE_PATTERN_REPETITION option in properties
        RgxGenOption.INFINITE_PATTERN_REPETITION.setInProperties(properties, 20);
        // ... now properties can be passed to RgxGen
        RgxGen rgxGen_3 = RgxGen.parse(properties, "my-cool-pattern");
    }
}
```

</details>

## Limitations

### Dot pattern generated symbols

In regex dot `.` means any symbol.

By default, this would generate any value in a range defined in `ASCII_SYMBOL_RANGE`
here [
`com.github.curiousoddman.rgxgen.parsing.dflt.ConstantsProvider.java`](src/main/java/com/github/curiousoddman/rgxgen/parsing/dflt/ConstantsProvider.java)
i.e.: any character starting from `space` to `~`.

You can modify range of allowed values using `DOT_MATCHES_ONLY` configuration property.

For example:

```java
public class Main {
    public static void main(String[] args) {
        RgxGenProperties properties = new RgxGenProperties();
        RgxGenOption.DOT_MATCHES_ONLY.setInProperties(properties, RgxGenCharsDefinition.of("abc"));
        RgxGen rgxGen         = RgxGen.parse(properties, ".");
        String generatedValue = rgxGen.generate();      // Will produce either "a" or "b" or "c".
    }
}
```

### Lookahead and Lookbehind

Lookarounds (`(?=...)`, `(?!...)`, `(?<=...)`, `(?<!...)`) are zero-width assertions: they never produce characters by
themselves, they only restrict which values are valid. RgxGen generates a candidate value ignoring lookarounds and
verifies it with `java.util.regex.Pattern`; if it does not match, another candidate is generated.

```java
RgxGen rgxGen = RgxGen.parse("^(?!BG|GB)[A-Z]{2}[0-9]{6}$");
String s = rgxGen.generate();       // e.g. "MP236565", never "BG123456"
```

Things to keep in mind:

- Very restrictive lookarounds need many attempts. The number of attempts is limited by
  `RgxGenOption.LOOKAROUND_MAX_ATTEMPTS` (default 1000). When the limit is reached, `RgxGenGenerationException` is
  thrown.
- A pattern that cannot match anything throws `RgxGenGenerationException` as well. Note that a positive lookahead at the
  very end - `foo(?=bar)` - or a positive lookbehind at the very start - `(?<=foo)bar` - can never fully match any
  string. (Before version 4.0 such patterns generated `foobar`.)
- `iterateUnique()` skips values that do not satisfy the lookarounds. When more than
  `RgxGenOption.UNIQUE_MAX_CONSECUTIVE_REJECTIONS` (default 10000) values in a row are skipped, the iteration stops.
- `getUniqueEstimation()` is an upper bound for patterns with lookarounds.
- `generateNotMatching()` first tries values that satisfy everything but a lookaround:
  `RgxGenOption.NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS` (default 10) of the `NOT_MATCHING_MAX_ATTEMPTS` attempts.
- Verification uses Java's regex semantics. With a custom `WHITESPACE_DEFINITION` that includes characters that are not
  matched by Java's `\s`, values might be rejected.

### Not matching values

`generateNotMatching()` supports two strategies, chosen with `RgxGenOption.NOT_MATCHING_STRATEGY`:

| Strategy              | How a not matching value is built                               | Example for `\d{4}-\d{2}-\d{2}` |
|-----------------------|-----------------------------------------------------------------|---------------------------------|
| `NEAR_MISS` (default) | Generate a matching value, then break exactly one part of it    | `2024-1-05`, `2024-1x-05`       |
| `INVERT`              | Break every part of the pattern (the only behaviour before 4.0) | `@m[G].nYq>`                    |

`INVERT` regenerates an alternative (`a|b`) whose value still matches it, up to
`RgxGenOption.NOT_MATCHING_CHOICE_ATTEMPTS` (default 100) times. Alternatives that match everything, such as `(\s|\S)`,
are kept as they are, and the other parts of the pattern have to be broken.

`NEAR_MISS` breaks one of: a character class (one character outside the class, or the character removed), a literal or
back reference (one character replaced, removed or inserted), a repetition (one repetition too few or too many), an
anchor
(a character before `^` or after `$`), or a negative lookaround (text the lookaround forbids). The values look like the
matching ones, which makes them useful to test validators. When no near miss is found within
`RgxGenOption.NOT_MATCHING_NEAR_MISS_ATTEMPTS` (default 100) attempts, `INVERT` is used for the remaining attempts.

```java
RgxGenProperties properties = new RgxGenProperties();
RgxGenOption.NOT_MATCHING_STRATEGY.setInProperties(properties, NotMatchingStrategy.INVERT);   // the pre-4.0 behaviour
RgxGen rgxGen = RgxGen.parse(properties, "\\d{4}-\\d{2}-\\d{2}");
```

Every value is verified with `java.util.regex.Pattern` against the whole pattern; if it still matches, another value is
generated. The number of attempts is limited by `RgxGenOption.NOT_MATCHING_MAX_ATTEMPTS` (default 1000), after which
`RgxGenGenerationException` is thrown. The near miss and lookaround attempts above count against this limit.

- "Not matching" means the whole value does not match (`Matcher.matches()`). The value may still *contain* a match:
  for example, for `\d+` the value `x1` is a valid not matching value.
- Verification is skipped when Java cannot compile the pattern, or when `DOT_MATCHES_ONLY` or `WHITESPACE_DEFINITION`
  is set, because then Java's verdict can differ from RgxGen's. Then `INVERT` is used, without verification. Patterns
  with lookarounds are always verified.
- A pattern that matches every printable string, such as `[^\n]*`, has no printable not matching value:
  `RgxGenGenerationException` is thrown.

### Estimation

`rgxGen.getUniqueEstimation()` - might not be accurate, because it does not count actual unique values, but only counts
different states of each building block of the expression.
For example: `"(a{0,2}|b{0,2})"`  will be estimated as 6, though actual number of unique values is 5.
That is because left and right alternative can produce same value.
At the same time `"(|(a{1,2}|b{1,2}))"` will be correctly estimated to 5, though it will generate same values.

### Uniqueness

For the similar reasons as with estimations - requested unique values iterator can contain duplicates.

### Infinite patterns

By design `a+`, `a*` and `a{n,}` patterns in regex imply infinite number of characters should be matched.
When generating data, that would mean values of infinite length might be generated.
It is highly doubtful anyone would require a string of infinite length, thus I've artificially limited repetitions in
such patterns to 100 symbols, when generating random values.
This value can be changed - please refer to [configuration](https://github.com/curious-odd-man/RgxGen#configuration)
section.

On the contrast, when generating **unique values** - the number of maximum repetitions is Integer.MAX_VALUE.

Use `a{n,m}` if you require some specific number of repetitions.
It is suggested to avoid using such infinite patterns to generate data based on regex.

### Not matching values generation

With the `INVERT` strategy, the general rule is - I am trying to generate not matching strings of same length as would
be matching strings, though it is not always possible.
For example pattern `.` - any symbol - would yield empty string as not matching string.
Another example `a{0,2}` - for this pattern not matching string would be an empty string, but I would only generate
the resulting strings of 1 or 2 symbols long.
I chose these approaches because they are predictable and, probably, desirable for users.

#### Which values are used in non-matching generation

Whenever non-matching result is requested, with either `RgxGen.parse(".").generateNotMatching()` method or with pattern,
like `"[^a-z]"` - there is a choice in generator which are characters that do not match mentioned characters.
For example - for `"[^a-z]"` - any unicode character except the ones in a range `a-z` would be ok. Though that would
include non-printable, all kinds of blank characters and all the different wierd unicode characters. I see that as
not an expected behavior. Thus, I have defined 2 different universe ranges of characters that are used - one for
the ASCII only characters and another - for unicode characters.

These ranges are defined here:

- ASCII: `ASCII_SYMBOL_RANGE` constant
  in [
  `com.github.curiousoddman.rgxgen.parsing.dflt.ConstantsProvider.java`](src/main/java/com/github/curiousoddman/rgxgen/parsing/dflt/ConstantsProvider.java)
- Unicode: `UNICODE_SYMBOL_RANGE` constant
  in [
  `com.github.curiousoddman.rgxgen.parsing.dflt.ConstantsProvider.java`](src/main/java/com/github/curiousoddman/rgxgen/parsing/dflt/ConstantsProvider.java)

`UNICODE_SYMBOL_RANGE` is currently used ONLY when Character Classes are used `\p{}` ir `\P{}` patterns.
By default `ASCII_SYMBOL_RANGE` is used.

To generate not matching characters I take one of the aforementioned constant ranges and subtract characters provided in
pattern - resulting range is the one that is used for non-matching generation.
For example for pattern `"[^a-z]"` `ASCII_SYMBOL_RANGE` will be used as a universe.
The result then will be `ASCII_SYMBOL_RANGE` except `A-z` = `space - @` union `{ - ~`

### Unicode Categories

Be warned - unicode categories might provide unexpectedly wrong result depending on Java version used:
[#99](https://github.com/curious-odd-man/RgxGen/issues/99). To be absolutely sure that on your java version patterns are
generated correctly I suggest running RgxGen tests with your java version.

To create categories I've used Java (corretto-17.0.10) `Pattern.compile()` to split characters into categories.
Unfortunately there were several character categories that are not supported by Java `Pattern.compile()` as a result
these are not currently supported.

For complete list of characters per category please refer to [this](data/categories) directory.
Each file represents one category. Each line in a file describes one symbol from the category.

Supported keys for categories can be found
in [
`com.github.curiousoddman.rgxgen.model.UnicodeCategory`](src/main/java/com/github/curiousoddman/rgxgen/model/UnicodeCategory.java)

### Anchors: Dollar (`$` - end of input) and Caret (`^` - start of input)

`^` and `$` are supported anywhere in the pattern. RgxGen analyses the pattern and only chooses alternatives and
repetition counts that can produce a matching value. For example:

| Pattern        | Generated values     |
|----------------|----------------------|
| `(a$\|b)c`     | `bc`                 |
| `c(^a\|b)`     | `cb`                 |
| `(a$\|x){1,2}` | `a`, `x`, `xa`, `xx` |
| `(^a)+`        | `a`                  |

- A pattern where anchors can never be satisfied, such as `a$b` or `x(a$|^b)c`, throws
  `PatternDoesNotMatchAnythingException` when parsed.
- There is no multiline mode: `^` is the start of the input and `$` is the end of the input (or the position before a
  final line terminator, as in Java). `a$\n^b` matches nothing.
- `$` is generated as the end of the value. A line terminator after `$` is only generated when the pattern contains
  it, e.g. `a$\n` generates `a\n`.
- Rarely, a choice turns out to break the anchors only later, e.g. in `(\n?)$\1` choosing `\n` breaks `$` only when
  the back reference repeats it. Then generation restarts, up to `RgxGenOption.ANCHOR_MAX_RESTARTS` (default 100)
  times, after which `RgxGenGenerationException` is thrown.

## Other tools to generate values by regex and why this might be better

There are 2 more libraries available to achieve same goal:

1. https://github.com/mifmif/Generex
1. http://code.google.com/p/xeger

Though I found they have the following issues:

1. All of them build graph which can easily produce OOM exception. For example pattern `a{60000}`,
   or [IPV6 regex pattern](https://stackoverflow.com/questions/53497/regular-expression-that-matches-valid-ipv6-addresses).
1. Alternatives - only 2 alternatives gives equal probability of each alternative to appear in generated values. For
   example: `(a|b)` the probability of a and b is equal. For `(a|b|c)` it would be expected to have a or b or c with
   probability 33.(3)% each. Though really the probabilities are a=50%, and b=25% and c=25% each. For longer
   alternatives you might never get the last alternative.
1. They are quite slow
1. Lightweight. This library does not have any dependencies.

## Support

I plan to support this library, so you're welcome to open issues or reach me by e-mail in case of any questions.
Any suggestions, feature requests or bug reports are welcome!

Please vote up my answer on [StackOverflow](https://stackoverflow.com/a/58813696/4174003) to help others find this
library.
