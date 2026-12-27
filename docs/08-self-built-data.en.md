# 08 · The data layer can be built from scratch

> This file exists to overturn the wrong impression [04](04-data-and-licensing.md) might
> leave. 04 spends a lot of space on licensing, and it is easy to read it as "this project is
> tied to upstream data". **The opposite is true: the data layer is neither a dependency nor
> a moat.**

## The core argument

The data a Bopomofo input method needs is, in essence, four tables:

| Table | Content | Order of magnitude |
|---|---|---|
| reading table | character → Bopomofo (including polyphones) | 10⁴–10⁵ |
| dictionary | word → reading | 10⁵ |
| frequency table | word → count / probability | 10⁵ |
| mapping table | traditional↔simplified, Bopomofo↔pinyin | 10³–10⁴ |

**All four can be built from scratch, from permissively licensed or factual material.** The
upstream open data (McBopomofo, libchewing-data) only **saves time**; it is not a premise of
**whether it can be done**.

The strategic point: **if any upstream changes its licence, stops maintaining, or disappears,
this project does not die.**

---

## 1. The conversion table can be grown directly from Unicode

The [Unicode Unihan database](https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip)
(**Unicode License, permissive, commercial use allowed**) provides directly:

| Field | Entries | Use |
|---|---|---|
| `kSimplifiedVariant` | **7,291** | traditional → simplified |
| `kTraditionalVariant` | **6,840** | simplified → traditional |
| `kSemanticVariant` | 3,563 | semantic variants |
| `kZVariant` | 159 | variant characters |

**Measured in this repository** (field distribution after downloading Unihan.zip):

```
U+346E  kSimplifiedVariant    U+2B748
U+3437  kTraditionalVariant   U+508C
```

So "simplified/traditional conversion" has two independent routes:

1. **OpenCC (Apache-2.0)** — mature, handles one-to-many and phrase-level rules, **use this one**
2. **Unihan, built yourself** — 14,000 character-level mappings, as a fallback or cross-check

> ⚠️ Character-level mapping cannot handle one-to-many (e.g. simplified 「干」 corresponds
> to three traditional characters 「幹／乾／干」, needing phrase-level rules). A self-built
> version that works must add a phrase-level exception table. That is why OpenCC exists.

---

## 2. The reading table and polyphones: Unihan has those too

| Field | Entries | Note |
|---|---|---|
| `kMandarin` | **44,355** | Hanyu Pinyin readings (with tone marks) |
| `kHanyuPinyin` | 34,130 | Hanyu Pinyin (multiple readings) |
| `kTGHZ2013` | 8,105 | 《通用规范汉字表》readings |
| `kXHC1983` | 11,072 | 《现代汉语词典》readings |
| **`kHanyuPinlu`** | **3,799** | **reading frequency**, e.g. `U+4E00 kHanyuPinlu yī(32747)` |

`kHanyuPinlu` is especially valuable: it gives **each reading's usage frequency**, which is
exactly what polyphone ordering needs — 「一」 is read `yī` thirty thousand times and the other
ways far less, so the priority order can be established without finding another corpus.

