# 06 · Engine design

> Corresponding code: `engine/src/`. Every number here was measured in this repository, not
> estimated.

## Pipeline overview

```
keys "j" "i" "3" "9" "4" "s" "u" "3"
   │
   │ KeyBoardLayout (Daqian)
   ▼
component stream  ㄨ ㄛ ˇ ㄞ ˋ ㄋ ㄧ ˇ
   │
   │ syllable segmentation (enumerate every legal split)
   ▼
candidate splits  [ㄨㄛˇ][ㄞˋ][ㄋㄧˇ]   ← 我愛你
                  [ㄨㄛˇ][ㄋㄞˋ][ㄧˇ]   ← 我奈以（equally legal!）
   │
   │ ReadingGrid + Viterbi (score every split jointly with the language model)
   ▼
best path     ㄨㄛˇ-ㄞˋ-ㄋㄧˇ → 我愛你 (score -5.40)
```

## Why segmentation and character choice must happen together

This is an easy place to get wrong. The conventional approach is two-stage:

1. **segment**: cut the keystroke stream into syllables
2. **convert**: turn the syllable sequence into words

The problem is that the first stage has to decide something, and for `ji394su3` the two
segmentations are **indistinguishable at that stage**:

| Segmentation | Bopomofo | Legal | Result |
|---|---|---|---|
| A | `ㄨㄛˇ-ㄞˋ-ㄋㄧˇ` | ✅ | 我爱你 |
| B | `ㄨㄛˇ-ㄋㄞˋ-ㄧˇ` | ✅ | 我奈以 |

Both are legal syllable sequences (`ㄋㄞˋ` is the reading of 「奈」, `ㄧˇ` of 「以」).
The segmenter has no information with which to rule out B.

So this engine treats a segmentation as a **hypothesis**, not a conclusion: enumerate every
legal segmentation, send each through the reading grid for a full decode, then compare total
scores.

Measured result (`engine/test/engine.test.ts`):

```
ji394su3  →  ㄨㄛˇ ㄞˋ ㄋㄧˇ  →  我愛你  (score -5.40)
```

The language model's key role here: `我愛你` is one dictionary entry scoring -5.398; decoded
character by character, `我` + `愛` + `你` sum to about -12. **A multi-character word's
probability is naturally higher than the sum of its characters**, so the right answer wins.

## The syllable segmentation algorithm

```
walk(pos):
    if pos == len(keys): record a complete segmentation
    for len in 1..4:                      # a syllable is at most 4 components
        for chunk in chunkOptions(pos, len):
            syllable = composeSyllable(chunk)
            if syllable not in legal syllable set: continue
            if not isWellFormedComponents(chunk): continue
            if not isCanonicalComponentOrder(chunk): continue
            walk(pos + len)
    if cannot advance and pos > 0: record a partial segmentation
```

Four constraints:

1. **Components of the same class cannot coexist**: a syllable cannot have two initials
   (`composeSyllable` returns null).
2. **It must be a legal syllable**: the legal syllable set is **derived from the data**
   (the readings appearing in `data/bopomofo-lm.tsv`, 1,413 of them), not a hand-written
   table. A hand-written table misses rare syllables and cannot follow dictionary updates.
3. **It must be "finishable"**: see the next section.
4. **The key order must be legal**: see the section after that — this one is the key to
   fixing a serious defect.

### Deciding "is it finished?"

This decides whether characters come out prematurely mid-typing. The rule:

| Situation | Verdict | Example |
|---|---|---|
| Has a final | complete | `ㄋㄧˇ`, `ㄏㄠˇ` |
| Medial only | complete | `ㄧ` (一), `ㄨ` (五), `ㄩ` (鱼), `ㄏㄨ` (呼) |
| Initial only, and it is ㄓㄔㄕㄖㄗㄘㄙ | complete | `ㄔ` (吃), `ㄕ` (诗), `ㄙ` (思) |
| Initial only, anything else | **incomplete** | `ㄏ` → still typing |
| Tone only | incomplete | — |

