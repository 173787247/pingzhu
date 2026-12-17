# 04 · Data sources and licence compliance

> The place an input-method project most easily dies is not the algorithm — it is licensing.
> This file lists every usable building block and every dataset's licence status, and marks
> which are **verified in this repository** and which are **still to be re-checked**.

> 📌 **Read this sentence first**: this document analyses "**what is least effort**", not
> "**whether it can be done without it**". The four tables Bopomofo needs (readings,
> dictionary, frequencies, simplified/traditional conversion) **can all be built from
> scratch**, from sources including Unicode Unihan (Unicode License) and a self-built corpus
> pipeline. See [08-self-built-data.md](08-self-built-data.md) — **read that one first and
> this one concludes differently.**

## What this project actually uses

| Source | Use | Licence | How verified |
|---|---|---|---|
| [openvanilla/McBopomofo](https://github.com/openvanilla/McBopomofo) `Source/Data/` | dictionary, character table, polyphone priority, symbol table | **MIT** (Copyright © 2022 and onwards The McBopomofo Authors) | this repository read `license.spdx_id` = `MIT` through the GitHub API; the data directory's README says so itself |
| [openvanilla/McBopomofoWeb](https://github.com/openvanilla/McBopomofoWeb) `src/McBopomofo/WebData.ts` | compiled language model (134,000 entries, with log probabilities) | **MIT** | same as above |
| the upstream `BPMFMappings.txt` in McBopomofo | phrase list | derived from **libtabe `tsi.src` (BSD)** | stated in McBopomofo's `Source/Data/README.md` |
| McBopomofo `src/Mandarin/BopomofoKeyboardLayout.ts` | Daqian / IBM / Eten key tables | **MIT** | this repository checked the mapping line by line, and verified with `su3cl3 → 你好`, `ji394su3 → 我愛你` |

**Conclusion**: every byte currently used is traceable, permissively licensed, and allows
commercial use and closed-source linking. Item-by-item declarations are in [NOTICE](../NOTICE)
at the repository root.

## Ecosystem: available engines

| Project | Language | Licence | Status | Assessment |
|---|---|---|---|---|
| [chewing/libchewing](https://codeberg.org/chewing/libchewing) (新酷音) | **Rust** | **LGPL-2.1-or-later** | active (2026-09-25), moved from GitHub to Codeberg | core rewritten in Rust, with a C API and an official Swift Package; crates.io `chewing` 0.14.0-alpha.2 |
| [rime/librime](https://github.com/rime/librime) (中州韵) | C++ | **BSD-3-Clause** | active, 4,628★ | the engine is permissive, but the official front-ends are all GPL-3.0 |
| [openvanilla/McBopomofo](https://github.com/openvanilla/McBopomofo) (小麥注音) | Swift | **MIT** | very active, 840★ | engine and data all MIT, but **deeply coupled to macOS — no portable core** |
| [openvanilla/McBopomofoWeb](https://github.com/openvanilla/McBopomofoWeb) | TypeScript | **MIT** | active | web implementation, runs on ChromeOS / Windows (via PIME) |
| [timdream/jszhuyin](https://github.com/timdream/jszhuyin) | JavaScript | **MIT** | 235★ | a pure-JS automatic Bopomofo input method, usable as an algorithm reference |
| [hiroshiyui/GuilelessBopomofo](https://github.com/hiroshiyui/GuilelessBopomofo) (樸實注音鍵盤) | Kotlin | **GPL-3.0** | 133★ | Android Bopomofo keyboard, using libchewing as engine |
| [EasyIME/PIME](https://github.com/EasyIME/PIME) | C++ | **NOASSERTION** (non-standard licence text) | 1,474★ | Windows input-method framework; the text needs manual review |

### Licence landmines in platform shells

| Platform | Project | Licence | Risk |
|---|---|---|---|
| Windows | [rime/weasel](https://github.com/rime/weasel) 小狼毫 | **GPL-3.0** | contagious, unusable in a permissively licensed product |
| Windows | PIME | NOASSERTION | needs manual review |
| Windows | Microsoft `Windows-classic-samples` (including the official TSF samples) | **MIT** | ✅ a legitimate TSF reference |
| macOS | [rime/squirrel](https://github.com/rime/squirrel) 鼠鬚管 | **GPL-3.0** | contagious |
| macOS | McBopomofo / OpenVanilla | **MIT** | ✅ usable as reference |
| Android | [osfans/trime](https://github.com/osfans/trime) 同文 | **GPL-3.0** | contagious |
| Android | [AnySoftKeyboard](https://github.com/AnySoftKeyboard/AnySoftKeyboard) | **Apache-2.0** | ✅ usable as a skeleton reference |
| Linux | fcitx5 / fcitx5-chewing | **LGPL-2.1-or-later** | dynamic linking is acceptable |
| Linux | [fcitx/fcitx5-chewing](https://github.com/fcitx/fcitx5-chewing) | no licence file (API reports `NONE`) | ⚠️ no licence = all rights reserved |

**This project's response**: all five platform shells are written by hand (Windows TSF
referring to Microsoft's MIT samples, macOS IMK to MIT McBopomofo, Android to
Apache-2.0 AnySoftKeyboard as a skeleton), **introducing no GPL-3.0 shell**.

## Ecosystem: available data

| Data | Licence | Commercial use | Modification | Note |
|---|---|---|---|---|
| [libchewing-data](https://codeberg.org/chewing/libchewing-data) | ★ **per-directory multi-licence, not a single licence** | see below | see below | ⚠️ only `dict/chewing_v4/` is CC BY 4.0 — see the section below |
| Ministry of Education dictionaries (《重編國語辭典修訂本》 and three others) | **CC BY-ND 3.0 TW** | ✅ | ❌ **no derivatives** | the 《簡編本》 has an extra notice permitting code-page conversion |
| [CNS 11643 全字庫](https://www.cns11643.gov.tw/) | **Government Open Data Licence, version 1 (OGDL-1.0)** | ✅ | ✅ | the licence list explicitly includes "字型屬性檔：注音", covering the full character set |
| [OpenCC](https://github.com/BYVoid/OpenCC) simplified/traditional conversion | **Apache-2.0** | ✅ | ✅ | the only choice for conversion |
| CWN Chinese WordNet | **no licence file** | ❌ | ❌ | no licence = all rights reserved |
| g0v/moedict-data | **two layers: conversion/editing CC0 + dictionary text MOE CC BY-ND 3.0 TW** | ✅ | see note | ★ the earlier "no licence file ❌" was wrong; see below |
| bpmfvs (Bopomofo IVS font spec) | **no licence file** | ❌ | ❌ | same |
| 繁化姬 | closed service, restrictive terms | — | — | not used |

### The real boundary of the Ministry's "no derivatives"

"ND" in CC BY-ND sounds like a death sentence, but it is narrower than the name suggests.
g0v's `moedict-data` README quotes the Ministry's explanation: **the subject of the
no-derivatives restriction is "the text content itself"; it does not restrict format
conversion or subsequent use.**

libchewing's `dict/moe/` takes this route (with a full ATTRIBUTE declaration). The practical
line:

| Allowed | Not allowed |
|---|---|
| change encoding / format (XML → TSV) | modify the text of an individual entry |
| extract fields, re-arrange | convert traditional-character entries to simplified |
| combine with other data for computation | delete, alter or derive from the definitions |
| use as input-method candidates (only taking "word" and "reading") | — |

**This project currently uses no Ministry dictionaries**: McBopomofo's dictionary is
sufficient, and its licence chain (MIT ← BSD) is cleaner than CC BY-ND. If wider coverage is
needed later, import within the boundaries legal confirms.

### ⚠️ moedict-data is layered licensing, not "no licence" (verified 2026-10-01)

**The original table recorded it as "no licence file ❌" — inaccurate.** It is actually two
layers:

```
the editorial copyright of the format conversion and rearrangement (if any) → released by @kcwu under CC0
the copyright of the dictionary text itself                                → still the Ministry's (CC BY-ND 3.0 TW)
```

Per the README: 「此處轉換格式、重新編排的編輯著作權（如果有的話）由 @kcwu 以 CC0 釋出」+
「辭典本文的著作權仍為教育部所有」.

**So the verdict depends on which layer is taken**: using only its **formatting** is CC0;
the moment you take **definition text**, it is CC BY-ND 3.0 TW again, under the ND boundary
above.

★ Incidental: that README also **quotes the Ministry's official explanation of the ND
boundary** (see the previous section) — currently the closest thing to the original text.

### ⚠️ libchewing-data's licence statements contradict each other

Three sources disagree, and **none outranks the others**:

| Location | Statement | Scope |
|---|---|---|
| `dict/chewing/*.csv` headers (4 files agree) | `# dc:license,LGPL-2.1-or-later,` | per file, the most specific |
| repository root `LICENSES/` | only `CC-BY-4.0.txt` | the only copy, but it does not say what it covers |
| `dict/chewing_v4/README.md` | "licensed under CC BY 4.0" | verbatim for v4 |

And the headers in `dict/chewing/` are dated as recently as **2026.3.20**, newer than the v4
README; the repository README **contains no licence wording at all**; the Codeberg API
reports `license: None`.

**This project's reading: use only `dict/chewing_v4/`** — its CC BY 4.0 is stated verbatim.
**Treat `dict/chewing/` as LGPL and do not take it** — the reason is that **the per-file
statement is the most specific**, and the conservative reading costs one data source while
the aggressive one risks committing LGPL data into an MIT repository.


### A pit with unclear legal force

**The effect of LGPL applied to pure data files is unclear.** RIME's `essay.txt` (frequency
data) is marked LGPL-3.0, but LGPL was designed for **library code**; how "derivative work"
is judged for plain text data has no settled answer.

**This project's response**: stay away. For the same Bopomofo frequency data, McBopomofo's
`BPMFMappings.txt` + `phrase.occ` is **MIT**, and libchewing-data's `dict/chewing_v4/` is
**CC BY 4.0** — both licences are clearer than "LGPL on data files". **There is no reason to
step into a pit with no case law just to save a little work.**

**★ And here is a more practical pit: the table used to describe all of libchewing-data as
CC BY 4.0 — that was wrong.** Measured per directory:

| Directory | Licence | Basis |
|---|---|---|
| `dict/chewing/*.csv` (tsi / word / mini / alt, the 5.2 MB main dictionary) | **LGPL-2.1-or-later** | verbatim in the file headers, 4 files agree |
| `dict/moe/` | **CC BY-ND 3.0 TW** | `dict/moe/ATTRIBUTE.md`; the extra notice **explicitly forbids conversion to simplified** |
| `dict/chewing_v4/` | **CC BY 4.0** ✅ | `dict/chewing_v4/README.md` says "licensed under CC BY 4.0" |

Wiring up `dict/chewing/tsi.csv` per the original table would commit LGPL data into this
repository — and libchewing itself had already been excluded for the same reason; it just
was not noticed at the time that the data layer was LGPL too.


### Items still to re-check

These come from desktop research and have not been independently verified in this repository;
confirm before adopting:

- the **exact scope** of the Ministry dictionaries' "extra notice" (which changes count as
  "no derivative")
- the **actual fields and coverage** of CNS 11643's "注音屬性檔"

---

### ✅ Verified: libchewing-data v4 bigram (2026-10-01)

Desktop research claimed "150 MB, trimmable to 5.5 MB; accuracy 92.57% → 96.11%" — checked
against upstream `dict/chewing_v4/README.md` and measured files, **every number is real**:

| Item | Measured |
|---|---|
| `bigram_p50.arpa` | 150,068,322 B = 150 MB ✓ |
| `tsi_unigram.arpa` | 4,027,013 B |
| trimmed to `keep_frac 0.1` | 5.5 MB ✓ (upstream measured 94.87% for that file) |
| full | 34 MB, 96.11% ✓ |
| unigram baseline | 92.57% ✓ |
| n-gram counts | 111,601 unigram + 7,109,312 bigram (**no trigram**) |

Those accuracies are **upstream's own evaluation** (16 GiB corpus, 711,645 held-out
sentences, their lattice), and **not directly comparable** with this repository's
`bench.mjs` numbers.

**★ More important: it cannot be used directly.** Measured in
[research/tools/bigram-trial.mjs](../research/tools/bigram-trial.mjs): libchewing's
vocabulary has 111,601 entries, this repository's has 170,145 — too different. The
experiment's self-check (the unigram baseline must reproduce what the engine picks) passed
only 159/257, so any difference attributed to bigram actually comes from the vocabulary
difference, and the conclusion does not hold.

To use this data, the premise is to **replace the unigram along with it**, or take it as a
corpus and recompute this repository's own bigram. That is a data-layer migration, not wiring.

## Why McBopomofo and not libchewing as a starting point

| Aspect | McBopomofo | libchewing |
|---|---|---|
| Licence | **MIT** (most permissive) | LGPL-2.1 (dynamic linking works, with obligations) |
| Bopomofo data | ✅ native Bopomofo, 130,000 entries with log probabilities | ✅ native Bopomofo, with bigrams |
| Portable core | ❌ coupled to macOS | ✅ Rust core + C API + Swift Package |
| Usable as reference | ✅ readable, tested, has AGENTS.md | ✅ but the Rust rewrite is still alpha |

**The current choice**: start from McBopomofo's **data** (MIT, immediately usable, verified),
and be **our own engine** (see [02-architecture.md](02-architecture.md)).

**The future choice**: when a bigram context model is needed, evaluate importing
libchewing-data's **`dict/chewing_v4/`** (CC BY 4.0, commercial use and modification allowed).
★ **Note the per-directory licensing: `dict/chewing/` in the same repository is
LGPL-2.1-or-later — do not take the wrong directory** (see the section above). If the
libchewing Rust core itself is ever considered, LGPL-2.1's dynamic-linking obligations need
legal confirmation — that is a **clearly viable path that needs a decision**, not an
obstacle.

## Clean-up and redistribution of upstream data

`data/bopomofo-lm.tsv` and `data/bopomofo-chars.tsv`, produced by `data/build.mjs`, are
**derived works** of McBopomofo data and are therefore redistributed under the same MIT
terms. This project claims no additional restrictions on those files.

The upstream original files in `data/vendor/` **are not in version control** (4.3 MB);
`data/fetch-source.sh` obtains them, and [NOTICE](../NOTICE) records the filenames and
hash prefixes for traceability.
