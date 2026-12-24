# Bopomofo vs pinyin: efficiency compared (quantified)

> One-sentence conclusion: **Bopomofo's advantage is smaller than intuition suggests — about
> 4–5% fewer keystrokes after frequency weighting.** And it does not come from "typing faster":
> the composition cost is nearly a draw, and part of the gap comes from character selection.

This file answers a specific question: given that pinyin has so many more users, why build a
Bopomofo input method at all? The answer is measured, not felt.

```bash
node tools/zhuyin-vs-pinyin.mjs          # reproduce every number
node tools/zhuyin-vs-pinyin.mjs --json   # machine-readable
```

---

## 1. An intuition that must be cleared up first

"Pinyin spells out a string of Latin letters, so it must be much longer than Bopomofo" —
**that is only half right**.

Pinyin does need 2–5 letters for `zh ch sh ang eng ong uang iong`, where Bopomofo needs **one
key** each. But the converse: **Bopomofo needs an extra tone key for almost every syllable**
(except first tone), and pinyin needs none.

And the most common words happen to be simple syllables:

```
我們  ㄨㄛˇ-ㄇㄣˊ     6 keys / women    5 letters     pinyin 1 shorter
可以  ㄎㄜˇ-ㄧˇ        5 keys / keyi     4 letters     pinyin 1 shorter
什麼  ㄕㄜˊ-ㄇㄛ˙      6 keys / shemo    5 letters     pinyin 1 shorter
自己  ㄗˋ-ㄐㄧˇ        5 keys / ziji     4 letters     pinyin 1 shorter
問題  ㄨㄣˋ-ㄊㄧˊ      6 keys / wenti    5 letters     pinyin 1 shorter
台灣  ㄊㄞˊ-ㄨㄢ       5 keys / taiwan   6 letters     Bopomofo 1 shorter
因為  ㄧㄣ-ㄨㄟˋ       5 keys / yinwei   6 letters     Bopomofo 1 shorter
這樣  ㄓㄜˋ-ㄧㄤˋ      6 keys / zheyang  7 letters     Bopomofo 1 shorter
```

Across all 74,461 two-character words: **Bopomofo shorter 29,410 (39.5%), pinyin shorter
22,637 (30.4%), equal 22,414 (30.1%)**.

**Common words favour pinyin being shorter; rare words and formal words favour Bopomofo being
shorter.** Overall Bopomofo is slightly less, but only by a few percent.

---

## 2. Method

### Data

`data/bopomofo-lm.tsv` — 170,145 words, each with its Bopomofo reading and a frequency score.
This is the language model the engine actually uses, not a separately found corpus.

**The same set of words, the same frequencies, only the encoding changes.** That is the
crucial point: the "target words" on both sides are identical, so what is measured is the
encoding difference, not a corpus difference.

### Where the pinyin readings come from

Derived systematically from Bopomofo ([`engine/src/pinyin.ts`](../engine/src/pinyin.ts)), not
looked up in a table:

```
ㄓㄨㄥ  -> zhong      ㄐㄩㄣ  -> jun      (ü written u after j q x)
ㄒㄩㄥ  -> xiong      ㄌㄧㄡˊ -> liu      (final abbreviations)
ㄋㄩˇ   -> nv         ㄕ    -> shi      (syllabic consonant written i)
```

Of the 170,145 entries: **0** have an unparsable Bopomofo reading; **17** are missing the
pinyin mapping (0.01%, rare syllables).

**Tones are never counted.** That is fair to pinyin — nobody actually types tones in pinyin.
Bopomofo **must** type them (except first tone), and that is one source of the difference, not
an extra penalty we added.

### The five metrics

| Metric | Definition |
|---|---|
| composing keys per character | keys to spell the word. Bopomofo on the Daqian keyboard is one key per component; pinyin is the letter count |
| selection keys per character | extra keys needed to get the word you want |
| **effective keys per character** | composing keys **plus selection keys**. That is the real typing speed |
| first-choice accuracy | whether the word is the highest-frequency one for its key sequence (if so, no selection needed) |
| average candidates per code | how many different words one key sequence maps to — **ambiguity** |

Selection cost model: rank 1 needs no selection; rank r ≤ 10 costs one digit key; ranks beyond
need a page turn first. The model is in the code and can be changed to whatever value you
think reasonable.

### Why frequency weighting too

Treating every entry equally is saying "typing 〈我們〉 once matters as much as typing some rare
word once". But the model's score is a log10 probability, and `10^score` is the relative
frequency.

**That difference changes the direction of the conclusion.** The most common words are
shorter in pinyin than in Bopomofo; equal weighting undervalues them, which actually favours
Bopomofo. So both are reported below.

**All 169,587 entries are scored, no sampling**, so these are exact values, not estimates.

---

## 3. Results

### Scope 2: 2–4 syllables, one reading per character (same scope as bench.mjs)

139,163 entries.

