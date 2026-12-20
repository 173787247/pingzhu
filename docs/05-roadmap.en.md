# 05 · Roadmap: from a working engine to a five-platform product

> Estimates assume one full-time engineer familiar with the platform. These are engineering
> estimates, not promises.

## Done

### M0 · Decoding engine ✅

- Daqian and Eten keyboard tables (transcribed from authoritative sources and tested)
- syllable segmentation (enumerate every legal split, including the "half typed" state)
- reading grid + Viterbi joint scoring
- candidate list, manual selection, commit/backspace
- 11 tests, all passing
- performance: 13.2 µs per key

**Risk**: none. Delivered.

### M1 · Data pipeline ✅

- decoded a readable Bopomofo dictionary from McBopomofo's packed encoding
- 170,145 entries / 131,048 readings / 1,413 legal syllables
- clean-up rules (MACRO pseudo-entries, candidate cap)
- the licence chain recorded in NOTICE

**Risk**: none. Delivered.

## The remaining milestones

### M2 · Personalisation ✅

- user dictionary: a **log10 bonus** added on top of the language model score,
  `final = lmScore + userBonus`
- the bonus has a floor that never decays to zero (above 1.5), and keeps the highest tier for
  a `firstSeen` window
- **only an explicit choice counts as learning**; `commit()` does not record by default
  (reasons in [06](06-engine-design.md))
- plain-text persistence — greppable, hand-editable, diffable
- candidate window: ten per page (`1234567890`), space pages, `←→` moves the cursor

**Measured** (`node engine/bench-learn.mjs 5000`, simulating "the user corrects once"):

| Metric | Before | After |
|---|---|---|
| top-1 accuracy | 90.38% | **99.54%** |
| homophone ties | 480 | 21 |

492 words taught, 464 cases fixed; 6 regressed (5 are unavoidable collisions in the test set
itself, 1 is the known "learning changes the global path" side effect, 0.02%, recorded in
[06](06-engine-design.md)).

**This proved M2's core proposition**: homophones do not need the model to guess right;
"taught once, remembered" is faster.

### M3 · Rust core + C ABI ✅

- `core-rs/`: syllable model, keyboard, dictionary, reading grid, user dictionary, input
  engine, C ABI
- `include/pingzhu.h`: the only interface the shells need to read
- **the verification is the point of this milestone**: the TypeScript version is the
  specification; `tests/differential.rs` replays 1,529 real keystroke strings exported from
  the reference implementation and compares composing / sentence / score / usedFallback /
  segmentation / first candidate page item by item
- mutation testing confirms the green is meaningful (turning off promotion → 20+ mismatches)
- a pure-C smoke test: a C program drives the engine through the C ABI and gets 你好 / 我愛你 / 萬丹

**One honest result: the port is not faster.** 14.6 µs vs 13.2 µs (measured 2026-10-11), the
same order of magnitude. Rust's value is **being embeddable in someone else's process** (TSF
is an in-proc DLL, IMK is an app bundle, Android/HarmonyOS need a `.so`), not speed. It is
three orders of magnitude from the 10 ms experience threshold, which is why micro-optimisation
is deliberately skipped.

### M4a · Windows portable shell ✅

tray resident + `WH_KEYBOARD_LL` global hook + candidate window + `SendInput` injection.

- key routing is a **pure function with no `<windows.h>`**, so it can be tested headlessly
- the engine is loaded with `LoadLibrary`; an ABI mismatch gives a readable error instead of a crash
- cross-compiled from WSL with MSVC (`windows/build.sh`)

**Verified**: the native Windows `pingzhu-router-test.exe` (key routing) and
`pingzhu-engine-test.exe` (driving the engine through the real DLL: 你好 / 我愛你 / 萬丹 /
learning).

**That integration test caught a real defect**: `engine_create` did not attach a user
dictionary — it was only attached when the file already existed. **A fresh install could never
learn.** Fixed.

**What it cannot do**: it is not TSF, so it does not appear in the language bar and cannot
type into elevated (administrator) windows (UIPI).