That last row matters a lot: the dictionary **does** contain "bare Bopomofo symbol" entries
(`ㄅ`, `ㄏ`, `ˇ` can each be typed as a character), so the legal syllable set would wrongly
call `ㄏ` a complete syllable. The well-formedness check keeps them out of automatic
segmentation.

### Key order must be legal (the fix for a serious defect)

`composeSyllable` **merges by class**: it composes a group of components into a syllable
without checking the order the user typed them in. That sounds harmless; in practice it made
the engine read out syllables the user never typed:

| Keys | Intended | The engine used to read | Why |
|---|---|---|---|
| `jptjp6` | `ㄨㄣ-ㄔㄨㄣˊ` (温纯) | `ㄔㄨㄣ-ㄨㄣˊ` | the chunk `[ㄨ ㄣ ㄔ]` composed to `ㄔㄨㄣ` — ㄔ jumped ahead of ㄨㄣ |
| `j0420` | `ㄨㄢˋ-ㄉㄢ` (万丹) | `ㄨㄢ-ㄉㄢˋ` | the chunk `[ˋ ㄉ ㄢ]` composed to `ㄉㄢˋ` — the tone jumped into the next syllable |

The second case is especially severe: **the word 「万丹」 never appears in the candidate
window at all**, because the engine segmented it into a completely different syllable
sequence, and candidates are only looked up within "the chosen segmentation".

The fix is to require the class order inside a chunk to be **strictly increasing**
(initial → medial → final → tone). The sole exception is `˙` (neutral tone): Taiwanese
writing puts it *before* the syllable (`˙ㄉㄜ`), so it is allowed at the start of a chunk.

Effect of the fix (5,000 samples):

| Metric | Before | After |
|---|---|---|
| top-1 accuracy | 89.44% | **90.38%** |
| word loses to per-character decoding | 52 | **1** |
| candidate completely unavailable | 52 | **1** |
| decode per example | 619 µs | **241 µs** |

The last one was a bonus: an illegal segmentation should never be enumerated in the first
place, and enumerating less is doing less work.

### Partial segmentation

If the whole buffer has no complete segmentation, fall back to the **partial segmentation
that consumes the most keys**; the rest of the keys show as pending. That makes "mid-typing"
a **normal state** rather than an error state.

## The reading grid and Viterbi

Line the syllables up in a row; for every contiguous span, find all dictionary entries that
cover it, and you have a directed acyclic graph:

```
syllables:  ㄨㄛˇ      ㄞˋ       ㄋㄧˇ
          ┌────┐
span 1:   │ 我 │
          └────┘
          ┌──────────┐
span 2:   │  我愛    │
          └──────────┘
          ┌────────────────┐
span 3:   │     我愛你     │  ← -5.398
          └────────────────┘
                     ┌────┐
span 1:              │ 愛 │
                     └────┘
```

DP transition:

```
best[0] = 0
best[end] = max over nodes ending at end of ( best[node.start] + node.score )
```

Node scores are the language model's log10 probabilities directly. **No extra weights, no
tuned parameters** — which is also why this implementation can claim "swap the model and the
behaviour follows", rather than "we tuned a lot of parameters".

A syllable with no dictionary entry gets a fallback node (score -99 minus a 3.0 penalty) so
the path can pass through it, and it is marked in the candidate list.

## Data format and pipeline

```
data/fetch-source.sh          # fetch upstream MIT data (4.3 MB, not in version control)
        ▼
data/vendor/WebData.ts        # McBopomofo's compiled language model, 134,064 entries
data/vendor/WebDataPlain.ts   # single-syllable candidate table, 2,012 entries
        ▼
data/build.mjs                # decode McBopomofo's packed key encoding
        ▼
data/bopomofo-lm.tsv          # 170,145 entries / 131,048 readings  (6.4 MB)
data/bopomofo-chars.tsv       # candidate characters for 1,397 syllables (by frequency)
data/stats.json
```