| | Bopomofo | Pinyin |
|---|---|---|
| composing keys / char (equal weight) | 2.98 | 3.10 |
| selection keys / char (equal weight) | 0.03 | 0.11 |
| effective keys / char (equal weight) | 3.01 | 3.20 |
| first-choice accuracy (equal weight) | **90.67%** | 71.25% |
| average candidates per code | 1.23 | 2.28 |
| **composing keys / char (frequency weighted)** | **2.94** | **3.02** |
| selection keys / char (frequency weighted) | 0.01 | 0.05 |
| **effective keys / char (frequency weighted)** | **2.95** | **3.07** |
| first-choice accuracy (frequency weighted) | **97.98%** | 87.58% |

**Effective-key ratio 1.040 — Bopomofo 3.8% fewer. 63% of the gap comes from composing, 37%
from selection.**

### Scope 1: all entries (including single characters)

Single characters are where homophones are worst — `ㄕˋ` alone has dozens. Here the selection
share overtakes composition.

| | Bopomofo | Pinyin |
|---|---|---|
| composing keys / char (equal weight) | 2.99 | 3.10 |
| selection keys / char (equal weight) | 0.19 | 0.49 |
| effective keys / char (equal weight) | 3.17 | 3.58 |
| first-choice accuracy (equal weight) | 77.26% | 60.64% |
| **effective keys / char (frequency weighted)** | **3.00** | **3.16** |
| **first-choice accuracy (frequency weighted)** | **89.27%** | 73.99% |
| average candidates per code | 7.25 | 19.52 |
| distinct key sequences | 131,031 | 102,835 |

**Effective-key ratio 1.053 — Bopomofo 5.0% fewer. 43% of the gap comes from composing, 57%
from selection.**

### Method self-check

Scope 2's Bopomofo first-choice accuracy (equal weight) is **90.67%**. `bench.mjs` takes a
**completely different path** — actually running the Viterbi decoder, sampling 5,000 readings
— and measures **90.38%**.

Two independent paths differ by **0.29 percentage points**. That says the cheap proxy "rank
by frequency within the same reading" does capture the real decoder's behaviour.

---

## 4. Where the gap comes from

**Composition is only part of the gap (38–63%, depending on scope); the rest comes from
selection.**

On 2–4 syllable words, the composing gap is only 2.7% (2.94 vs 3.02); on the full set
including single characters, the selection gap is larger instead. Neither effect is
overwhelming.

**Ambiguity is the source of the selection gap.** Average candidates per code: Bopomofo
**7.25**, pinyin **19.52** — **2.7 times**.

With tones dropped, pinyin's `shi` has to stand for 是、時、事、市、世、式、視、示、士、勢⋯⋯ at
once, while Bopomofo's `ㄕˋ` stands for only part of them, with `ㄕˊ`, `ㄕˇ`, `ㄕ` separate.

And pinyin also collides **across syllable boundaries**: `xian` is both 「先」 and 「西+安」.
Bopomofo has no such collision, because tones and structure separate the syllables.

---

## 5. What this measurement does not prove

For rigour, the limitations stated plainly:

**1. It measures encoding, not a complete pinyin input method — and that disadvantages
pinyin.**
Real pinyin IMIs (Sogou, Microsoft Pinyin) have larger models and context, and can recover
some ambiguity from context. I estimated pinyin's first-choice rate as "the highest-frequency
word for the same key sequence", which is pessimistic against real pinyin IMIs.
**So 3.8–5% is an upper bound on Bopomofo's advantage, not an exact value. The real-world gap
is probably smaller.**

**2. Abbreviations (簡拼) are not counted.**
Pinyin users often type abbreviations (`nihao` → `nh`), which reduces pinyin's keystrokes.
Bopomofo has similar shortened forms, but neither side counted them here. Including them needs
another experiment, because abbreviations **greatly increase** ambiguity — that is another
trade-off, not free.

**3. The corpus is traditional Chinese.**
The language model was built from traditional-character corpus, so it reflects that
vocabulary. The comparison itself is internally consistent (same words, same frequencies, two
encodings), but **cannot be extrapolated to a simplified-character corpus**.

**4. The selection cost is a model, not a measurement.**
"How many keys rank r costs" used a simple model. Set selection cost to 0 and the gap is only
the composing part (2.7% after frequency weighting) — **same direction, but smaller**.

**5. This is not evidence that "Bopomofo is much faster".**
The honest conclusion: **Bopomofo is slightly more economical, and it saves more on selection
than on spelling.**
If your intuition is "pinyin has to spell a long string of Latin letters so it must be much
slower", the data does not support that strength — pinyin for common words is actually shorter.

---

## 6. Then why is it still worth doing

The market is small — that is a fact. But "small" is not "no value", and there is a structural
reason often overlooked:

**Bopomofo's ambiguity is low because it writes the tone out.** Tone is information in
Chinese, not redundancy. Drop it and you need a bigger model, more context, more selection to
make up for it — and those costs are **paid by the user on every keystroke**, not once by the
developer.

So for **people who already know Bopomofo**, it is not just habit; it is a slightly less
effortful encoding under the same conditions. Not much less — but every keystroke is one the
user presses themselves.

What this project is for is to keep that economy, while plugging into modern input-method
frameworks — not to ask users to switch to pinyin.