### M4b · Windows TSF shell ✅

What was actually done exceeded the estimate, and took longer than the estimate — but **the
risk estimate was right** (originally marked "high").

| Item | Description | Status |
|---|---|---|
| core interfaces | `ITfTextInputProcessorEx`, `ITfThreadMgrEventSink`, `ITfKeyEventSink`, `ITfCompositionSink` | ✅ |
| composition | `ITfContextComposition` edit sessions; text written into the document itself | ✅ |
| display attributes | `ITfDisplayAttributeProvider`: dotted underline under the composing Bopomofo | ✅ |
| candidate window | custom-drawn (TSF provides no candidate UI), positioned at the caret via `ITfContextView::GetTextExt` | ✅ |
| installer | COM registration + CTF language profile + `InstallLayoutOrTip` + uninstall | ✅ |
| language bar button | `ITfLangBarItemButton`: shows the current script, left-click toggles, right-click menu | ⚠️ see below |
| diagnostics | `pingzhu-tsf.log`: host process name, engine load result, whether keys arrive | ✅ |
| upgrade mechanism | the TSF DLL filename carries a version (Windows locks a loaded DLL) | ✅ |

**The real cost of this section was almost entirely "cannot find the cause", not "cannot
write it".**

Six failures, each with the symptom "the user says it does not work" while the code looked
completely correct:

1. **the data directory was one level off** — the engine wants `<dir>\bopomofo-lm.tsv`, the
   service passed the DLL's directory, and the model was in `<dir>\data\`. Engine load failed →
   every key passed through untouched. **No error message at all.**
2. **the log was always empty** — `_wfopen(..., "ccs=UTF-8")` opens a *wide* stream, and
   `fprintf` of narrow bytes silently writes nothing. **A log that is blank exactly when it is
   needed is worse than no log.**
3. **changing the setting had no effect** — the settings code sat after
   `if (engineTried_) return;`. The engine only needs loading once; **settings do not**.
4. **digits treated as digits** — all ten digit keys are Bopomofo keys, and several are
   initials. Requiring "already composing" before a digit may compose made every word starting
   with ㄅㄉㄓㄚㄞㄢ untypable.
5. **the language bar button would not add** — the `GUID_TFCAT_TIPCAP_UIELEMENTENABLED`
   category registration was missing. TSF treats a service that does not say it has UI as
   having no UI to offer; `AddItem` returns `E_FAIL`, **and the error code explains nothing**.
6. **the test passed but tested the wrong thing** — three times: the log printed a sentence
   that is always true; the test read an old binary from packaging time; the test went through
   the registry so it tested "the registered DLL" rather than the one named on the command
   line.

**The common shape**: the failure is **silent**. No crash, no exception, no error message —
just "the user says nothing happens" and "the code looks right".

**Lesson**: the real output of this work is not only the TSF shell but also `pingzhu-tsf.log`
— **turning silent failure into visible failure**. The first four problems were all located
through it.

**Known limitation**: the language bar button is rejected by `AddItem` (`E_FAIL`) in some
environments. After registering the `UIELEMENTENABLED` category this is still awaiting
real-device confirmation. **`Ctrl+Alt+S` is the reliable path that does not depend on the
language bar.**

### M4c · Simplified output and settings (not originally planned)

| Item | Description |
|---|---|
| simplified/traditional conversion | OpenCC table (Apache-2.0), conversion at the output boundary, traditional internally throughout | ✅ |
| toggle | `Ctrl+Alt+S` hotkey / language bar button / `pingzhu.ini`, all three write the same file | ✅ |
| the frequency-weighted efficiency argument | `docs/09`: Bopomofo needs about 4–5% fewer keystrokes than pinyin, and the saving is in character choice, not spelling | ✅ |

### M5 · macOS IMK shell — ✅ shell done, not notarised

