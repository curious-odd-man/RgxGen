# RgxGen: implementation plan for #63 (lookarounds) and #120 (anchors)

Companion to `RgxGen-issues-120-and-63.md`. That document explains *why*; this one is *what to change, in which order,
in which files, and how to know it is done*.

---

## 0. Ground rules

These apply to every PR below.

1. **Soundness first.** A change may make RgxGen generate *fewer* distinct values. It must never make it generate an
   invalid one. Wherever a check is cheap, the final word belongs to `java.util.regex`.
2. **Zero behaviour change for patterns without assertions.** `GenerationConsistencyTests` and the 100 seeded golden
   files in `testdata/casesensitive` and `testdata/caseinsensitive` must pass **unchanged**. In practice:
    * the new machinery only switches on when the pattern contains an `AnchorNode` or a lookaround;
    * guided choices consume `Random` exactly like today whenever the first draw is feasible (
      see [§3.3](#33-pr-a3--guided-generationvisitor--closes-120)).
3. **No breaking public API.** `NodeVisitor`, `NodeCreator` and `RgxGen.visit(NodeVisitor)` are public, so new methods
   on them are `default` methods. `NotSymbol` and `NodeCreator.notSymbol` are deprecated, not removed, until 4.0.
4. **Small, reviewable PRs.** Each one leaves `dev` green. Tests that a later PR will fix are added as
   `@Disabled("fixed in PR …")` and enabled by that PR.

---

## 1. Overview

```mermaid
flowchart LR
    P0["PR0<br/>test oracle +<br/>test-data fixes"]
    L1["PR L1<br/>zero-width<br/>lookarounds (T0)"]
    L2["PR L2<br/>verify & retry (T1)<br/>closes #63"]
    A1["PR A1<br/>Transfer algebra"]
    A2["PR A2<br/>AnchorAnalysis +<br/>matches-nothing check"]
    A3["PR A3<br/>guided generation<br/>closes #120"]
    A4["PR A4<br/>anchor-aware counting"]
    A5["PR A5<br/>unique: pruning + filter"]
    C1["PR C1<br/>cleanup + README"]
    B1["PR B1 (3.3)<br/>contextual unique iterators"]
    L3["PR L3 (3.3)<br/>lookaround folding (T2)"]
    P0 --> L1 --> L2
    P0 --> A1 --> A2 --> A3 --> A4
    A3 --> A5
    L2 --> A5
    A4 --> C1
    A5 --> C1
    C1 --> B1
    C1 --> L3
```

| PR     | Title                                                               | Size | Release | Depends on |
|--------|---------------------------------------------------------------------|------|---------|------------|
| **P0** | Test oracle, fix wrong test data, regression tests                  | S    | 3.2     | –          |
| **L1** | Lookarounds become zero-width `Lookaround` nodes                    | S–M  | 3.2     | P0         |
| **L2** | Verify-and-retry for patterns with lookarounds → **closes #63**     | S    | 3.2     | L1         |
| **A1** | `Transfer` / `TransferPowers` algebra (pure, unit-tested)           | S    | 3.2     | P0         |
| **A2** | `AnchorAnalysis` visitor, root feasibility check, parser relaxation | M    | 3.2     | A1         |
| **A3** | Guided `GenerationVisitor` → **closes #120**                        | M    | 3.2     | A2         |
| **A4** | Anchor-aware `UniqueValuesCountingVisitor`                          | S–M  | 3.2     | A2         |
| **A5** | `iterateUnique()`: static pruning + `matches()` filter              | M    | 3.2     | A3, L2     |
| **C1** | Remove `GraphOptimizer`, lazy `PathGraph`, README, limitations      | S    | 3.2     | A4, A5     |
| **B1** | Context-aware unique iterators (exact, no filter)                   | L    | 3.3     | C1         |
| **L3** | Static folding of bounded lookarounds (T2)                          | M–L  | 3.3     | C1         |

Sizes are relative: S ≈ an evening or two, M ≈ a few evenings, L ≈ a couple of weekends.

Per decision 1, everything marked 3.2 ships in **one release**. The **lookaround track (L1→L2)** is short and
independent, so merge it first. The **anchor track (A1→A5)** is the larger piece. Release 3.2 once C1 is merged.

---

## 2. PR0: test oracle and test-data fixes

Every later PR is judged by this oracle, so it comes first.

### 2.1 New: `testutil/RegexOracle.java`

```java
public final class RegexOracle {
    /** All strings over `alphabet` with length <= maxLen that Java's matches() accepts. */
    public static Set<String> bruteForce(String pattern, String alphabet, int maxLen);

    /** Generates `n` values with a seeded Random and asserts that each one matches(). */
    public static void assertAllGeneratedMatch(String pattern, int n, long seed);

    /** Unique-iterates up to `limit` values: all match(), no duplicates, and
     *  (if the pattern is finite and small) the set equals bruteForce(...). */
    public static void assertUniqueEqualsTruth(String pattern, String alphabet, int maxLen);
}
```

### 2.2 New: `AssertionsOracleTests.java` (parameterised)

Sources:

* `DollarAndCaretPatterns.Optimizable`, `EdgeCasesPotentialTrouble` and `LookaroundTests.getTestData()`;
* the two issue patterns;
* a new `LookaroundPatterns` catalogue:

  ```
  (?!B)[AB]  [AB](?<!A)  (?=\d)\w  (?!BG)[A-Z]{2}  a(?=b)\w
  (?=.*\d)[a-z0-9]{8}  (?=.*\d)(?=.*[A-Z])(?=.*[a-z])[A-Za-z0-9]{8}
  (?=a)b   ← matches nothing: must throw after L2
  ```

Each case is `@Disabled` with the PR that will enable it.

### 2.3 Fixes

* Correct the four wrong entries in `DollarAndCaretPatterns.Optimizable` (table in §5.1 of the analysis document):
  `DEAD_BRANCH_CARET`, `DEAD_BRANCH_CARET_KEEP_CHOICE`, `LIVE_BRANCHES_REPEAT_CARET`,
  `DEAD_ON_REPEAT_WITHOUT_REPEAT_CARET`.
* Uncomment `LIVEDEAD_REPEAT_CARET` and `LIVEDEAD_REPEAT_DOLLAR`; their values are correct.
* `LookaroundTests`: change `find()` to `matches()`, and `@Disabled("PR L2")`.
* `RegressionTests`: add `issue63()` and `issue120()` (each generates 1,000 values and asserts `matches()`), both
  disabled.
* **Optional:** the `optimizedPattern` column becomes obsolete once the AST is no longer rewritten. Keep it as
  documentation, or delete it in C1.

**Done when:** CI is green, the oracle runs and the disabled tests are listed.

---

## 3. Anchor track (#120)

### 3.1 PR A1: `Transfer` algebra

New package: `com.github.curiousoddman.rgxgen.analysis`.

```java
/** States of the anchor automaton. */
final class AnchorState {
    static final int S0 = 0, M = 1, E0 = 2, E1 = 3;
    static final int ALL = 0b1111;            // masks: bit i = state i
}

/** 4x4 boolean relation, stored in 16 bits: bit (from*4 + to). Immutable value type. */
public final class Transfer {
    public static final Transfer EMPTY, IDENTITY, CHAR, CARET, DOLLAR;

    public Transfer then(Transfer next);      // relational composition

    public Transfer or(Transfer other);       // union

    public int image(int fromState);          // mask of reachable "to" states

    public int imageOfMask(int fromMask);

    public int preImage(int toMask);          // mask of "from" states that can reach toMask

    public boolean isEmpty();
}

/** Powers of a Transfer for Repeat; handles huge or unbounded max via cycle detection. */
public final class TransferPowers {
    TransferPowers(Transfer body);            // computes T^0, T^1, ... until a repeat (prefix + cycle)

    public Transfer power(long k);            // O(1) after construction

    public Transfer unionRange(long min, long max);   // max = -1 means unbounded

    public boolean feasible(long k, int fromState, int needMask);
}
```

**Tests:** an exhaustive property test over all 2¹⁶ transfers for `then`, `or`, `image`, `preImage` against a naive
`boolean[4][4]`. `TransferPowers.power(k)` is checked against naive repeated composition for k ≤ 200 on random
transfers. `unionRange` with `max = Integer.MAX_VALUE` and `-1` must terminate.

### 3.2 PR A2: `AnchorAnalysis` and the matches-nothing check

#### New: `analysis/AnchorAnalysis.java implements NodeVisitor`

* Builds `IdentityHashMap<Node, Transfer>` bottom-up using the table from the analysis document:

  | Node | Transfer |
    |---|---|
  | `FinalSymbol("")` | `IDENTITY` |
  | `FinalSymbol` (non-empty), `SymbolSet` | `CHAR` |
  | `AnchorNode` `^` / `$` | `CARET` / `DOLLAR` |
  | `Sequence` | `then` over the children |
  | `Choice` | `or` over the alternatives |
  | `Repeat` | `TransferPowers.unionRange(min, max)` |
  | `Group` | the child's transfer |
  | `Lookaround` (from L1) | `IDENTITY` |
  | `NotSymbol` (legacy, only reachable with a custom `NodeCreator`) | `IDENTITY.or(CHAR)` |

* Also stores `IdentityHashMap<Repeat, TransferPowers>`.
* **`GroupRef`**: look up the referenced `Group` (map `index → Group` filled while visiting).
    * Only-empty group → `IDENTITY`; never-empty → `CHAR`; otherwise `IDENTITY.or(CHAR)`.
    * "Can be empty" means `T(group)` contains a pair with no char step. Track it with a second, tiny "nullable /
      non-nullable" analysis.
* Static entry point: `static Optional<AnchorAnalysis> analyze(Node root)`. It returns `empty()` when the tree has no
  `AnchorNode`. The cheap way: `DefaultTreeBuilder` sets a flag `containsAnchors` when it creates one; expose it as a
  getter on `NodeTreeBuilder` with a default of `true`, so a custom builder still works.

#### `RgxGen` constructor

```java
node =defaultTreeBuilder.

get();

anchorAnalysis =AnchorAnalysis.

analyze(node);            // Optional
anchorAnalysis.

ifPresent(a ->{
        if(a.

transferOf(node).

image(S0) ==0)
        throw new

PatternDoesNotMatchAnythingException("Anchors make the pattern unmatchable: "+pattern);
});
pathGraph =null;                                         // see C1: built lazily
```

#### Parser relaxation in `DefaultTreeBuilder.verifyStartEndMarkerConsistency`

* **Keep:** `TokenNotQuantifiableException` for `^*` and `$+`. That is a syntax rule, not a semantic one.
* **Remove:** all "after dollar only new line…" and "before caret…" rejections. The analysis decides now.
* `MatchingNothing` patterns (`a$x`, `a^x`, `x(a$|^b)c`) must still throw `PatternDoesNotMatchAnythingException`, now
  from the constructor check. Also add positive tests for `a$b?`, `a$(b)?` and `a$\n?`.

**Done when:** `MatchingNothing` tests pass via the new path, the new positive parse tests pass, and nothing else
changes.

### 3.3 PR A3: guided `GenerationVisitor` → **closes #120**

#### State carried by the visitor

`NodeVisitor` methods return `void`, so the context lives in fields:

```java
protected final AnchorAnalysis aAnalysis;  // null → exactly today's behaviour
protected int aState = S0;                 // current anchor state
protected int aNeed = ALL;                // allowed exit states for the node being visited
```

Pattern used by composites: save `aNeed`, set the child's need, visit, restore.

#### Rules (only when `aAnalysis != null`)

```java
visit(Sequence s):
Node[] c = s.getNodes();
int[] need = new int[c.length];
int cur = aNeed;
    for(i =c.length-1;i >=0;--i){need[i]=cur;cur =

T(c[i]).

preImage(cur); }
        for(i =0;i<c.length; ++i){

withNeed(need[i], () ->c[i].

visit(this));}

visit(Choice ch):
int idx = aRandom.nextInt(n);                              // SAME first draw as today
    if(!

feasible(alt[idx]))idx =

pickAmongFeasible(alts);    // second draw only if needed
    if(idx< 0)throw DeadEnd;
alt[idx].

visit(this);

visit(Repeat r):
int k = <today's formula>;                                 // SAME first draw as today
        if(!

powers(r).

feasible(k, aState, aNeed))k =

pickFeasibleCount(min, max);
    for(i =0;i<k; ++i)

withNeed(powers(r).

power(k-i-1).

preImage(aNeed), ()->r.

getNode().

visit(this));

leaf(FinalSymbol /SymbolSet/AnchorNode):
int out = T(leaf).image(aState) & aNeed;     // the anchor automaton is deterministic → ≤ 1 bit set
    if(out ==0)throw DeadEnd;
aState =Integer.

numberOfTrailingZeros(out);
    ...
emit as
today...

visit(GroupRef g):
String v = aGroupValues.get(idx);           // known at runtime → exact
Transfer t = v.isEmpty() ? IDENTITY : CHAR; // dynamic check of the static over-approximation
    if((t.

image(aState) &aNeed)==0)throw DeadEnd;
```

#### Why the "first draw, then re-draw" rule matters

* **Anchor-free patterns** (the analysis is absent) take the old code path with identical `Random` consumption, so the
  golden files stay byte-identical.
* **Patterns with anchors:** when the first draw is feasible, behaviour matches today's. Otherwise the second draw is
  among feasible options only. The probability of each feasible option works out to `1/n + (n−f)/n · 1/f = 1/f`, which
  is **exactly uniform over the feasible options**.

#### Other changes

* **`pickFeasibleCount(min, max)`** for a large or unbounded `max`: rejection-sample `k` uniformly from `[min, max]`
  against `TransferPowers.feasible`, with up to 64 tries. If that fails, enumerate feasible residues of the prefix/cycle
  structure and pick one. The second step practically never runs.
* **`DeadEnd`** is a private, stackless `RuntimeException`. It can only happen through the `GroupRef`
  over-approximation, or when the `GENERATION_MINIMUM_REPETITION` configuration makes every count infeasible.
  `RgxGen.generate()` catches it and restarts, up to `ANCHOR_MAX_RESTARTS = 100`, an internal constant. After that,
  throw `RgxGenGenerationException` (new, `extends RuntimeException`) with a message that names the likely cause.
* **Subclass contract (decision 6: leaf methods stay public and overridable).** `GenerationVisitorCaseInsensitive`, and
  possibly user subclasses, override `visit(SymbolSet)` and `visit(FinalSymbol)`. These methods stay non-final. The
  anchor-state step goes into one protected helper:

  ```java
  /** Advances the anchor state for a leaf; throws DeadEnd if infeasible. No-op when aAnalysis == null. */
  protected final void advanceState(Node leaf) { ... }
  ```

    * The base `visit(SymbolSet)`, `visit(FinalSymbol)` and `visit(AnchorNode)` call `advanceState(node)` first, then
      emit.
    * `GenerationVisitorCaseInsensitive` keeps its overrides and adds a single `advanceState(node)` call at the top of
      each. Alternatively it calls `super`, but today it does not delegate, so the explicit call is simpler.
    * Javadoc on both methods: *"Overriding implementations must call `advanceState(node)` before emitting, otherwise
      anchors (`^`, `$`) are not honoured."*
    * **Safety net:** a subclass that forgets the call still produces anchor-unaware output, exactly today's behaviour,
      so nothing regresses. In addition, `RgxGen.generate()` asserts at the end that `aState` is consistent with the
      emitted length when the analysis is present (`S0`/`E0` ⇔ empty). This catches a missed call in tests.
    * Add a test with a custom `GenerationVisitor` subclass that calls `advanceState` (it works) and one that doesn't (
      it falls back without crashing).
* **`NotMatchingGenerationVisitor`** extends `GenerationVisitor` but must **not** be guided. `GenerationVisitorBuilder`
  passes `null` analysis for not-matching visitors.
* `GenerationVisitorBuilder.withAnchorAnalysis(AnchorAnalysis)`, called by `RgxGen.generate()`.

**Done when:**

* `issue120()` and all `Optimizable` / `EdgeCasesPotentialTrouble` generation cases pass in `AssertionsOracleTests`,
  with 0 invalid values in 10,000.
* The golden files are unchanged.
* `PerformanceTests` shows no regression on anchor-free patterns.

### 3.4 PR A4: anchor-aware estimation

`UniqueValuesCountingVisitor` gets an alternative implementation that is used **only when an analysis is present** (
anchor-free patterns keep today's quirks and results):

* `CountMatrix`: 4×4 `BigInteger`. Sequence → matrix product; Choice → sum; Repeat → `Σ_{k=min..max} C^k`. An unbounded
  repeat whose body has any non-empty path → `Optional.empty()`, as today.
* Result: `Σ_out C(root)[S0][out]`.
* Duplicates are still over-counted, as already documented.

**Done when:** for every `Optimizable` pattern without duplicate-producing branches, the estimation equals
`bruteForce(...).size()`. Example: `(a$|b)c` → 1, where today it gives 2.

### 3.5 PR A5: `iterateUnique()` with anchors (stage A, pragmatic)

Exact context-aware iteration is B1. This stage makes the output **sound** now.

1. **Static pruning in `UniqueGenerationVisitor`**, when an analysis is present.
    * A forward pass computes `entryMask(node)`, the union of states a node can be entered in starting from `S0` at the
      root.
    * The backward `need(node)` is already computed for A3; take the union across contexts.
    * **Choice:** drop alternatives with `∀s ∈ entry: image(T(alt), s) ∩ need = ∅`.
    * **Repeat:** clamp `[min, max]` to `[minFeasible, maxFeasible]` over all entry states.
    * This removes every globally dead branch, such as `a$` in `(a$|b)c`, and `c(b|^a)` → `cb`.
2. **Safety-net filter.** Wrap the root iterator in a new
   `iterators/FilteringStringIterator(inner, Pattern, maxConsecutiveRejections)`:
    * prefetching `hasNext()`;
    * `next()` returns only values for which `matches()` is true;
    * `reset()` delegates.
      This handles the context-dependent cases (`DEAD_ON_REPEAT_*`). L2 reuses the same class.
3. **Starvation guard.** A new option `UNIQUE_MAX_CONSECUTIVE_REJECTIONS` ("generation.unique.max.rejections", default
   10,000). When it is reached, `hasNext()` returns `false`. Document this as a limitation that B1 removes.
    * Note: with an *unbounded* repeat, today's iterator already never leaves the first prefix (`(a|x)c*` never reaches
      `x…`), so the guard adds no new starvation for those patterns.

**Done when:** `assertUniqueEqualsTruth` passes for every `Optimizable` and `EdgeCasesPotentialTrouble` pattern, and for
`(a$|x){1,2}` the output is `[a, x, xa, xx]`.

---

## 4. Lookaround track (#63)

### 4.1 PR L1: lookarounds become zero-width (T0)

#### New node: `nodes/Lookaround.java`

```java
public class Lookaround extends Node implements SingleChildNode {
    private final GroupType aType;            // one of the 4 lookaround types
    private final Node      aNode;

    public boolean isAhead();

    public boolean isNegative();

    @Override
    public void visit(NodeVisitor v) {
        v.visit(this);
    }
}
```

#### API (non-breaking)

* `NodeVisitor`: `default void visit(Lookaround node) {}`. Zero-width is the correct default for any generator.
* `NodeCreator`:
  `default Node lookaround(String pattern, GroupType type, Node body) { return new Lookaround(pattern, type, body); }`.
* `NotSymbol` and `NodeCreator.notSymbol`: `@Deprecated(forRemoval = true, since = "3.2")`.

#### Parser: `DefaultTreeBuilder.handleGroupEndCharacter`

```java
if(groupType is
one of
the 4
lookaround types)return nodeCreator.

lookaround(pattern, groupType, node);
```

Capture groups *inside* a lookaround keep their indexes, which is already the case. A backreference to such a group
generates `""`; L2's verification catches any mismatch.

Record `containsLookarounds` in the builder, the same way as `containsAnchors`.

#### Visitors

| Visitor                                  | `visit(Lookaround)`                                                                                                    |
|------------------------------------------|------------------------------------------------------------------------------------------------------------------------|
| `GenerationVisitor`, case-insensitive    | no-op (inherited default)                                                                                              |
| `NotMatchingGenerationVisitor`           | no-op; delete today's `visit(NotSymbol)` "generate matching body" logic                                                |
| `UniqueGenerationVisitor`                | `aIterators.add(new SingleValueIteratorSupplier(""))`, so a pattern that is only a lookaround still yields an iterator |
| `UniqueValuesCountingVisitor`            | multiply by 1, so the count becomes an *upper bound* (javadoc)                                                         |
| `AnchorAnalysis`                         | `IDENTITY`                                                                                                             |
| `PrettyPrintVisitor`, `PathGraphBuilder` | print it / treat it as a terminal                                                                                      |

On its own, L1 removes the junk characters but values can still violate the assertion. **Ship L1 and L2 in the same
release.**

### 4.2 PR L2: verify and retry (T1) → **closes #63**

#### `RgxGen`

```java
private final boolean hasLookarounds;     // from the builder
private Pattern verifier;                 // lazily compiled from the original pattern

public String generate(RandomGenerator random) {
    if (!hasLookarounds) return generateOnce(random);           // unchanged path
    int max = LOOKAROUND_MAX_ATTEMPTS.getFromPropertiesOrDefault(properties);
    for (int i = 0; i < max; i++) {
        String s = generateOnce(random);
        if (verifier().matcher(s)
                      .matches()) return s;
    }
    throw new RgxGenGenerationException("No value satisfying lookarounds after " + max + " attempts: " + pattern);
}
```

#### New option and verifier

* New option `LOOKAROUND_MAX_ATTEMPTS` ("generation.lookaround.max.attempts", default 1000).
* **Verifier flags:**
    * `CASE_INSENSITIVE` option → `Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE`.
    * If `DOT_MATCHES_ONLY` contains a line terminator → add `Pattern.DOTALL`, so Java doesn't reject values the user
      explicitly allowed.
    * A `WHITESPACE_DEFINITION` outside Java's `\s` is a known mismatch; list it in the README.
* **`iterateUnique()`:** if lookarounds are present, wrap in `FilteringStringIterator` from A5, with the same verifier
  and guard. If L2 lands before A5, introduce the class here.
* **`generateNotMatching()`:** if lookarounds are present, first try up to N candidates from `generateOnce(random)` and
  return the first that does **not** match. Such a value is plausible and violates exactly a lookaround. Otherwise fall
  back to today's not-matching visitor, plus a `!matches()` check.
* **`getUniqueEstimation()`:** javadoc says it is an upper bound when lookarounds are present.
* **Impossible lookarounds** such as `(?=a)b` exhaust the attempts and throw. That is acceptable for 3.2. L3 can detect
  some of them statically.

**Done when:**

* `LookaroundTests` (with `matches()`), `issue63()` and the `LookaroundPatterns` catalogue pass, with 0 invalid values
  in 10,000.
* `(?=a)b` throws `RgxGenGenerationException`.
* Golden files are unchanged.

---

## 5. PR C1: cleanup

* `RgxGen`: stop building `PathGraph` in the constructor. That is a cost on **every** parse today. Make `getPathGraph()`
  lazy.
* Delete `lineages/optimization/GraphOptimizer`, `NodePosition`, `testdata/optimizable-marks/*`, `OptimizableCasesMarks`
  and the `*-node-marks.yml` files. `AnchorAnalysis` replaces them.
* Decide whether `PathGraph` stays as a public debugging aid (recommended) or moves to test scope.
* **README:**
    * rewrite "Lookahead and Lookbehind": now fully supported via verification, with a note on performance for very
      restrictive lookarounds;
    * add an "Anchors" section: `^` and `$` anywhere; `$` is treated as strict end of input, so a trailing-`\n` variant
      is never generated;
    * update "Limitations": the estimation is an upper bound with lookarounds; the unique-iteration rejection guard;
    * new options table entries.
* Close #63 and #120 with links to the README sections. Move both out of the known-limitations list.

---

## 6. Release 3.3 work

### 6.1 PR B1: context-aware unique iteration (removes the filter for anchors)

Key fact: the anchor automaton is **deterministic**, so every concrete path through a node has exactly one exit state.
Iterators can therefore report it.

```java
interface ContextualIteratorSupplier {
    StringIterator get(int entryState, int needMask);     // only yields values whose path is feasible
}

interface StatefulStringIterator extends StringIterator {
    int exitState();                                       // state after current()
}
```

* **`PermutationsIterator`:** when position `i` advances, *rebuild* positions `i+1..n` with `entryState = exitState(i)`,
  and with their `need` taken from the Sequence's right-to-left needs. Skip combinations where a position yields no
  values in its context, and carry on to the next.
* **`IncrementalLengthIterator`:** iterate only feasible lengths `k`, using `TransferPowers.feasible`. Position `j` gets
  `need = power(k−j−1).preImage(need)`.
* **`ChoiceIterator`:** skip alternatives that are infeasible in the given context.
* Leaves report `T(leaf).image(entry) & need`.
* When this lands, A5's filter is no longer needed for anchors. Keep it for lookarounds.
* **Tests:** `assertUniqueEqualsTruth` without the filter, plus a no-starvation test, e.g. `(a$|x){1,30}` must yield all
  its values.

### 6.2 PR L3: static folding of bounded lookarounds (T2)

A new pass, `analysis/LookaroundFolder`, runs after parsing and before the analysis.

1. **Candidate:** a `Lookaround` inside a `Sequence` whose body has bounded max width `w`, built only from
   `FinalSymbol`, `SymbolSet`, `Choice`, `Sequence` and fixed `Repeat`, with no anchors, backreferences or nested
   lookarounds.
2. **Window:** the next (lookahead) or previous (lookbehind) `w` single-character positions among the siblings,
   unrolling fixed `Repeat{n}` of single-char nodes. If the window can't be filled with fixed-width set positions, leave
   it to L2.
3. **Width 1:** replace the neighbouring `SymbolSet` by its intersection (positive) or difference (negative) with the
   body's set, reusing existing `SymbolSet` range operations.
    * `(?!B)[A-Z]` → `[AC-Z]`
    * `(?=\d)\w` → `\d`
4. **Width > 1:** build a `WindowNode`, a depth-`w` trie over character *classes* (an alphabet partition induced by all
   sets involved), with forbidden or required tuples applied and path counts per trie node. Generation samples a path
   weighted by those counts, which is exact and uniform. Unique iteration walks the trie.
5. If every lookaround was folded, set `hasLookarounds = false`, so there is no verification loop. An empty result
   means "matches nothing", so throw at parse time.
6. **Tests:**
    * the #63 pattern needs 0 retries (assert through a counting `Random` wrapper, or an internal counter);
    * `(?=\d{3})\w{3}` becomes fast;
    * oracle equality for small alphabets.

### 6.3 Not planned (documented as future)

* `\b` / `\B`: extend the state with "class of the last emitted char".
* `MULTILINE`.
* A full automaton backend (T3).

---

## 7. File-level change summary

| File                                                                | Change                                                                | PR             |
|---------------------------------------------------------------------|-----------------------------------------------------------------------|----------------|
| `testutil/RegexOracle.java`                                         | **new**                                                               | P0             |
| `AssertionsOracleTests.java`, `data/LookaroundPatterns.java`        | **new**                                                               | P0             |
| `data/DollarAndCaretPatterns.java`                                  | fix 4 entries, uncomment 2                                            | P0             |
| `LookaroundTests.java`, `RegressionTests.java`                      | `matches()`, new regressions                                          | P0             |
| `analysis/AnchorState.java`, `Transfer.java`, `TransferPowers.java` | **new**                                                               | A1             |
| `analysis/AnchorAnalysis.java`                                      | **new**                                                               | A2             |
| `parsing/NodeTreeBuilder.java`                                      | `default boolean containsAnchors()`, `containsLookarounds()`          | A2, L1         |
| `parsing/dflt/DefaultTreeBuilder.java`                              | flags; relax `verifyStartEndMarkerConsistency`; lookaround node       | A2, L1         |
| `RgxGen.java`                                                       | analysis, feasibility check, retry loops, verifier, lazy `PathGraph`  | A2, A3, L2, C1 |
| `visitors/GenerationVisitor.java`                                   | state/need fields, guided rules, `protected final advanceState(Node)` | A3             |
| `visitors/GenerationVisitorCaseInsensitive.java`                    | call `advanceState(node)` in its leaf overrides                       | A3             |
| `visitors/GenerationVisitorBuilder.java`                            | `withAnchorAnalysis`                                                  | A3             |
| `visitors/NotMatchingGenerationVisitor.java`                        | lookaround no-op, drop `NotSymbol` logic                              | L1             |
| `visitors/UniqueValuesCountingVisitor.java`                         | matrix counting when anchors are present                              | A4             |
| `visitors/UniqueGenerationVisitor.java`                             | lookaround `""`, static pruning                                       | L1, A5         |
| `iterators/FilteringStringIterator.java`                            | **new**                                                               | L2 / A5        |
| `nodes/Lookaround.java`                                             | **new**                                                               | L1             |
| `nodes/NotSymbol.java`, `parsing/NodeCreator.java`                  | deprecate; `default lookaround(...)`                                  | L1             |
| `visitors/NodeVisitor.java`                                         | `default void visit(Lookaround)`                                      | L1             |
| `config/RgxGenOption.java`                                          | `LOOKAROUND_MAX_ATTEMPTS`, `UNIQUE_MAX_CONSECUTIVE_REJECTIONS`        | L2, A5         |
| `RgxGenGenerationException.java`                                    | **new**                                                               | A3 / L2        |
| `lineages/optimization/*`, `testdata/optimizable-marks`             | **delete**                                                            | C1             |
| `README.md`                                                         | anchors, lookarounds, options, limitations                            | C1             |
| `iterators/*` (Permutations, IncrementalLength, Choice)             | contextual variants                                                   | B1             |
| `analysis/LookaroundFolder.java`, `nodes/WindowNode.java`           | **new**                                                               | L3             |

---

## 8. Test strategy

```mermaid
flowchart TB
    U["Unit<br/>Transfer / TransferPowers<br/>exhaustive vs naive"] --> I
    I["Integration<br/>AnchorAnalysis transfers for catalogue patterns<br/>(golden: expected root transfer)"] --> O
    O["Oracle<br/>matches() on 10k generated<br/>unique set == brute force (small alphabets)"] --> R
    R["Regression<br/>issue63 / issue120<br/>golden files byte-identical"] --> P
    P["Performance<br/>PerformanceTests: anchor-free unchanged;<br/>issue patterns < 2× a similar anchor-free pattern"]
```

* **Golden-file guard:** add a CI step (or a test) that fails if any file under `testdata/casesensitive` or
  `testdata/caseinsensitive` changes. This is the enforcement of ground rule 2.
* **Randomised pattern fuzzing (optional, good value):**
    * build random small ASTs over alphabet `{a, b}`, with `^`, `$`, `?`, `{0,2}` and `|`;
    * print each as a regex;
    * run `assertAllGeneratedMatch` and `assertUniqueEqualsTruth`.
      This is the same technique as the prototype and catches composition bugs no hand-written case will.

---

## 9. Risks and mitigations

| Risk                                                                                      | Impact                                                | Mitigation                                                                                                                                                                                                                              |
|-------------------------------------------------------------------------------------------|-------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Guided generation changes seeded output for existing users                                | Broken user snapshot tests                            | Ground rule 2 plus the "first draw, then re-draw" rule. Only patterns with anchors can change, and those were producing invalid values anyway. Mention in the release notes.                                                            |
| `GroupRef` over-approximation leads to dead ends                                          | Exception on rare patterns                            | Runtime check + restart (`DeadEnd`), bounded, then a clear exception. Covered by `REUSE_IN_GROUP_*` cases.                                                                                                                              |
| `java.util.regex` verifier disagrees with RgxGen options (dot, whitespace)                | Spurious retries / exceptions with lookarounds        | Flags derived from options (`DOTALL`, `CASE_INSENSITIVE`); document whitespace; L3 removes verification for foldable cases.                                                                                                             |
| Very restrictive lookarounds are slow under T1                                            | Latency or exception                                  | `LOOKAROUND_MAX_ATTEMPTS` is configurable; the exception says why; L3 handles bounded cases exactly.                                                                                                                                    |
| Unique iteration starvation (A5 filter)                                                   | Iteration ends early                                  | Option-controlled guard, documented; B1 removes it for anchors.                                                                                                                                                                         |
| Public API drift (`NodeVisitor`, `NodeCreator`)                                           | Compile break for users with custom visitors/creators | Only `default` methods; deprecate `NotSymbol` instead of removing it.                                                                                                                                                                   |
| A subclass of `GenerationVisitor` overrides a leaf `visit` without calling `advanceState` | Anchors silently ignored for that subclass            | **Decided: leaf methods stay public and overridable.** Javadoc contract + release note. A missed call degrades to today's behaviour (no crash, no regression); a test-time consistency assertion catches it in RgxGen's own subclasses. |

---

## 10. Decisions (resolved 2026-11-28)

| # | Question                                                                      | Decision                            | Effect on the plan                                                                                                                                                                                                             |
|---|-------------------------------------------------------------------------------|-------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1 | Release split                                                                 | **All in one release (3.2).**       | P0, L1, L2, A1–A5 and C1 ship together in 3.2. Merge order on `dev` stays as in §1 so each PR stays green and reviewable; nothing is released in between. B1 and L3 remain 3.3.                                                |
| 2 | Default `LOOKAROUND_MAX_ATTEMPTS`                                             | **1000**                            | As specified in §4.2.                                                                                                                                                                                                          |
| 3 | Unique-iteration starvation                                                   | **Stop silently**                   | `FilteringStringIterator.hasNext()` returns `false` once `UNIQUE_MAX_CONSECUTIVE_REJECTIONS` is reached. Document in the README "Limitations" section and in the javadoc of `iterateUnique()`.                                 |
| 4 | `$` and the trailing newline                                                  | **Strict end of input**             | `$` never generates a trailing `\n` variant; no 5th state. Note it in the README "Anchors" section.                                                                                                                            |
| 5 | `PathGraph`                                                                   | **Keep as a public debugging tool** | Built lazily in `getPathGraph()` (C1); `GraphOptimizer`/`NodePosition` still deleted.                                                                                                                                          |
| 6 | Leaf `visit` methods in `GenerationVisitor`                                   | **Keep public and overridable**     | No `final`. State handling goes through `protected final advanceState(Node)`, which overriding methods must call (see §3.3, §9).                                                                                               |
| 7 | Positive lookarounds that can never fully match (`foo(?=bar)`, `(?<=foo)bar`) | **Strict: throw**                   | All lookarounds are zero-width. Such patterns throw `RgxGenGenerationException`. The `POSITIVE_LOOKAHEAD`/`POSITIVE_LOOKBEHIND` entries of `TestPattern` became `foo(?=bar)[abr]{3}` and `[fo]{3}(?<=foo)bar`; README updated. |

## 11. Implementation notes (deviations from the plan)

* **L1 and L2 are one patch.** Once lookarounds are zero-width, `TestPattern.POSITIVE_LOOKAHEAD` fails until
  verification exists, so the two steps were merged to keep every step green.
* **Five anchor states instead of four.** Java's `$` also matches before one final line terminator, so `a$\n` matches
  `"a\n"`. A strict four-state model would wrongly reject that pattern with `PatternDoesNotMatchAnythingException`. The
  extra state `T` ("ended, final line terminator emitted") is entered only by a literal that is exactly one line
  terminator. Decision 4 still holds for everything else: `$` is generated as the end of the value, and a terminator is
  generated only when the pattern contains it literally (`a$\n?` may now also produce `"a\n"`, which is valid).
* **Edge-only anchors skip the analysis.** Patterns like `^[a-z]+$` (anchors only at the very start/end) are treated as
  anchor-free. That keeps them at their old speed and keeps their seeded output byte-identical.
* **Parser no longer rejects anchor placements.** `verifyStartEndMarkerConsistency` was removed. The 14 parser-level "
  matches nothing" cases in `CaretAndDollarParsingTests` moved to
  `AssertionsOracleTests.Anchors#anchorPlacementsAgreeWithJava`, which checks each one against `java.util.regex`.
  Several old expectations were wrong: `$^`, `^^` and `(a^|c)` do match something.
* **Pre-existing bugs fixed along the way**, each with a regression test:
    * `IncrementalLengthIterator` returned one repetition for `{0}`: `ab{0}` iterated `a`, `ab`.
    * Unique iteration of `^` threw `IndexOutOfBoundsException`, and `^$` produced no value.
* **Exact estimation for unbounded repeats with anchors.** `(^a)+` is estimated as 1 and `(b$)*` as 2, instead of "
  infinite".
* **Tests that relied on the old behaviour were updated:**
    * `InfiniteGenerateTests`: `foo(?!bar)` now has exactly one value.
    * `CombinedRepeatableTests`: lookaround patterns go through `RgxGen`, because the raw visitor cannot verify them.
    * `NotMatchingGenerationTests`: the expected tree uses `Lookaround`.
    * `CompleteTests`: "JS comments" now uses `matches()`.
* **Golden files** changed only for patterns with lookarounds: `NEGATIVE_LOOKAHEAD`, `NEGATIVE_LOOKBEHIND`, "JS
  comments" and "Password strength" (matching + not matching), and not-matching for `POSITIVE_*`. Matching values for
  `POSITIVE_*` are unchanged (`foobar`). All other seeded files are byte-identical.