**Where does Bopomofo come from?** Unihan has no direct Bopomofo field, but pinyin → Bopomofo
is a **deterministic mapping** (not a creation, a fact); a few hundred lines of transliteration
table does it (RIME's `zhuyin.yaml` does exactly this). So:

```
Unihan kMandarin (44,355 characters)
      + pinyin → Bopomofo transliteration table (self-built, a few hundred lines, deterministic)
      + kHanyuPinlu (polyphone frequencies)
      = a complete Bopomofo reading table
```

**This route needs neither McBopomofo nor libchewing.**

---

## 3. Dictionary and frequency tables: compute them from a corpus

This is the only one of the three tables that needs a **corpus** — but corpora are plentiful,
and the statistics method itself is public.

### 3.1 The frequency formula (McBopomofo's published method)

```
freq(k) = log10( 2.7^(len(k)-1) × occ(k) / norm )
```

- `2.7^(len(k)-1)`: **length compensation**. Without it, a longer word's count is always below
  a shorter word's, and the segmenter systematically prefers per-character decoding
- `occ(k)`: how many times word k occurs in the corpus
- `norm`: a normalisation constant

**This formula needs no licence** — it is mathematics. This project's `data/bopomofo-lm.tsv`
takes the output of a pipeline that applies this formula, so the scores already include the
compensation (see [06](06-engine-design.md)).

### 3.2 A trap that must be handled: substring over-counting

「台灣」 appears 1,000 times, but 800 of those are part of 「台灣大學」. Without subtracting
that, the standalone 「台灣」 is overestimated.

McBopomofo's `exclusion.txt` exists for exactly this: it subtracts counts where the word is
contained in a longer word. This step cannot be skipped in a self-built pipeline, or short
words will proliferate.

### 3.3 Word discovery: unsupervised new-word finding

With no existing dictionary, words can grow out of a corpus by themselves:

```
candidate n-grams (n = 2..6)
   ├─ mutual information MI(x,y) = log [ P(xy) / (P(x)·P(y)) ]     ← internal cohesion
   └─ left/right entropy  H_left, H_right                           ← boundary freedom
   filter: MI > threshold and entropy > threshold
   ▼
candidate new words → human review → dictionary
```

This is the standard Chinese NLP approach ("new word discovery"); its toolchain has
implementations in projects such as jieba and HanLP. **Its output is statistics, not someone
else's word list.**

### 3.4 Corpus sources (all open)

| Source | Licence | Note |
|---|---|---|
| Wikipedia / Wiktionary dumps | CC BY-SA | large, covers modern usage; note SA's contagiousness |
| government open data (Legislative Yuan gazette, government publications) | OGDL-1.0 | Taiwanese usage, official-document style |
| Ministry of Education corpora | confirm individually | Mandarin-teaching style |
| OpenStreetMap, open-source code comments | ODbL / per project | proper nouns |

> ⚠️ **Legal point (not legal advice)**: the **output** of frequency statistics ("word X
> occurs N times") is usually treated as factual material, and facts are not protected by
> copyright. But whether "producing statistics from copyrighted corpus" constitutes a
> derivative work differs between jurisdictions. **When using corpus under a contagious
> licence such as CC BY-SA, that line must be confirmed first.** For a completely clean
> source, use government open data (OGDL) and own corpus.

---

## 4. What this means for the project

### A correction to the licensing analysis ([04](04-data-and-licensing.md))

04 reads as if "we are surviving in the gaps of other people's licences". The right reading
is:

| Situation | Response | Cost |
|---|---|---|
| all upstream healthy (now) | use McBopomofo (MIT) directly | 0 |
| McBopomofo changes licence / disappears | switch to libchewing-data (CC BY 4.0) | low (format conversion) |
| both unavailable | **rebuild from Unihan + own corpus** | medium (weeks) |

**The existence of the third path changes the negotiating position of the first two
completely.** We accept MIT because it is convenient, not because we could not do without it.

### A correction to the "moat" idea

自然輸入法's moat is **not data**. Its dictionary can be rebuilt from a corpus, and its engine
(v10–v13) is even built on the open-source OpenVanilla and the 煙草 Bopomofo engine (see
[01](01-competitive-analysis.md) §5.1).

Its real moat is **35 years of 脈絡會意法 tuning**, **the detail polishing of desktop
integration**, **its de facto status in the Judicial Yuan**, and **the user dictionary and
muscle memory a user accumulated over 30 years**. None of these can be copied by scraping
data — which is exactly why [05 roadmap](05-roadmap.md) puts "personalised learning" early.

### Concrete actions

| Item | When |
|---|---|
| wire in the Unihan reading table as a second reading source (cross-check + rare characters) | after M2 |
| use `kHanyuPinlu` to build polyphone priority | after M2 (can replace the Ministry's 《一字多音審訂表》, with a cleaner licence) |
| build a traditional/simplified table as a cross-check for OpenCC | M8 |
| build a corpus pipeline (MI + adjacency entropy new-word discovery) | when Taiwanese local neologisms are needed (M8+) |

**None of these is being done now.** The current data (170,145 entries) is already enough
for 100% reading accuracy (see [06](06-engine-design.md)); the self-built data layer is
**insurance** and **a future expansion path**, not an urgent need.

> The value of this section: when someone asks "your dictionary came from someone else — what
> about the licence?", the answer is "**we can build it ourselves, and we already know how,
> from what sources, and with what formula**".