**Status 2026-10: `macos/build.sh` builds the `.app`; CI (`macos.yml`) builds, installs and
asks the system "did you accept it" on a real macOS runner, then packages and uploads; routing
and engine are verified by `Tests/Router` against the shared vectors.**

**Not done**: Developer ID signing and notarisation ✗ (needs an Apple developer account — a
governance problem), so **there is no macOS artefact in the current release** ✗ — anyone who
wants it has to build it themselves ✗.

And building it yourself does not help either: measured on GitHub's macOS 14.8.9 / 15.7.9 /
26.6.2 runners in 2026-10, **neither ad-hoc nor "self-signed + local trust" is listed by the
system** ✗ (`spctl -a` returns `rejected` for all of them). Reproduction in
`.github/workflows/macos-signing-probe.yml` and [macos/README.md](../macos/README.md).

**Below is the plan from before starting; kept.**

| Item | Description |
|---|---|
| core interfaces | `IMKInputController`, `IMKServer`, the `tsInputModeListKey` Info.plist key |
| candidate window | custom-drawn |
| signing | Developer ID + notarisation (an IME cannot be sandboxed; needs explicit explanation) |
| reference | McBopomofo (MIT) |

**Risk**: medium. IMK is relatively stable and there is an MIT peer to compare against.
**Note**: the relationship between macOS sandboxing and input methods had to be confirmed
early (Mac App Store restrictions on IMEs).

### M6 · Android shell — ✅ done, shipped in releases since v0.10.3

