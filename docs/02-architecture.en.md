# 02 · Architecture decisions

> This file records *why it is built this way*, not just what was built. Every decision
> carries the option that was rejected, and the reason it was rejected.

## Decision 1: write the decoder, not a RIME wrapper

**Rejected: ship a RIME schema.** This is the usual approach in the Taiwanese community and
it is by far the cheapest: write one `bopomofo.schema.yaml`, then use Weasel on Windows,
Squirrel on macOS, Trime on Android and fcitx5-rime on Linux. Two weeks of work and you
have "all five platforms".

Why not:

1. **It cannot reach HarmonyOS.** Of the four target platforms, HarmonyOS has no RIME
   front-end, and its IME framework only accepts an `InputMethodExtensionAbility` written
   through the official IME Kit — an ArkTS component you have to write yourself. If a native
   shell has to be written anyway, there is no reason to outsource the engine behind it.
2. **The licence is contagious.** librime itself is BSD-3-Clause (permissive), but **all five
   official front-ends are GPL-3.0** (weasel, squirrel, trime, ibus-rime). Shipping on them
   would make the whole product GPL-3.0. This project wants a permissively licensed core that
   can be embedded, so it cannot stand on that chain.
3. **RIME's Bopomofo is not native Bopomofo.** In `rime-bopomofo`, `translator.dictionary`
   points at `terra_pinyin` — a *Hanyu Pinyin* dictionary — and `zhuyin.yaml` spells the pinyin
   back into Bopomofo. That path detours around Bopomofo's polyphonic characters, neutral
   tone and erhua, and debugging means crossing two layers of conversion.
4. **Control.** Candidate ordering, learning behaviour, simplified/traditional conversion and
   the symbol tables are exactly where an alternative input method competes. None of that can
   be expressed from behind a schema.

**Compatibility kept:** emitting a RIME schema *as an extra* later is not ruled out, so that
existing RIME users can benefit from this project's dictionary and ordering. That would be an
addition, not the foundation.

## Decision 2: the core must expose a C ABI, and touch no platform API

Every input-method framework wants roughly the same thing:

```
key → [engine] → syllables in progress + best sentence + candidate list → the shell draws it
```

| Platform | Entry point | What is required |
|---|---|---|
| Windows TSF | `ITfTextInputProcessor` | a set of COM interface implementations (in-proc DLL) |
| macOS IMK | `IMKInputController` + `IMKServerInput` | an Objective-C/Swift class |
| Android | `InputMethodService` | a Service subclass |
| HarmonyOS | `InputMethodExtensionAbility` | an ArkTS ExtensionAbility |

Four different languages, memory models and threading models — but **the same interface
shape**. So the core's contract is their least common denominator:

```
engine_feed_key(key)      → new state
engine_backspace()        → new state
engine_candidates()       → candidate array
engine_commit()           → output string
engine_reset()
```

That contract is expressed in C, so any language can bind it:

| Platform | How it binds |
|---|---|
| Windows TSF | links the C ABI directly (C++ shell) |
| macOS IMK | Swift Package Manager wrapper, or C interop directly |
| Android | JNI (Kotlin shell) |
| HarmonyOS | NAPI (ArkTS shell calls C/C++) |

**Rejected: Flutter.** An input method is not "draw a keyboard". On Android it *must* be an
`InputMethodService` (Flutter can only be a View inside one); on Windows it *must* be a TSF
COM component (Flutter cannot register as a text service); on macOS it *must* be a native
`IMKInputController`. Flutter can do the keyboard UI — the one part every platform already
has a native answer for. It would add startup cost and memory, and remove none of the native
shells.

**Rejected: Electron / WebView.** Same reasoning, plus input methods are extremely sensitive
to latency; another JS bridge buys nothing.

**Rejected: Kotlin Multiplatform.** Fine for Android, but KMP has no usable output form for
Windows TSF or macOS IMK (Kotlin/Native has no TSF or IMK bindings), so it would become "KMP
for Android, something else for the other four" — one more stack to maintain.

## Decision 3: TypeScript reference first, Rust after

`engine/` in this repository is a **TypeScript reference implementation**, not the shipping
form.

Why it came first:

1. **Verifiable with zero build cost.** Node 24 strips types natively, so
   `node engine/cli.ts su3cl3` just runs — no compiler, no dependencies, no CI. "Does the
   engine work at all" could be answered by anyone on day one, instead of waiting for a Rust
   toolchain.
2. **Algorithm before language.** The hard part is segmentation and the reading-grid score
   (see [06](06-engine-design.md)). That logic is fastest to write and easiest to debug in
   TS, and 11 tests pin its behaviour.
3. **The port has an acceptance criterion.** The Rust version is correct when it produces the
   same output for the same input — and the test cases already existed.

The Rust version is the **shipping form**, and it was **completed at M3** (`core-rs/`). Four
supporting facts:

1. crates.io already has `chewing` 0.14 (a Rust rewrite of libchewing), which shows a Rust
   core in an input-method setting is viable — and it ships both a C API and an official
   Swift Package.
2. **The one empirically proven cross-platform input-method architecture is "C/C++ core +
   native shells"** (librime → Weasel / Squirrel / Trime / fcitx5-rime). Rust + C ABI is
   **equivalent** inside that architecture — same risks, better language.
3. **One difference to remember:** HarmonyOS **has no Rust target**. The HarmonyOS side still
   needs a hand-written NAPI bridge to the C ABI. That does not change the architecture, but
   it is known M7 work.
