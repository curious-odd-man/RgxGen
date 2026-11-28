# RgxGen: analysis of issues #120 (`^`/`$` anchors) and #63 (lookarounds)

> Scope: analysis and design only. No library code was changed.
> Every number below comes from running the current sources (`3.2-SNAPSHOT`, Java 21) or from a throwaway prototype
> written only to validate the proposed algorithm (see [Appendix B](#appendix-b--prototype-validation)).

---

## TL;DR

|                                       | #120: `^` / `$` in the middle of a pattern                                                                                                                        | #63: lookahead / lookbehind                                                                                                                                                                                          |
|---------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Symptom**                           | Values like `7,81011,12` for a pattern that only allows `…,11,12`                                                                                                 | `">MO281733`: extra junk characters, **0 %** valid output                                                                                                                                                            |
| **Root cause**                        | Anchors are parsed into `AnchorNode`, but generation ignores them (`visit(AnchorNode)` does nothing). Choices are made without knowing what comes later.          | (1) Negative lookarounds become `NotSymbol`, and the visitor **appends** a non-matching string. (2) Positive lookarounds are inlined, so their body is **consumed**. Neither is treated as zero-width.               |
| **Solvable with the current design?** | **Yes, exactly.** Keep the AST and visitors. Add one static-analysis pass and a small "state" argument to generation.                                             | **Partly.** Fixing the zero-width semantics plus verify-and-retry is easy and exact for most real patterns, #63 included. An exact *general* solution needs an automaton backend, which is a different architecture. |
| **Recommended approach**              | A 4-state *anchor automaton*: each node gets a transfer relation, and generation is guided by "can the rest of the pattern still finish from here?"               | Tiered. **T0** zero-width fix → **T1** verify with `java.util.regex` and retry → **T2** fold simple lookarounds into the neighbouring character sets → (optional) **T3** automaton engine                            |
| **Validated?**                        | The prototype reproduces the exact value set of every case in `DollarAndCaretPatterns.Optimizable`, and produced 20,000/20,000 valid strings for the #120 pattern | Acceptance rates measured or computed: #63 = 55 %, typical password rules = 73–93 %                                                                                                                                  |
| **Rough effort**                      | Medium: analysis pass, `GenerationVisitor`, `UniqueValuesCountingVisitor`. `UniqueGenerationVisitor` is the hardest part.                                         | T0+T1: small. T2: medium. T3: large (new major version).                                                                                                                                                             |

Side findings (details in [Section 5](#5-side-findings-worth-fixing-regardless)):

* Four entries in `DollarAndCaretPatterns.Optimizable` have **wrong expected values**.
* `LookaroundTests` checks with `find()`, which hides the #63 bug. With `matches()` they would fail 100 % of the time.
* The parser rejects valid patterns: `a$b?`, `a$(b)?` and `a$\n` throw `PatternDoesNotMatchAnythingException`, yet Java
  matches `"a"` or `"a\n"` with them.

---

## 1. How generation works today (and why both bugs come from the same place)

```mermaid
flowchart LR
    P["pattern string"] --> TB["DefaultTreeBuilder"]
    TB --> AST["AST<br/>Sequence / Choice / Repeat / Group<br/>FinalSymbol / SymbolSet / GroupRef<br/>AnchorNode / NotSymbol"]
    AST --> GV["GenerationVisitor<br/>(random)"]
    AST --> UGV["UniqueGenerationVisitor<br/>(iterators)"]
    AST --> UVC["UniqueValuesCountingVisitor<br/>(estimation)"]
    AST --> NMV["NotMatchingGenerationVisitor"]
    AST -.-> PG["PathGraphBuilder → PathGraph<br/>+ GraphOptimizer marks<br/>(in progress, not used for generation)"]
    GV --> OUT["String"]
```

Every visitor walks the tree **left to right, in one pass, with no context**:

* a `Choice` picks an alternative uniformly at random;
* a `Repeat` picks a count uniformly in `[min, max]`;
* a leaf appends characters.

No node knows what was emitted before it or what will be emitted after it. That works for *consuming* constructs. It
cannot work for **zero-width assertions**, which are conditions on the *surroundings*:

| Assertion           | Condition on the surroundings                                         | Today                                  |
|---------------------|-----------------------------------------------------------------------|----------------------------------------|
| `^`                 | nothing emitted before this point                                     | ignored                                |
| `$`                 | nothing (except optionally one final `\n`) emitted after this point   | ignored                                |
| `(?=X)`             | the text *after* this point starts with something in `L(X)`           | `X` is **emitted**                     |
| `(?!X)`             | the text after this point does **not** start with something in `L(X)` | text *not* matching `X` is **emitted** |
| `(?<=X)` / `(?<!X)` | same, for the text *before* this point                                | same as above                          |
| `\b`, `\B`          | the characters on each side are / are not of different word classes   | ignored (documented)                   |

So both issues come down to one missing capability: **generation decisions that depend on context**. The two families
differ a lot in how much context they need, and that decides how hard each one is.

* **Anchors** only ask "is the output empty so far?" and "must the output stay empty from here on?" That is **2 bits of
  state**, independent of the actual characters. It can be solved exactly.
* **Lookarounds** ask "is the neighbouring text in some arbitrary regular language?" The state needed is a whole
  automaton. Simple cases can be solved exactly; the general case needs an automaton engine.

---

## 2. Issue #120: `$` (and `^`) inside the expression

### 2.1 What is reported

```
^((1$|1,){0,1}(2$|2,){0,1}…(11$|11,){0,1}(12$){0,1})$
```

This should produce increasing comma-separated lists of 1..12. Instead it produces `12,45,9,10,12`, `7,81011,12`, and so
on.

Measured on the current code, only **640 of 10,000 (6.4 %)** generated values match. For `(a$|b)c`, half of the output
is the invalid `ac`.

### 2.2 Root cause

```java
// GenerationVisitor
@Override
public void visit(AnchorNode anchorNode) {
}      // ← anchors have no effect

@Override
public void visit(Choice node) {
    int idx = aRandom.nextInt(nodes.length);       // ← blind choice
    nodes[idx].visit(this);
}
```

The reporter suggested stopping generation at the first `$`. As cps-cfl pointed out in the last comment, that is not
enough:

```mermaid
flowchart LR
    S(("start")) --> C{"Choice (a$ | b)"}
    C -- "a, then $" --> D["$ reached<br/>stop here?"]
    D --> X["'a': INVALID<br/>c is mandatory, so 'a' never matches"]
    C -- "b" --> Y["then c → 'bc' ✓"]
    style X fill:#fdd,stroke:#c00
    style Y fill:#dfd,stroke:#090
```

The decision has to be made **at the Choice**, *before* emitting `a`, and it depends on whether **everything after
the `$`** can still produce the empty string. That is a question about the *future*, so it needs static knowledge of the
rest of the pattern.

### 2.3 What is already in the codebase (review of the in-progress work)

You already have `PathGraph` / `PathGraphBuilder` (a Thompson-style graph with counted `REPEAT_ENTRY` edges),
`GraphOptimizer` (which marks each node as First/Last = `ALWAYS / SOMETIMES / NEVER`), and a test catalogue (
`DollarAndCaretPatterns.Optimizable`) that describes the fix as **rewriting the AST**: delete dead branches and unroll
repeats.

That direction is sound in spirit (it is static analysis), but it has three structural problems:

1. **The BFS in `GraphOptimizer` ignores repeat counters.** Edge `min..max` is not part of the BFS state, so it cannot
   tell "first iteration" from "last iteration". That is exactly why the `DEAD_ON_REPEAT_*` cases need AST surgery.
2. **AST rewriting does not scale.** `(a$|x){1,3}` needs a different rewrite than `(a$|x){2,2}`. Mixed `^`/`$` repeats (
   `DEAD_ON_REPEAT_DOLLAR_CARET`) have no clean equivalent pattern; your own comment says *"I cannot now show equivalent
   pattern"*. Capture-group indexes also need to survive every rewrite.
3. **The marks give the wrong kind of information.** "This `$` is SOMETIMES last" is true, but generation needs "*given
   the state I am in now*, is this alternative safe?"

The proposal below **replaces** both `GraphOptimizer` and the planned AST rewrites with a single analysis that handles
all of the above uniformly. The `PathGraph` remains useful as a visualisation and debugging tool.

### 2.4 Is it solvable with the current design? **Yes.**

Anchors constrain only **which path** is taken through the AST (which alternative, how many repetitions). They never
constrain **which characters** are produced. The only facts that matter are:

* `emitted`: has at least one character been emitted?
* `ended`: has a `$` been passed? After that, nothing more may be emitted.

That gives four states:

```mermaid
stateDiagram-v2
    direction LR
    [*] --> S0
    S0: S0 · empty, open
    M: M · non-empty, open
    E0: E0 · empty, ended
    E1: E1 · non-empty, ended

    S0 --> M: char
    M --> M: char
    S0 --> S0: ^
    E0 --> E0: ^
    S0 --> E0: $
    M --> E1: $
    E0 --> E0: $
    E1 --> E1: $

    S0 --> [*]
    M --> [*]
    E0 --> [*]
    E1 --> [*]
```

Anything not drawn is **impossible**: emitting a char in `E0`/`E1`, or `^` in `M`/`E1`. Every state accepts, because `$`
is not mandatory at the end.

### 2.5 The approach: transfer relations + guided generation

#### Step 1: static analysis (once, after parsing)

Each AST node `N` gets a **transfer relation** `T(N) ⊆ State × State`: "if I enter `N` in state `s`, I can leave it in
state `s'`". With 4 states, that is a 4×4 boolean matrix, which fits in **16 bits**.

| Node                                   | `T(N)`                                                                         |
|----------------------------------------|--------------------------------------------------------------------------------|
| `FinalSymbol("")`                      | identity                                                                       |
| `FinalSymbol` (non-empty), `SymbolSet` | `CHAR = {S0→M, M→M}`                                                           |
| `AnchorNode(^)`                        | `{S0→S0, E0→E0}`                                                               |
| `AnchorNode($)`                        | `{S0→E0, M→E1, E0→E0, E1→E1}`                                                  |
| `Sequence(a, b, …)`                    | `T(a) ∘ T(b) ∘ …` (boolean matrix product)                                     |
| `Choice(a, b, …)`                      | `T(a) ∪ T(b) ∪ …`                                                              |
| `Repeat(x){m,n}`                       | `⋃_{k=m..n} T(x)^k`                                                            |
| `Group(x)`                             | `T(x)`                                                                         |
| `GroupRef`                             | `identity ∪ CHAR`, over-approximated (see [2.7](#27-edge-cases-and-decisions)) |
| lookaround (after the #63 T0 fix)      | identity: zero-width, no anchor effect                                         |

Repeat with a large or unbounded `max`: the powers `T^k` of a 16-bit matrix are **eventually periodic**, and in practice
they stabilise after a handful of steps. Compute powers until a repeat is detected, store `prefix + cycle`, and answer "
`T^k` for any `k`" in O(1). This works for `INFINITE_PATTERN_REPETITION = 100` and for `Integer.MAX_VALUE` in unique
mode.

**Free bonus:** if `T(root)` has no transition out of `S0`, the pattern matches nothing. This can replace the
hand-written character checks in `verifyStartEndMarkerConsistency`, which today wrongly reject `a$b?` (
see [Section 5](#5-side-findings-worth-fixing-regardless)).

#### Step 2: generation carries `(state, need)`

* `state`: the current state when entering a node.
* `need`: the set of states the node is **allowed to exit in**, so that the rest of the pattern can still finish. At the
  root, `need = {all states}`.

Each composite node then follows a rule:

* **Sequence.** Compute the `need` of each child **right to left**: `need(childᵢ) = pre(T(childᵢ₊₁), need(childᵢ₊₁))`,
  where `pre(T, X)` is the set of states that `T` can move into `X`. Then visit the children left to right, threading
  `state` through.
* **Choice.** Only choose among alternatives `a` where `image(T(a), state) ∩ need ≠ ∅`.
* **Repeat.** Only choose a count `k` where `image(T^k, state) ∩ need ≠ ∅`. For iteration `i` of `k`, use
  `need = pre(T^(k-i-1), need)`.
* **Leaf.** Move the state.

If the analysis is exact, there are **no dead ends** and **no retries**. Every choice is made knowing that a valid
completion exists.

#### Worked example: `(a$|b)c`

```mermaid
flowchart TB
    R["Sequence, entered in S0, need = ALL"] --> G["Group/Choice (a$|b)<br/>entered in S0<br/>need = pre(T(c), ALL) = {S0, M}"]
    R --> CC["c: CHAR<br/>needs an open state"]
    G --> A1["alt 1: a$<br/>S0 → M → E1<br/>E1 ∉ {S0, M} ✗"]
    G --> A2["alt 2: b<br/>S0 → M<br/>M ∈ {S0, M} ✓"]
    style A1 fill:#fdd,stroke:#c00
    style A2 fill:#dfd,stroke:#090
```

Only `b` can be chosen, so the output is always `bc`.

#### Worked example: repeat `(a$|x){1,2}`, the context-dependent case

`T(body) = {S0→M, M→M}` (from `x`) `∪ {S0→E1, M→E1}` (from `a$`).

```mermaid
flowchart LR
    K{"choose k ∈ {1, 2}<br/>both feasible from S0"} -->|"k = 1"| I1["iteration 1<br/>need = ALL<br/>'a' or 'x'"]
    K -->|"k = 2"| J1["iteration 1<br/>need = pre(T, ALL) = {S0, M}<br/>so 'a$' is excluded, only 'x'"]
    J1 --> J2["iteration 2<br/>need = ALL<br/>'a' or 'x'"]
```

The result is `{a, x, xa, xx}`. That is exactly what the `DEAD_ON_REPEAT_DOLLAR` case requires, without rewriting the
pattern into `(?:x)?(a$|x)`.

#### Issue #120, end to end

After `^` the state is `S0`. Each `(n$|n,){0,1}` may take `n$` only if all later groups can be **skipped** in an `E`
state. They can, because every one is optional. Once in `E1`, every later group can only take its zero-repetition
option.

In the prototype, all **20,000 of 20,000** generated values were valid, for example `1,2,3,8,9,10`, `2,5,6,7` and `1,4`.

### 2.6 Where it plugs into the code

```mermaid
flowchart LR
    TB["DefaultTreeBuilder"] --> AST["AST"]
    AST --> AA["NEW: AnchorAnalysis (visitor)<br/>IdentityHashMap: Node → Transfer<br/>Transfer = 16-bit matrix<br/>+ periodic power table for Repeat"]
    AA --> CHK{"T(root) has an<br/>exit from S0?"}
    CHK -- no --> EX["PatternDoesNotMatchAnythingException"]
    CHK -- yes --> RG["RgxGen holds AST + analysis"]
    RG --> GV["GenerationVisitor<br/>+ fields: state, need-stack"]
    RG --> UVC["UniqueValuesCountingVisitor<br/>4×4 BigInteger count matrices"]
    RG --> UGV["UniqueGenerationVisitor<br/>phase 2"]
```

* **`AnchorAnalysis`**: a new `NodeVisitor` that computes `T(N)` bottom-up. If a pattern has no `AnchorNode`, the
  analysis can be skipped completely, which means zero overhead for the common case.
* **`GenerationVisitor`**: `NodeVisitor.visit(X)` returns `void`, so pass context through fields: a `state` field and a
  `Deque<Need>`. Each composite pushes the child's `need` before visiting it. `GenerationVisitorCaseInsensitive`
  inherits the change.
* **`UniqueValuesCountingVisitor`**: the same algebra with **counts** instead of booleans. Use `BigInteger` 4×4
  matrices: Sequence → matrix product, Choice → sum, Repeat → sum of powers. The estimate then respects anchors (for
  `(a$|b)c` it becomes 1 instead of 2). It still has the existing over-counting of duplicates.
* **`UniqueGenerationVisitor`**: this is the hard part, because iterators are built *before* values are known and the
  incoming state of a node depends on the *current values* of the iterators before it. Two-phase plan:
    1. **Static pruning.** Using forward-reachable entry states and backward `need`, remove alternatives and repeat
       counts that are infeasible in *every* context (for example `a$` in `(a$|b)c`). Then wrap the iterator in a filter
       that checks `matches()`, as a safety net for the context-dependent `DEAD_ON_REPEAT_*` cases. Without pruning, a
       filter alone could starve: `(a$|b)c+` would iterate `ac`, `acc`, … forever.
    2. **Later, optional.** Make the `PermutationsIterator` state-aware, so that each position's sub-iterator is
       selected by its entry state.
* **`NotMatchingGenerationVisitor`**: out of scope for the fix. Note that anchors give a cheap way to produce
  non-matching values: deliberately take an infeasible branch, then check with `!matches()`.

### 2.7 Edge cases and decisions

| Case                                                                               | Recommendation                                                                                                                                                                                                                                     |
|------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Java `$` also matches **before a final line terminator** (`a$\n?` matches `"a\n"`) | Treat `$` as a strict end of input. That generates a *subset* of the language, which is **sound**: never invalid, only slightly incomplete. Optionally add a 5th state `E1n` ("may emit one final `\n`") later.                                    |
| `MULTILINE` flag (`^`/`$` at line breaks)                                          | Not supported by RgxGen today. If it is ever added, the state becomes "at line start / at line end"; same machinery, different `CHAR` transitions for `\n`.                                                                                        |
| `GroupRef` (`\1`) after `$`                                                        | The static over-approximation `identity ∪ CHAR` can, in rare cases, choose a path where a non-empty captured value must be emitted in an `E` state. Detect this at runtime and restart generation (bounded retries). This is rare and stays sound. |
| `\b` / `\B`                                                                        | The same framework extends naturally: add "class of last emitted char ∈ {none, word, non-word}" to the state, and let leaves restrict their character set by class. Worth noting as a follow-up, not part of #120.                                 |
| Distribution                                                                       | Guided choice is uniform among *feasible* alternatives, so the distribution differs slightly from today's. It is still reproducible with a seeded `Random`.                                                                                        |

---

## 3. Issue #63: lookahead and lookbehind

### 3.1 What is reported

```
^((?!(BG|GB|KN|NK|NT|TN|ZZ)|(D|F|I|Q|U|V)[A-Z]|[A-Z](D|F|I|O|Q|U|V))[A-Z]{2})[0-9]{6}[A-D]?$
```

This is a UK National Insurance number: two letters that avoid certain prefixes, then six digits, then an optional
suffix. The reported output was `">MO281733`.

Measured on the current code, **0 of 10,000** values match. Every value has junk in front: `;LAR589322`, `1+IL903633B`,
`]{HH723349C`.

### 3.2 Root cause: two separate bugs

```java
// DefaultTreeBuilder.handleGroupEndCharacter
if(groupType.isNegative())return nodeCreator.

notSymbol(node);   // (?!…) and (?<!…) → NotSymbol
else return node;                         // (?=…) and (?<=…) → plain group, inlined

// GenerationVisitor
public void visit(NotSymbol node) {
    GenerationVisitor nmgv = new NotMatchingGenerationVisitor(...);
    node.getNode()
        .visit(nmgv);
    aStringBuilder.append(nmgv.aStringBuilder);                    // ← APPENDS characters
}
```

```mermaid
flowchart LR
    subgraph today["Today: (?!BG)[A-Z]{2}"]
        direction LR
        N1["NotSymbol(BG)<br/>emits a 2-char string that is not BG<br/>e.g. '9/'"] --> N2["[A-Z]{2}<br/>e.g. 'NQ'"] --> O1["'9/NQ' ✗"]
    end
    subgraph should["Intended semantics"]
        direction LR
        Z1["(?!BG)<br/>zero width: emits nothing,<br/>constrains the next chars"] --> Z2["[A-Z]{2}<br/>but not 'BG'"] --> O2["e.g. 'WM' ✓"]
    end
    style O1 fill:#fdd,stroke:#c00
    style O2 fill:#dfd,stroke:#090
```

1. **Negative lookarounds consume characters.** For `(?!B)[A-Z]{2}`, 100 % of the output is invalid (`MHW`, `9QD`, …).
   The same applies to `(?<!…)`.
2. **Positive lookarounds consume characters too.** `a(?=b)c` produces `abc` 100 % of the time, and `abc` never matches.
   The README says `foo(?=bar)` is "equivalent to `foobar`", but that is only true under `find()` semantics, and only
   when the lookahead is the last thing in the pattern.
3. **The tests hide it.** `LookaroundTests` asserts `matcher(s).find()`. The same patterns fail 100 % of the time with
   `matches()`.

### 3.3 Is it solvable with the current design? **Partly, and that's enough in practice.**

In theory, a lookaround at position *p* is an **intersection** (positive) or a **complement** (negative) of the rest of
the string with `L(X)·Σ*`. For lookbehind, it applies to the prefix, with `Σ*·L(X)`. Regular languages are closed under
both operations, so an exact generator *exists*. Building one in general means compiling the whole pattern into an
automaton and intersecting automata. That is a different architecture from "walk the AST once".

A tiered approach gives exact (always-valid) output for nearly every pattern people actually write, without that
redesign:

```mermaid
flowchart TB
    START["pattern contains lookarounds"] --> T0["T0 · zero-width fix (mandatory)<br/>lookarounds emit nothing<br/>→ output belongs to the relaxed pattern L′ ⊇ L"]
    T0 --> T2Q{"T2 · can the lookaround be folded<br/>statically into the adjacent<br/>fixed-width char sets?"}
    T2Q -- yes --> T2["rewrite as a character-set<br/>intersection / subtraction<br/>exact, no retries"]
    T2Q -- no --> T1["T1 · generate from L′,<br/>verify with java.util.regex matches(),<br/>retry up to N times"]
    T2 --> DONE["valid value"]
    T1 -- "accepted" --> DONE
    T1 -- "N attempts exhausted" --> ERR["throw RgxGenException<br/>'lookaround too restrictive, raise LOOKAROUND_MAX_ATTEMPTS'"]
    T3["T3 (optional, major version)<br/>automaton backend:<br/>exact for every pattern"] -.-> DONE
```

### 3.4 T0: give lookarounds the right semantics (mandatory, small)

* Stop turning negative groups into `NotSymbol` and stop inlining positive ones. Introduce a
  `LookaroundNode(type, body)`, or keep `Group` but preserve `GroupType`. `NodeVisitor` gets one new `visit` method.
* `GenerationVisitor`, `UniqueGenerationVisitor` and the counting visitor treat it as **empty** (zero-width). For the
  anchor analysis in Section 2, its transfer is `identity`.
* `NotSymbol` is currently used *only* for negative lookarounds, so it can be retired or renamed.

After T0, every generated value belongs to the **relaxed** pattern `L′` (the pattern with all lookarounds deleted).
`L′ ⊇ L`, so the only remaining failure mode is "violates an assertion", which is checkable.

### 3.5 T1: verify and retry (small, exact, covers #63)

When the pattern contains a lookaround, compile it once with `java.util.regex.Pattern`. Then generate from `L′`, accept
if `matches()`, otherwise retry up to `LOOKAROUND_MAX_ATTEMPTS` times (a new `RgxGenOption`, for example defaulting to
1000). If the attempts run out, throw a clear exception.

* **Sound by construction.** The checker *is* Java's regex engine.
* **The reporter's pattern:** 373 of the 676 two-letter prefixes are allowed, so **55 %** of attempts are accepted,
  about 1.8 attempts per value.

| Pattern                                        | Acceptance per attempt | Verdict                                  |
|------------------------------------------------|------------------------|------------------------------------------|
| #63 NINO pattern                               | 55 %                   | ✓ fine                                   |
| `(?=.*\d)[a-z0-9]{8}`                          | 93 %                   | ✓ fine                                   |
| `(?=.*\d)(?=.*[A-Z])(?=.*[a-z])[A-Za-z0-9]{8}` | 73 %                   | ✓ fine                                   |
| `(?=\d{3})\w{3}`                               | 0.4 % (~250 attempts)  | ⚠ works but slow, so T2 should handle it |
| `(?=[a-f]{12})\w{12}`                          | ≈ 6·10⁻¹³              | ✗ needs T2                               |

Interactions:

* **`iterateUnique()`**: wrap the iterator in a `matches()` filter. Give up and stop after a configurable number of
  consecutive rejections, so it can't spin forever.
* **`getUniqueEstimation()`**: becomes an *upper bound* when lookarounds are present. Document this.
* **`generateNotMatching()`**: a candidate from `L′` that **fails** the check is an excellent non-matching value. It
  looks plausible and violates exactly one rule.
* **Anchors + lookarounds** together: T1 checks the whole string, so it also covers any anchor case the analysis
  over-approximates (for example `GroupRef`).

The maintainer's "local retry" idea from the issue, which retries only the sub-tree under the lookaround window, is a *
*performance optimisation of T1**. It needs a mapping from output positions to nodes. It is worth doing only if T1 turns
out to be slow on real patterns; T2 covers the slow cases better.

### 3.6 T2: fold simple lookarounds statically (medium, exact, no retries)

This covers the common shape **"lookaround whose body is a bounded sequence of character sets, next to fixed-width set
nodes"**. That shape includes #63 and `(?=\d{3})\w{3}`.

* **Width 1:** `(?=X)S` → `S ∩ X`; `(?!X)S` → `S \ X`; `S(?<=X)` → `S ∩ X`, and so on. `SymbolSet` already supports
  range subtraction (it is used for not-matching generation), so this is a direct reuse.
    * `(?!B)[A-Z]` → `[AC-Z]`
    * `(?=\d)\w` → `\d`
* **Width k:** unroll the following `k` fixed-width positions (`[A-Z]{2}` → `[A-Z][A-Z]`). Build a tiny **window
  automaton**: a trie of depth `k` over character *classes*, made by splitting the alphabet into the classes that the
  sets involved distinguish. A positive body intersects the trie; a negative body subtracts its tuples. Count the paths
  per trie node and sample a path. The result is exact and uniform, with no retries.

```mermaid
flowchart LR
    subgraph win["Window for #63: next 2 chars from [A-Z][A-Z]"]
        direction LR
        R(("·")) -->|"A, C, E, H, J, L, M, O, P, R, S, W, X, Y"| L1["2nd char ∈ [A-Z] \ {D,F,I,O,Q,U,V}"]
        R -->|"B"| LB["2nd char ∈ … \ {G}"]
        R -->|"G"| LG["2nd char ∈ … \ {B}"]
        R -->|"K, N, T, Z"| LK["… minus the specific forbidden pairs"]
        R -.->|"D, F, I, Q, U, V"| XX["no valid 2nd char<br/>(pruned)"]
    end
    style XX fill:#fdd,stroke:#c00
```

Use T2 when every one of these holds; otherwise fall back to T1:

* the body has a bounded maximum length;
* the body contains no anchors, backreferences or nested lookarounds;
* the neighbouring nodes cover the window with fixed-width sets.

### 3.7 T3: automaton backend (optional, large)

This would compile the AST to an NFA or DFA with lookarounds as intersection or complement, then generate by uniform
path sampling over the product automaton. It is exact for *every* regular pattern, and it would subsume Section 2 as a
special case (the anchor automaton is just one more factor in the product). It is the right long-term architecture if
RgxGen wants to be "always correct", but it means rewriting generation, unique iteration and counting. It is **not
needed** to close #120 or #63.

---

## 4. Suggested roadmap

```mermaid
flowchart LR
    A["0 · Test oracle<br/>brute-force + matches()<br/>fix test data"] --> B["1 · #63 T0<br/>zero-width lookarounds"]
    B --> C["2 · #63 T1<br/>verify & retry<br/>→ closes #63"]
    A --> D["3 · #120 analysis<br/>AnchorAnalysis + guided<br/>GenerationVisitor → closes #120"]
    D --> E["4 · counting visitor<br/>+ unique: pruning + filter"]
    C --> F["5 · #63 T2<br/>set folding / window automaton"]
    E --> G["6 · parser: replace<br/>verifyStartEndMarkerConsistency<br/>with T(root) check"]
    F -.-> H["7 · optional: \b \B,<br/>MULTILINE, T3"]
```

**Step 0 matters most.** Add a property test that, for every pattern in the test catalogues:

* checks every generated and unique-iterated value with `Pattern.matcher(s).matches()`;
* for small alphabets, enumerates **all** strings up to length *n*, then compares the brute-force set with the
  `iterateUnique()` set (both completeness and soundness).

That oracle is what caught the test-data errors below, and it will keep both fixes honest.

---

## 5. Side findings worth fixing regardless

### 5.1 Wrong expected values in `DollarAndCaretPatterns.Optimizable`

Verified by brute-force enumeration with `java.util.regex` `matches()`:

| Entry                                 | Pattern                      | Currently expected                  | Actually correct                                                                |
|---------------------------------------|------------------------------|-------------------------------------|---------------------------------------------------------------------------------|
| `DEAD_BRANCH_CARET`                   | `c(b\|^a)`                   | `c(a)`, `[ca]`                      | `c(b)`, `[cb]` (`^a` after `c` can never match)                                 |
| `DEAD_BRANCH_CARET_KEEP_CHOICE`       | `c(b\|^a\|x)`                | `c(a\|x)`, `[ca, cx]`               | `c(b\|x)`, `[cb, cx]`                                                           |
| `LIVE_BRANCHES_REPEAT_CARET`          | `(^1\|x,){0,1}(^2\|y,){0,1}` | `[1, "1,", "1,2", "1,2,", 2, "2,"]` | `["", 1, 2, "x,", "y,", "1y,", "x,y,"]`                                         |
| `DEAD_ON_REPEAT_WITHOUT_REPEAT_CARET` | `(a\|^x){2,2}`               | `[xa, xx]`                          | `[aa, xa]` (the rewritten pattern in the entry is right; the value list is not) |

All other entries are correct, including the two commented-out `LIVEDEAD_*` ones (`[a]` and `["", b]`).

### 5.2 `LookaroundTests` uses `find()`

As shown in 3.2, `find()` accepts `fooM<x` for `foo(?!bab)`. Switch to `matches()`, which is what `CombinedTestTemplate`
uses, and the test will fail until T0 and T1 are in place.

### 5.3 The parser rejects valid patterns

`verifyStartEndMarkerConsistency` allows only a few characters directly after `$` or before `^`:

| Pattern               | RgxGen today                           | Java            |
|-----------------------|----------------------------------------|-----------------|
| `a$b?`                | `PatternDoesNotMatchAnythingException` | matches `"a"`   |
| `a$(b)?`              | `PatternDoesNotMatchAnythingException` | matches `"a"`   |
| `a$\n` (escaped `\n`) | `PatternDoesNotMatchAnythingException` | matches `"a\n"` |

Once the anchor analysis exists, "matches nothing" is simply "`T(root)` has no exit from `S0`". That check is exact and
replaces the character-level heuristic.

---

## Appendix A: reproduction numbers (current code)

| Pattern          | Valid with `matches()`                        | Example invalid output      |
|------------------|-----------------------------------------------|-----------------------------|
| #120 pattern     | 640 / 10,000 (6.4 %)                          | `1245,71112`, `45,678,`     |
| `(a$\|b)c`       | 51 %                                          | `ac`                        |
| #63 pattern      | 0 / 10,000                                    | `;LAR589322`, `1+IL903633B` |
| `(?!BG)[A-Z]{2}` | 0 %                                           | `M<WM`, `9/NQ`              |
| `a(?=b)c`        | 0 %                                           | `abc`                       |
| `(?=\d{3})\w{3}` | 0 %                                           | `038GrO`                    |
| `foo(?!bab)`     | 0 % with `matches()`, **100 % with `find()`** | `fooM<x`                    |

Unique iteration today: `(a$|x){1,2}` → `[a, x, aa, ax, xa, xx]` (`aa` and `ax` are invalid); `c(b|^a)` → `[cb, ca]` (
`ca` is invalid).

## Appendix B: prototype validation

A throwaway ~150-line Python model of Section 2.5 (4-state transfer relations plus guided random generation), with
hand-built ASTs, was compared against brute-force enumeration for each case. **All results matched exactly, and none of
the 4,000 samples per pattern was invalid:**

| Case                         | Prototype output = brute-force truth          |
|------------------------------|-----------------------------------------------|
| `(a$\|b)c`                   | `bc`                                          |
| `c(b\|^a)`                   | `cb`                                          |
| `(^a$\|b)c`                  | `bc`                                          |
| `(1$\|x,){0,1}(2$\|y,){0,1}` | `"", 1, 2, "x,", "y,", "x,2", "x,y,"`         |
| `(^1\|x,){0,1}(^2\|y,){0,1}` | `"", 1, 2, "x,", "y,", "1y,", "x,y,"`         |
| `(1$\|x,){0,1}(2$\|y,)`      | `2, "y,", "x,2", "x,y,"`                      |
| `(^a)+` / `(b$)*`            | `a` / `"", b`                                 |
| `(a\|^x){1,2}`               | `a, x, aa, xa`                                |
| `(a$\|x){1,2}`               | `a, x, xa, xx`                                |
| `(a$\|x\|^y){1,3}`           | `a, x, y, xa, xx, ya, yx, xxa, xxx, yxa, yxx` |
| `(a\|^x){2}`                 | `aa, xa`                                      |
| `a$(\|b)c*`                  | `a`                                           |
| `x*^$y*`                     | `""`                                          |
| `a^b`                        | detected statically as matching nothing       |
| #120 pattern                 | 20,000 / 20,000 valid                         |

The prototype is not part of the deliverable. It existed only to check that the algorithm is exact before recommending
it.
