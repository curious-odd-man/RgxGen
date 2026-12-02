# Changelog

## 4.0

### Highlights

* **`^` and `$` anywhere in a pattern** ([#120](https://github.com/curious-odd-man/RgxGen/issues/120)).
  Generated values honour anchors in the middle of a pattern: `(a$|b)c` only generates `bc`, and `(a$|x){1,2}` generates
  `a`, `x`, `xa`, `xx`. `iterateUnique()` and `getUniqueEstimation()` respect anchors as well.
* **Lookahead and lookbehind** ([#63](https://github.com/curious-odd-man/RgxGen/issues/63),
  [#106](https://github.com/curious-odd-man/RgxGen/issues/106), [#107](https://github.com/curious-odd-man/RgxGen/issues/107)).
  Lookarounds are zero-width assertions now. Values are generated ignoring them and verified with
  `java.util.regex.Pattern`, so every value returned matches the pattern.
* **Near miss not matching values.** `generateNotMatching()` now generates a matching value and breaks exactly one part
  of it, e.g. `2024-1-05` or `2024-1x-05` for `\d{4}-\d{2}-\d{2}`, instead of breaking every part (`@m[G].nYq>`).
  The previous behaviour is available as `NotMatchingStrategy.INVERT`.

### Behaviour changes

* Lookarounds never produce characters:
    * `foo(?!bar)` generates `foo`. Before, it generated `foo` followed by random characters.
    * `foo(?=bar)` and `(?<=foo)bar` cannot fully match any string, so they now throw `RgxGenGenerationException`.
      Before 4.0 they generated `foobar`.
* New exception `RgxGenGenerationException`, thrown when no valid value can be found within the configured number of
  attempts, for example when lookarounds contradict each other (`(?=a)b`).
* The parser no longer rejects patterns by looking at the characters next to `^` and `$`. A pattern is rejected with
  `PatternDoesNotMatchAnythingException` exactly when no string can match it:
    * Now accepted: `$^`, `^^`, `(a^|c)`, `a$b?`, `a$(b)?`.
    * Now rejected: `a$\n^b`, `a\n^b`, `a$\nb`. RgxGen has no multiline mode, so these match nothing in Java either.
* `generateNotMatching()`:
    * The default strategy is `NEAR_MISS` (see Highlights), so generated not matching values are different from 3.x even
      with the same seed. Set `NOT_MATCHING_STRATEGY` to `INVERT` to get the 3.x values.
    * Every value is verified against the whole pattern, so a matching value is never returned. If no not matching value
      is
      found within `NOT_MATCHING_MAX_ATTEMPTS` attempts, `RgxGenGenerationException` is thrown. Verification is skipped
      (and `INVERT` is used) when Java cannot compile the pattern, or when `DOT_MATCHES_ONLY` / `WHITESPACE_DEFINITION`
      is set.
    * A pattern that matches every printable string, such as `[^\n]*`, has no printable not matching value and throws
      `RgxGenGenerationException`. 3.x returned a matching value (`""`).
* `getUniqueEstimation()` is an upper bound for patterns with lookarounds.
* `iterateUnique()` stops after `UNIQUE_MAX_CONSECUTIVE_REJECTIONS` values in a row had to be skipped. This can only
  happen for patterns with lookarounds or with anchors in the middle.

### New options

| Option                                                    | Key                                                     | Default     |
|-----------------------------------------------------------|---------------------------------------------------------|-------------|
| `RgxGenOption.NOT_MATCHING_STRATEGY`                      | `generation.not.matching.strategy`                      | `NEAR_MISS` |
| `RgxGenOption.NOT_MATCHING_MAX_ATTEMPTS`                  | `generation.not.matching.max.attempts`                  | 1000        |
| `RgxGenOption.NOT_MATCHING_NEAR_MISS_ATTEMPTS`            | `generation.not.matching.near.miss.attempts`            | 100         |
| `RgxGenOption.NOT_MATCHING_LOOKAROUND_VIOLATION_ATTEMPTS` | `generation.not.matching.lookaround.violation.attempts` | 10          |
| `RgxGenOption.NOT_MATCHING_CHOICE_ATTEMPTS`               | `generation.not.matching.choice.attempts`               | 100         |
| `RgxGenOption.LOOKAROUND_MAX_ATTEMPTS`                    | `generation.lookaround.max.attempts`                    | 1000        |
| `RgxGenOption.ANCHOR_MAX_RESTARTS`                        | `generation.anchor.max.restarts`                        | 100         |
| `RgxGenOption.UNIQUE_MAX_CONSECUTIVE_REJECTIONS`          | `generation.unique.max.rejections`                      | 10000       |

The attempts of `generateNotMatching()` are made in phases, all counted against `NOT_MATCHING_MAX_ATTEMPTS`: values
violating only a lookaround, then near misses, then `INVERT`.

### Breaking API changes (custom extensions only)

These affect only code that implements RgxGen's extension interfaces, i.e. a custom `NodeCreator` passed to
`RgxGenBuilder.withNodeCreator(...)`, a custom `NodeVisitor` passed to `RgxGen.visit(...)`, or a custom
`NodeTreeBuilder`.

* Removed `nodes.NotSymbol`, `NodeCreator.notSymbol(Node)` and `NodeVisitor.visit(NotSymbol)`. Negative lookarounds
  are represented by the new `nodes.Lookaround` node, like positive ones. Remove your `notSymbol` / `visit(NotSymbol)`
  implementations.
* New abstract methods to implement:
    * `NodeVisitor.visit(Lookaround)`
    * `NodeCreator.lookaround(String pattern, GroupType type, Node body)`. The default implementation is
      `new Lookaround(pattern, type, body)`.
    * `NodeTreeBuilder.containsAnchors()` and `containsLookarounds()`. Returning `true` is always safe, only slower.
* Removed `iterators.NegativeStringIterator`, `iterators.suppliers.NegativeIteratorSupplier` and
  `iterators.suppliers.ArrayIteratorSupplier`.
* `GenerationVisitor` subclasses that override `visit(SymbolSet)` or `visit(FinalSymbol)` must call
  `advanceState(node)` before emitting characters. Otherwise anchors are not honoured for that subclass.

### Bug fixes

* `generateNotMatching()` hung on patterns with a choice that matches every character, such as `(\s|\S)` (e.g. an
  HTML tags pattern). Such a choice is now regenerated at most `NOT_MATCHING_CHOICE_ATTEMPTS` times. It was also slow on
  choices inside repetitions, because their pattern was compiled for every
  repetition.
* Not matching values (`INVERT`, the only strategy before 4.0) ignored all configuration options, e.g.
  `CASE_INSENSITIVE`, `INFINITE_PATTERN_REPETITION` and `GENERATION_MINIMUM_REPETITION`. With `CASE_INSENSITIVE`,
  `INVERT` values therefore differ from 3.x for the same seed.
* Unique iteration of zero repetitions also returned one repetition: `ab{0}` iterated `a` and `ab`.
* Unique iteration of `^` threw `IndexOutOfBoundsException`, and `^$` produced no value.

### Known issues

Regression tests exist, disabled, for these open issues:

* [#90](https://github.com/curious-odd-man/RgxGen/issues/90): a reversed character range (`[z-a]`) is not rejected
  while parsing, and nested character classes (`[a-[:]]`) are not supported.
* [#70](https://github.com/curious-odd-man/RgxGen/issues/70): chained quantifiers (`a+++`) are accepted, and generation
  can run out of memory.