4. **The port is not faster** (14.6 µs vs 13.2 µs for TS, measured 2026-10-11), and that is
   not a problem: Rust's value is being embeddable in someone else's process (TSF is an
   in-proc DLL), not speed. See [core-rs/README](../core-rs/README.md).

**Rejected: start in Rust.** Environments without `rustc` need a toolchain installed first,
and the algorithm was still moving; a compile—test loop slows down exploration. The language
choice should not gate algorithm validation.

**Rejected: ship TypeScript only.** Without a C ABI it cannot be bound into TSF, IMK, JNI or
NAPI — six shells. And using Node as the runtime would make every input-method instance carry
a VM's startup time and memory.

## Decision 4: the language model is plain-text TSV, not a binary format

`data/bopomofo-lm.tsv` is plain text: `reading<TAB>word<TAB>log10 probability`, 6.4 MB,
170,145 lines.

Why:

1. **Auditable.** A user can `grep` it to see "why did my input method pick this character".
2. **Portable.** The Rust version, the ArkTS version and any future version read the same
   bytes — no format negotiation.
3. **Diffable.** Dictionary updates show up as diffs in git rather than "binary file changed".
4. **The cost is acceptable.** Reading 6.4 MB of plain text takes 249 ms, once, at startup; the
   decoding hot path is 13.2 µs per key. If memory ever becomes tight, generate a sorted binary
   index *in addition* — the TSV would still serve as the specification and the fallback.

## Decision 5: segmentation and character selection are scored jointly

The full derivation is in [06-engine-design.md](06-engine-design.md). One sentence:

> `ji394su3` can legitimately segment as 「我愛你」, and it can also segment as 「我奈以」.
> Any "segment first, then choose characters" design throws away the right answer in step
> one, because both segmentations look equally plausible at that stage.

## Decision 6: permissive core + self-written shells

| Layer | Licence | Why |
|---|---|---|
| This project's code | **MIT** | consistent with the upstream data licence, compatible with GPL-2.0-only, lowest contribution barrier |
| Language model data | MIT (derived from McBopomofo) | upstream is MIT; it cannot and need not be relicensed |
| Platform shells | MIT, following the project | no GPL shell, no contagion |

### Why MIT and not Apache-2.0

The project started on Apache-2.0 and moved to MIT. The reasons are concrete, not a
preference:

| Consideration | Apache-2.0 | MIT |
|---|---|---|
| Patent grant | ✅ explicit (§3) plus a retaliation clause | ❌ not mentioned |
| Marking modifications | must state changes (§4b), NOTICE mechanism | none |
| **Compatible with GPL-2.0-only** | ❌ **incompatible** | ✅ compatible |
| Compatible with GPL-3.0 | ✅ | ✅ |
| Consistency with upstream | the data is MIT, so it becomes dual | ✅ one licence for the whole thing |
| File length | 202 lines | 21 lines |

The deciding factor is **compatibility**: `chewing/chewing-editor` is **GPL-2.0**, and
`ibus-chewing` in the Linux ecosystem is GPL-2.0 as well. If any code is ever taken from those
projects, Apache-2.0 blocks it and MIT does not.

(Note: libchewing itself is **LGPL-2.1-or-later**, which can be taken under LGPL-3.0 and is
therefore Apache-2.0 compatible — it is not the problem. The problem is its GPL-2.0-only
neighbours.)

**The one thing lost is the patent grant.** The assessment: Chinese input-method patents from
the 1990s–2000s (including the era of 自然輸入法's 脈絡會意法) have expired under the 20-year
term; and the techniques used here — Viterbi decoding over a reading grid, n-gram language
models — have academic prior art going back to the 1980s–90s. Practical risk is low.

**If an enterprise adoption ever needs it** (corporate legal usually prefers Apache-2.0's
patent terms), this can be re-evaluated; but note that already-published versions (v0.1.0) are
Apache-2.0, and recipients' rights to those versions do not disappear when the licence changes
later.

**Landmines deliberately avoided** (details in [04](04-data-and-licensing.md)):

- no GPL-3.0 RIME front-ends (weasel / squirrel / trime / ibus-rime)
- no static linking of LGPL-2.1 libchewing without a replacement mechanism
- no datasets with **no licence file** (no licence = all rights reserved; e.g. CWN,
  moedict-data, bpmfvs)
- the Ministry of Education dictionaries are CC BY-**ND** 3.0 TW (no derivatives), so they
  cannot be converted to simplified characters or adapted
- 繁化姬 is a closed service with restrictive terms; simplified/traditional conversion always
  goes through **OpenCC (Apache-2.0)**

## Decision 7: the order the shells were built in

| Order | Platform | Why |
|---|---|---|
| 1 | Windows TSF | largest user base, and Microsoft's official samples are MIT — a legitimate reference |
| 2 | Android | biggest gap (commercial competitors are entirely absent), and `InputMethodService` is the simplest of the four frameworks |
| 3 | macOS IMK | the other desktop mainstay; the community already has McBopomofo (MIT) to compare against |
| 4 | HarmonyOS | the largest technical unknown — prove feasibility before scheduling |
| 5 | Linux | the ecosystem is ready (fcitx5 addon), low cost but few users, optional |

The order is not "easy first" — it is **user value ÷ unknowns**. Windows and Android have
close to zero unknowns; HarmonyOS has the most, so it gets research before scheduling.