**Status 2026-10: the Android APK is one of the official release assets (since v0.10.3),
signed with this project's own certificate (`CN=PingZhu, OU=PingZhu, O=PingZhu,
L=Shanghai, C=CN`), not the Android debug key; the key is not in the repository. Candidate
row, paging and selection were verified on the emulator.**

**Not done**: only verified on the emulator ✗ (real devices and OEM differences unconfirmed);
not published on Google Play ✗.

**Below is the plan from before starting; kept.**

| Item | Description |
|---|---|
| core interfaces | `InputMethodService` + a custom keyboard View (`CandidatesView` is deprecated, so the candidate row is custom-drawn) |
| keyboard layout | 37 Bopomofo keys + tone keys; portrait phones need a compact design (**design** work, not engineering) |
| JNI | the Rust core through JNI |
| distribution | Google Play (the input-method category needs a data-safety form) |

**Why worth prioritising**: commercial competitors are **entirely absent** on Android (see
[01](01-competitive-analysis.md)), and `InputMethodService` is the simplest of the four
frameworks. **This is the highest return-on-investment section.**

**Risk**: low–medium. The main risk is input-method UI usability, not technology.

### M7 · HarmonyOS NEXT shell — ✅ verified on a real device

**2026-09-27 on HUAWEI Mate XT (HarmonyOS 6.1, API 20): `su3cl3` → 你好, the characters
reached the notes app.**

Full path: HarmonyOS keyboard → ArkTS → NAPI → Rust core → decode →
`InputClient.insertTextSync` → notes app.

**Below is the feasibility research from before starting; kept.**

**Verified conclusion**: the framework **explicitly supports third-party input methods**
(official text says "for … third-party input method applications"; `hdc shell ime -e <bundle>`
explicitly supports enabling a third-party input method; and an official sample app
**KikaInput** exists). **Technically feasible.**

**The real limit is governance, not the API**:

| Limit | Source | Effect on this project |
|---|---|---|
| basic access mode **forbids network interaction** | official "constraints" text | cloud dictionaries not viable — we do not do them anyway, **no effect** |
| stricter later: isolated sandbox, no child processes, limited IPC | same | the core must be **in-process** — our C ABI already is, **no effect** |
| some capabilities system-IME-only (`12800010`) | API docs | a few advanced features unavailable, **acceptable** |
| signing / AGC / **sideloading** / store qualification | **[to check]** | **this is the real unknown** |

**Validation plan (two weeks)**:

1. **First check whether AppGallery already has a third-party Chinese input method**
   (Sogou / Baidu / iFlytek HarmonyOS builds). That answer decides everything: if one exists
   and can be set as default → commercial viability confirmed; if really none → first-mover
   chance.
2. Build a minimal `InputMethodExtensionAbility` with DevEco Studio and have it listed as a
   selectable input method on a real device.
3. Hard-code a tiny dictionary in ArkTS and type 「你好」.
4. Confirm NAPI can load the shipped C ABI static library.

**Success** → M7 is funded. **Failure** → fall back to "open the engine and dictionary to
HarmonyOS developers" and do not build a shell for it.

**Risk**: unknown (downgraded from "unknown unknowns" to "four known questions"), which is
why **it is not scheduled yet**.

See [03-platform-matrix.md](03-platform-matrix.md).

### M8 · Value-add features (ongoing)

Ordered by "what users complain about or ask for most", not by implementation difficulty:

| Priority | Feature | Against 自然輸入法 |
|---|---|---|
| 1 | simplified/traditional conversion (OpenCC) | ⭐ one-click simplified |
| 2 | symbol table and smart punctuation pairing | ⭐ 48 built-in symbol sets |
| 3 | common words / long-sentence suggestions | ⭐ long-sentence suggestions |
| 4 | Hsu, Eten 26-key layouts | supports Hsu / Eten 26 |
| 5 | numeric quick input (Chinese numerals, thousands separators, dates) | ⭐ numeric quick input |
| 6 | English suggestions | ⭐ English suggestions |
| 7 | polyphone priority (Ministry of Education 《一字多音審訂表》) | internal character-choice quality |

**Explicitly not doing**: cloud sync (the privacy risk and operational cost are not worth
it; use file export/import instead), an account system, any form of online activation.
**Those are exactly the source of the competitor's support burden (see
[01](01-competitive-analysis.md) §5).**

## Milestone summary

| Milestone | Estimate | Cumulative | Risk |
|---|---|---|---|
| M0 engine | ✅ | — | — |
| M1 data | ✅ | — | — |
| M2 personalisation | ✅ | — | — |
| M3 Rust core | ✅ | — | — |
| M4a portable | ✅ | — | — |
| M4b Windows TSF | ✅ done | about 13 hours (estimated 4–6 weeks) | **high** (estimate was right) |
| M4c simplified output | ✅ done | — | low |
| M5 macOS IMK | ✅ shell done | — | medium → **not notarised** (release blocked on an Apple account) |
| M6 Android | ✅ done and released | — | low–medium (no real-device check yet) |
| M7 HarmonyOS | ✅ real-device verified | — | governance (signing / store) unresolved |
| M8 value-add | ongoing | — | low |

**A pragmatic ordering suggestion**: M2 → M3 → M6 (Android first: biggest gap, lowest risk)
→ M4/M5 (desktop) → M7. The table above follows platform importance, but **the
implementation order should follow risk and gap size**.

## How this project could fail

Listed honestly, because that is more useful than an optimistic schedule:

1. **Windows TSF eats all the time** (probability: medium). Mitigation: ship the portable
   shell first to validate demand; leave TSF for later.
2. **character-choice quality is below 自然輸入法 and users leave after trying** (probability:
   medium–high). Mitigation: M2's learning and the bigram model are **necessary**, not
   nice-to-have; and establish quantifiable evaluation (top-1 accuracy, KSPC), otherwise there
   is no way to tell whether you are improving or regressing.
3. **HarmonyOS's governance gate is not cleared** (probability: low–medium). **"Does not allow
   third-party input methods" has been disproved** — verified on a Mate XT on 2026-09-27 (see
   M7), iFlytek runs in `BASIC_MODE`, and shunti (a one-person open-source project) is on
   AppGallery. What actually remains is **store qualification**, and **whether basic access
   mode keeps tightening** (no network, isolated sandbox, no child processes, limited IPC).
   Mitigation: see M7.
4. **only one person is building it** (probability: high). Mitigation: keep milestones small,
   each ending in a "deliverable, demonstrable, stoppable" state. M0 and M1 already meet that
   standard.
