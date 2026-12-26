# Quick input (custom phrases) design

**Status**: **implemented in the engine and the browser demo (2026-11-06)**; **packaging in
the six shells was completed (2026-12-26)** — see "how far it got" at the end.

## 1. The problem

People type the same string over and over: addresses, email addresses, tax IDs, medical
record numbers, company names. Taiwanese Bopomofo input methods made this a feature long ago:
Microsoft Bopomofo calls it 「使用者造詞／短語」, 自然輸入法 calls it 「快捷輸入」, RIME calls it
`custom_phrase`.

**This note does not invent a format**; it lays out the three existing approaches and points
out which one fits this engine's design.

## 2. The three existing approaches

| Product | Trigger | Storage | Pros and cons |
|---|---|---|---|
| Microsoft New Bopomofo | type the phrase's Bopomofo, it appears first in the candidate list | `%APPDATA%\Microsoft\IME\...` (**closed source, format not published** ✗) | consistent with Bopomofo; the format is not portable |
| 自然輸入法 | type a **code** (alphanumeric) + a trigger key | its own format | short code, unrelated to reading |
| RIME `custom_phrase` | type a **code**, it appears in the candidate list | `custom_phrase.txt`: `word\tbopomofo\tfrequency` (**public, plain text** ✓) | closest to this project's data philosophy |

The notes in `research/04` §4.5.1 copied RIME's actual configuration:

```yaml
custom_phrase:
  dictionary: ""
  user_dict: custom_phrase
  db_class: stabledb      # read-only, no learning
  enable_completion: false
  enable_sentence: false
```

**`stabledb` is the key**: the phrase table **does not take part in learning**. Learned words
and hard-coded phrases are two different things; mixing them makes "what did I press to end up
with this?" unexplainable.

## 3. Compatibility with this engine

The engine currently has two data layers:

| Layer | Location | Who writes it |
|---|---|---|
| language model | `bopomofo-lm.tsv` (read-only) | at build time |
| user dictionary | `userdict.tsv` (read-write) | when the user chooses a character |

The phrase table is a **third** one: read-only, hand-edited by the user, no learning. It must
not be mixed into `userdict.tsv` — that one is the product of **learning** and gets rewritten
by the engine.

### Code versus reading

Two routes:

1. **By reading**: like Microsoft, type the phrase's Bopomofo and it appears first in the
   candidate list. **Fully compatible with the existing decode flow** (a phrase is just an
   extra dictionary entry), but the code is long — typing an address's Bopomofo is about as
   much work as typing the address.
2. **By code**: type an alphanumeric code like `addr`. **Short code**, but a Bopomofo input
   method normally does not accept Latin letters (`feedKey` rejects them — see the v0.10.7
   fix), so it needs an extra path.

**Suggestion: do (1) first, because it needs no new mechanism.** (2) is left for later — it
requires deciding "when does code mode start", which is a product decision, not an
implementation detail.

## 4. What (1) needs

| Where | Work |
|---|---|
| engine | load `data/shortcuts.tsv`; participate in candidates together with the language model, but with **a fixed top score** and **no learning** |
| C ABI | no new functions — a phrase is just an entry, so `engine_candidates` brings it out naturally |
| the six shells | **zero changes** (if the phrase really goes through the candidate list) |
| tests | the phrase appears first among candidates; a phrase is not overridden by `userdict`; an empty phrase is rejected |

**Why this is the smallest step**: it needs no new ABI, no new UI, no shell changes. A phrase
table is the same kind of thing as the language model — a read-only table of entries.

## 5. Not yet decided

1. **Maximum phrase length.** A candidate row can show only so many characters; a 60-character
   address would break the layout.
2. **Duplication**: the same reading has both a language-model word and a phrase — which comes
   first? Suggest the phrase first (it is "what I explicitly asked for").
3. **Traditional/simplified**: the phrase table stores traditional (consistent with the
   engine); output goes through the existing conversion boundary.
4. **Whether to have a UI**: plain text files plus file documentation, consistent with
   `pingzhu.ini` and the `layout` file — this project's settings are always files, with no
   settings UI (reasons in `windows/README.md`).

## 6. How far it got (2026-11-06)

| | |
|---|---|
| `data/shortcuts.tsv` | ✓ added, `reading\tword\tscore`, score 9 (every language-model score is negative, so it always ranks first) |
| TS engine | ✓ `loadDictionary(lm, options, shortcutsPath)` appends the text; `fromText` already rejected empty words and sorted by score descending |
| Rust core | ✓ `Dictionary::load_with_shortcuts`; `engine_create` looks for an optional `shortcuts.tsv` in the data directory |
| browser demo | ✓ fetches an extra `shortcuts.tsv` (falls back to as-is if not found) |
| tests | 4 TS, 2 Rust: the phrase ranks first, does not replace the language model, empty phrases are rejected, learning another character does not disturb the phrase |
| **shell packaging** | ✓ **completed 2026-12-26** — Windows (`build.sh`), Android (`copyEngineData` + both `extractIfMissing` branches), HarmonyOS (`MODEL_FILES`) and Linux (CMake's whole-directory `*.tsv`) already carried it; **macOS was the last one**: `build.sh` copied only `bopomofo-lm.tsv` and `ts-conversion.tsv`, and the launch-time copy ran only when the model was absent (existing installs never got a newly added file). Now `build.sh` copies every `*.tsv`, and launch copies what is missing — without overwriting an existing file |

That row used to be the **only gap** between this document and the implementation — closed on
2026-12-26.

## 7. What is not being done

- **Cloud sync**: `research/04` §4.5.4's advice is "MVP, local only"; the privacy cost is high
  and there is no trustworthy public format to interoperate with. Out of scope for this design.
- **Code trigger** (route 2): see above — a product decision, left for later.