### Decoding the packed key was a crucial step

McBopomofo's language model packs each reading into a compact encoding of two ASCII
characters per syllable (for example `~l` means `ㄩㄥˋ`). It is unreadable, and it keeps the
data from being reused by other projects. The encoding is: take

```
initial(0..21) + medial(0..3)×22 + final(0..13)×88 + tone(0..4)×1232
```

into an index 0..6159, then emit `chr(48 + n % 79)` and `chr(48 + (n/79) & 127)`.

`data/build.mjs` re-implements that decode (following McBopomofo's published bit layout,
without copying its source), so 130,000 entries become a **human-readable, greppable,
language-neutral** Bopomofo dictionary. Verification is looking up known entries:

```
ㄋㄧˇ-ㄏㄠˇ          你好     →  -5.089  ✅
ㄨㄛˇ-ㄞˋ-ㄋㄧˇ      我愛你   →  -5.398  ✅
ㄩㄥˋ-ㄗㄞˋ          用在     →  -4.597  ✅
```

### Clean-up rules

| Rule | Why |
|---|---|
| drop `MACRO@DATE_*` entries | date/time macros belong to the input controller, not the dictionary (they would produce 37-character "words") |
| keep at most 100 candidates per reading | a single syllable can have 3,000+ homophones (`ㄧˋ` has 3,032); both file size and lookup would collapse |
| drop pseudo-entries like `_ctrl_punctuation_*` | punctuation mappings are not Bopomofo readings |

### Independent cross-validation

`docs` and `research/04` are two derivations that do not depend on each other, and they
agree:

| Item | This project (decoded from McBopomofo's compiled data) | `research/04` (statistics over 506,778 syllable tokens in `BPMFMappings.txt`) |
|---|---|---|
| legal syllables with tone | **1,413** | **1,413** |
| legal syllables without tone | — (not counted separately) | 429 (408 after clean-up) |
| single-character table | 26,315 characters | `BPMFBase.txt`, 26,535 lines |

1,413 matches exactly, from two completely different derivations (one unpacking packed
keys, one counting an original dictionary file), so the legal syllable set can reasonably be
believed to have no systematic omissions.

### Length compensation is already in the scores

The formula McBopomofo used to produce these log probabilities is:

```
freq(k) = log10( 2.7^(len(k)-1) × occ(k) / norm )
```

`2.7^(len(k)-1)` is **length compensation** — without it, a longer word's occurrence count
is always below a shorter word's, and the segmenter systematically prefers per-character
decoding. Our `bopomofo-lm.tsv` consumes the **output** of that pipeline, so the `我愛你
-5.398` score already includes the compensation; the engine does not multiply any
coefficient.

That is also why the Viterbi section above can say "no extra weights, no tuned parameters".

## Performance

| Metric | Measured | Note |
|---|---|---|
| model load | 249 ms | one-off, 6.4 MB TSV, 170,145 entries |
| decode per key | **13.2 µs** | includes segmentation enumeration + reading grid + Viterbi |
| throughput | 76,033 keys/s | single-threaded Node 24 (measured 2026-10-11; repeat runs vary a few percent) |
| memory | about 60 MB | mostly the dictionary as a Map |

The experience threshold for an input method is candidates within 10 ms (otherwise typing
feels sticky). This engine is three orders of magnitude better. **Latency is not a risk for
this project**, which is also why the architecture makes no performance compromises (no
pre-compiled DAWG/FST dictionary, for instance; if it is ever ported to a memory-constrained
device, then make one).

## The candidate window

The engine does not need to *guess* homophones correctly; it only needs to **put the right
character up within one or two keys**. That is a convention Taiwanese input methods have
followed for decades, and it is what turns "homophones cannot be resolved" from a defect
into a UI problem.

| Action | Behaviour |
|---|---|
| `1`…`9`, `0` | select the 1st…10th candidate on the current page (**only when the window is open**; otherwise they are Bopomofo keys) |
| `space` | first press: open the window; already open: commit the current best; no candidates: commit |
| `↓` | open the window; already open: next page (ten) |
| `←` `→` | move the candidate cursor along the composing buffer |

Ten per page, because the keyboard has exactly `1234567890` to point at. **Space is
therefore not a composition key** (see `keyboard.ts`: both keyboard layouts deliberately map
space to no component) — a first tone needs no key, and a syllable closes naturally at the
next syllable's initial key or tone key.

**★ Why space is "open first, then commit" rather than "commit, or page" (changed 2026-10)**

Originally it was "if the window is closed, commit; if open, page". Two problems:

1. **The second candidate was unreachable** — someone wanting the 2nd candidate 「助益」 for
   `5j4u4` (ㄓㄨˋ-ㄧˋ) pressed space and got only 「注意」. They had to **already know** to
   press `↓` to see the list.
2. **The most-pressed key was doing paging** — space is the key everyone uses to "accept";
   making it scroll a list nobody asked to scroll is something all four shells agreed to
   avoid (see the comment in `windows/src/router.cpp`).

With "open first, then commit", space **still ends in acceptance**, just not on the first
press.

**Known cost**: the most frequent action — finish and commit — went from one space to two.
That is a deliberate trade-off, recorded here so whoever wants to change it again knows what
they are standing on.

**★ Shared vector coverage (fixed 2026-10)**: `tools/routing-vectors.tsv` exists so that
"change the rule here, all four go red together". **Originally only the macOS test actually
read it** — Windows and Android had hard-coded assertions, so in the 2026-10 space-key
change those two assertions were edited by hand, **and they never went red on their own**.

Now three sides read the same file:

```
macos/Tests/Router/main.swift          (already did)
windows/tests/test_router.cpp          (since 2026-10, path passed in by windows/build.sh)
android/.../RouterTest.kt              (since 2026-10)
```

**Connecting it immediately caught two existing defects**, which is exactly what the guard is
for:

| Defect | Effect | Fix |
|---|---|---|
| `\b` eaten by the IME when not composing | macOS and Android's backspace **deleted nothing** when not typing | add a `composing` gate |
| `↓` eaten mid-composition when there are no candidates | same — a key needlessly swallowed | add a `hasCandidates` gate |

**Two of the vectors themselves were wrong** (`\b composing=0` written as `Backspace`,
`\v composing=1` written as `OpenCandidates`), also corrected to `Pass` / with the candidate
condition.

**★ There is still a gap**: the repository has **no Windows CI** (only harmonyos / linux /
macos / pages workflows), so the Windows vector only runs locally via `build.sh --run`.
Android likewise — its workflow only builds the APK, it does not run unit tests.

### Candidate ordering

All three orderings are **by word frequency**; the difference is only whether to group first.
Within each group it is frequency order.

When the engine picks wrong (481 of 5,000 samples), which page the right character falls on:

| Ordering | page 1 (1-0) | page 2 | page 3 | never reachable |
|---|---|---|---|---|
| **`same-span-first` (default)** | **99.8%** | 99.8% | 99.8% | 1 |
| `longest-first` | 99.8% | 99.8% | 99.8% | 1 |
| `frequency` (pure frequency) | 55.9% | 87.3% | 95.0% | 1 |

Pure frequency ordering has a very specific problem: **a common single character always
beats its own rare word**. For `ㄔㄨˋ-ㄕㄥ` the candidates are

```
frequency:       1.處  2.觸  3.畜  4.矗  5.畜生  6.絀  7.畜牲 …
same-span-first: 1.畜生  2.畜牲  3.處  4.觸  5.畜  6.矗  7.絀 …
```

The user typed two syllables and pressing `1` gave 「处」. The default ordering puts "the
homophone rivals that span the same range as the word the engine itself chose" first, and
the rest by frequency — this guarantees the **first page always contains the sentence shown
on screen** (otherwise the UI contradicts itself), while in long buffers it does not push a
rare whole-sentence word to the front the way `longest-first` does.

Pure frequency ordering is kept as an option: it is the project owner's stated convention,
and its cost should be **measured** rather than assumed away.

## Personalisation: the user dictionary and learning

No matter how large the corpus, `遺臣` and `一陳` still have exactly the same reading. The
only thing that can separate them is **knowing which one this user types**.

### Design

Learning is keyed on "reading → word". The user's knowledge is added on top of the language
model score as a **log10 bonus**:

```
final = lmScore + userBonus
```

Each +1.0 means "ten times more likely than the model originally thought". The bonus has two
layers:

1. **A floor that never decays to zero.** Every tier is above 1.5. A character the user
   deliberately chose should keep beating the model's default for that reading — libchewing
   takes the same position (it stores user frequencies in the millions precisely so that
   `max(built-in, user)` always resolves to the user's word). A bonus that decays to 0 means
   "in a month we forget your correction", and that is not what "teaching a word" means.
2. **Keep the highest tier for a `firstSeen` window**: a word taught today keeps its highest
   bonus for `recentDays` even if it is not used again immediately — one correction should
   not quietly fall behind a week later.

### Only an explicit choice counts as learning

`commit()` does **not** record by default (`learnFromCommit: false`).

This is a deliberate decision, not an oversight: when a user accepts the homophone the engine
picked automatically, they may be endorsing it, or they may not have noticed. Learning from
that **locks in the mistakes the user is least likely to notice**. An explicit choice
(`choose()` / `chooseAt()` / `selectCandidate()`) is unambiguous evidence of intent, and is
always learned.

### Measurement (5,000 samples, simulated "the user corrects once")

| Metric | Before | After |
|---|---|---|
| top-1 accuracy | 90.38% | **99.54%** |
| reading accuracy | 100.00% | 100.00% |
| homophone ties | 480 | 21 |
| word loses to per-character decoding | 1 | 2 |

- taught **492** words
- fixed **464** cases
- regressed **6** cases, of which **5 are unavoidable collisions in the test set itself**
  (the same reading sampled twice, wanting two different words — the user cannot want both),
  and **1 is a real side effect** (see the limitations below)

```
$ node engine/bench-learn.mjs 5000
```

## Test strategy

`engine/test/` has 65 items, all of them "strings a Taiwanese user would really type":

| File | Behaviour pinned |
|---|---|
| `engine.test.ts` | `su3cl3` → 你好, `ji394su3` → 我爱你 (and not 「我奈以」), `w96j0` → 台湾, `rupwu0` → 今天, `su3c` → 你 + pending `[c]`, backspace step-by-step, asserts a multi-character word was really used (score > -9), Eten layout |
| `engine.test.ts` (order) | `jptjp6` → 温纯 (not ㄔㄨㄣ-ㄨㄣˊ), `j0420` → 万丹 (the tone does not move), `2k7` and `72k` both → 的, a bare tone key forms no syllable |
| `candidates.test.ts` | ten per page, space pages to the end, `selectCandidate` 1–10 and out of range, cursor movement, **the sentence the engine picked is always on page 1**, pure frequency ordering is indeed descending |
| `userdict.test.ts` | bonus tiers and decay floor, reinforcement and cap, plain-text round trip, 「畜牲」/「畜生」 teaching flip, **a word the model has never seen can be typed**, commit does not learn by default, promotion does not override the user's choice |

## Evaluation (`engine/bench.mjs`)

Unit tests pin individual cases; the benchmark measures overall quality. Over 5,000 sampled
readings:

| Metric | Value | Meaning |
|---|---|---|
| top-1 exact accuracy | **83.22%** | the auto-picked word equals the sampled word |
| reading accuracy | **100.00%** | the output "reads back" to what was typed |
| of which homophone ties | 480 | same reading, different characters |
| of which word loses to per-character decoding | 1 | the dictionary has the word, yet it lost to per-character |
| KSPC | 2.986 | keys per character produced |
| decode per example | 241.5 µs | including test-harness overhead |

### What the remaining 481 cases are

**480 are homophone ties**, 1 is a word losing to per-character decoding:

```
ㄔㄨˋ-ㄕㄥ       want 畜牲   got 畜生
ㄕㄣ-ㄔˋ        want 申飭   got 申斥
ㄐㄧㄣˋ-ㄌㄨˋ    want 近路   got 進路
ㄧㄢˇ-ㄙㄜˋ     want 演色   got 眼色
ㄐㄧ-ㄡˇ        want 奇偶   got 九      ← the segmentation itself differs — see Known limitations
```

The reading is completely correct; it is a **word-choice** problem. Among 5,000 samples
**there was not one real decoding failure** (`usedFallback` was never triggered).

**This sets the roadmap priority**: there are two ways to push accuracy higher — a
bigram/context model (libchewing-data v4 has Bopomofo-specific bigrams, see
[04](04-data-and-licensing.md)), and **letting the user choose** (`bench-learn.mjs`
measured: after teaching 492 words, top-1 reaches 99.54%). No dictionary size will resolve
homophones; one page of candidates will.

### How `reading accuracy` is computed (and why it is provable)

It is not comparing the output string against the dictionary (that would misjudge: `負色` is
`ㄈㄨˋ`+`ㄙㄜˋ` composed from two single-character nodes, not a dictionary entry, yet it
really does read as `ㄈㄨˋ-ㄙㄜˋ`). Instead it uses the engine's own exposed `usedFallback`:

> If no node on the best path is a fallback node, then every node on the path is a
> dictionary entry "whose reading matches the syllables it covers", so the output
> **necessarily** reads back to the input. This is a structural guarantee, not a sample
> estimate.

### What this evaluation cannot prove

The samples come from the language model itself; the model is both the answer key and the
solver. So:

- ✅ you can say: decoding is structurally correct, with no regressions
- ❌ you cannot say: it beats 自然輸入法, or that 90.38% is a real first-choice rate

A real number needs a corpus of "what users actually type + the intended characters", which
does not exist yet. Building that corpus is itself a thing that should be done (see
[05](05-roadmap.md)).

**Implemented**: simplified/traditional conversion (the table in
[09](09-zhuyin-vs-pinyin.md), three ways to toggle).

**Not yet implemented**: association suggestions, numeric quick input, cloud sync (M8).
**Quick input** has engine and browser-demo support (2026-11-06); shell packaging has not
picked up that file yet — trade-offs and progress in
[10-shortcuts-design.md](10-shortcuts-design.md).

**The symbol table is done** (2026-11): each of the five shells and the browser demo has one
page of full-width punctuation. There is one table, in `core-rs/src/symbols.rs`; the demo
uses `engine/src/symbols.ts` (it has no C ABI to ask — that is why it exists), and
`core-rs/tests/symbols.tsv` cross-checks the two.

## Omitted tones

Bopomofo users mostly do not type tones. The index is keyed on "syllable + tone", so a
toneless syllable was not in it and the last syllable just hung there — `su` showed `[ㄋㄧ]`
and nothing could be committed.

**Implemented (2026-11)**: when the **last** syllable has no tone, expand it into the four
tones and let the language model pick (`su` → ㄋㄧˇ → 你; `ji394su` → 我愛你). A toneless
medial syllable is closed by the next syllable's initial key and read as first tone.

Why only the last syllable: expanding everything grows candidate combinations by a factor of
4 per syllable. It was tried — the test suite went from 2.1 s to 38.5 s, and in existing
scenarios 「溫純」 became 「文純」, which is not an improvement.

## Known limitations

1. ~~**Hsu and Eten 26-key layouts unsupported.**~~ **Supported (2026-10).** The engine now
   has seven layouts: Daqian, Eten, Hsu, Eten 26-key, IBM, Jingye, Shentong. The tables are
   not hand-copied — `research/tools/import-mcbopomofo-layouts.mjs` reads the authoritative
   tables out of the reference implementation (McBopomofo, MIT) and emits both a TypeScript
   and a Rust copy (`--ts` / `--rust`), and `core-rs/tests/fixture-layouts.tsv` compares the
   two line by line (seven layouts, 56 rows).

   The original text claimed these two layouts "need a **stateful** editor", and **that
   judgement was wrong**: a multi-component key (in Hsu, `l` is simultaneously ㄌ/ㄥ/ㄦ) needs
   no state machine — the segmentation search already expands every key into all component
   combinations and hands them to the inventory and grammar checks. Of the two corrections the
   reference implementation does during composition, one (ㄥ alone → ㄦ) is naturally covered
   by this search (`lf` → ㄦˇ → 爾); the other (ㄍ+ㄧ → ㄐㄧ) was not ported: that is a
   convenience for pinyin muscle memory, and the correct Bopomofo keys `j` `e` are right
   there.

   The example in the original text **does not hold either**: Hsu's ㄑ is on the `v` key, and
   `vuj` directly gives ㄑㄩˋ → 去.

   **How the shells pick a layout** (2026-10): both Windows shells read `layout =` in
   `pingzhu.ini`; the Linux addon reads `~/.local/share/fcitx5/pingzhu/layout`; macOS has a
   「鍵盤布局」submenu in the input method menu; Android has a Spinner on the settings page;
   the browser demo has a selector above the keyboard. HarmonyOS has no settings screen and
   the function row cannot fit a seventh key, so its entry is a **long press** on the
   「繁／簡」 key (seven layouts, the current one ticked), written to `filesDir/layout`. At
   this point all six front-ends have it.

   That Android step exposed a real problem: the key faces were **another copy** of the layout
   (`Layout::Standard` hard-coded in JNI), so after choosing Hsu the engine decoded as Hsu
   while the keyboard drew Daqian — every key showed something other than what it meant. Now
   the layout name is passed from the settings page all the way to wherever the key faces are
   drawn.

2. **Candidates are only looked up within "the chosen segmentation".** This is currently the
   most concrete functional gap, with a specific case:

   ```
   keys ru.3    ㄐㄧ-ㄡˇ (奇偶) and ㄐㄧㄡˇ (九) are the same keystrokes
   the engine picked the more frequent ㄐㄧㄡˇ → candidates are 九 久 酒 糾 灸 玖
   「奇偶」 will never appear, because it needs the other segmentation
   ```

   The fix is to merge the candidates of the top K segmentations into one window. It triggers
   once in 5,000 samples (0.02%) — not urgent, but it is a wall a real user will hit.

3. **Learning affects paths globally.** Learning is keyed on "reading → word", but decoding is
   a global optimisation, so teaching one word can change the segmentation of another
   composing buffer. Measured (after teaching 492 words), 1 of 5,000 cases:

   ```
   after teaching 「郵資」 for ㄧㄡˊ-ㄗ
   keys u.6yj/ (ㄧㄡˊ-ㄗㄨㄥ) become 郵資|翁 instead of 遊蹤
   ```

   This is inherent to global decoding, not an implementation error; fixing it properly needs
   "segmentation-aware learning".

4. **No bigram.** Currently only each entry's own log probability — no "the previous word
   affects the next" model. libchewing-data v4 has Bopomofo-specific bigrams (see
   [04](04-data-and-licensing.md)); that is a future upgrade point.

5. **No priority table for polyphonic characters.** Polyphones are left entirely to the
   language model at segmentation time; the Ministry of Education's priority order in
   《一字多音审订表》 (`research/04` §3.5) has not been imported.

6. **The dictionary covers only traditional characters.** Simplified output needs OpenCC
   (Apache-2.0).

7. **The learning bonus constants are a design choice, not derived.** `UserDictionaryOptions`'
   `bonusNew` / `bonusRecent` / `bonusMid` / `bonusOld` are "reasonable but never validated
   on real users". Tuning them needs real typing data, which does not exist yet.
