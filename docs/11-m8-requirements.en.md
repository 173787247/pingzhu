# M8 requirements reference: what the market considers table stakes

The roadmap's M8 has three items left — long-sentence suggestions, numeric quick input, cloud
sync. They were not picked at random: in Taiwan's commercial Bopomofo input-method market,
all three are **paid features**.

This document does not copy implementations; it records two things: **what the market
sells**, and **where our gaps are**. Use it when judging priorities; do not let it bind you
when designing features — that product has stopped being updated.

## 1. The reference: 自然輸入法 V13

網際智慧 (IQ Technology)'s 自然輸入法, 1995–2023. The official site itself says 「持續更新維護近
30 年 —— 1995 — 2023」, **the years stop at 2023**: no new version after V13, and the company
has moved to AI voice (VoAI) and ad compliance (XComply).

The site still sells V13, two ways: perpetual licence NT$2,800 (1 person, 2 machines) /
NT$3,900 (1 person, 3 machines), or subscription from NT$899/year. Its customers include
**public bodies, schools, enterprises** — government joint-supply contracts and campus
licences.

**That means two things**: people willing to pay exist; and after buying, they **receive no
more updates**.

## 2. Its feature list

### The three it advertises

| Feature | How they describe it | What it really is |
|---|---|---|
| **長句聯想** (long-sentence suggestions) | 「自動學習您的常用語句，輸入開頭即整句輸出」 | learns sentences from what the user types, or common sentences **hand-imported** by the user |
| **數字快打** (numeric quick input) | 「再也不用煩惱全形半形或大寫數字，一鍵快速轉換」 | conversion rules for numeric keys, **needs no corpus** |
| **雲端同步** (cloud sync) | device management for subscribers | syncing personal dictionary and settings across devices |

### What else it has

- **文字範本 / 個人詞庫** (text templates / personal dictionary) — our **quick input** (done in
  v0.10.9)
- **英文聯想** (English suggestions, even when typed skipping letters) / **智慧中英切換**
  (automatically decides whether to switch to English)
- **8 input methods**: standard Bopomofo, Hsu, Eten, Eten 26-key, Hanyu Pinyin, Tongyong
  Pinyin, Cangjie, Quick
- **8 output codes**: simplified/traditional switching, Hanzi spell-code (passport pinyin),
  Bopomofo code (Mandarin teaching materials)
- **專有名詞** (proper-noun) dictionary, **個人微AI** (gets smoother the more you use it)

## 3. Our gaps

| Its feature | pingzhu | Note |
|---|---|---|
| standard Bopomofo / Hsu / Eten / Eten 26-key | ✓ yes | plus IBM, Jingye, Shentong |
| Hanyu Pinyin / Tongyong Pinyin | ✗ no | the engine is Bopomofo-only; pinyin would be another decoder |
| Cangjie / Quick | ✗ no | shape-based input methods, unrelated to Bopomofo |
| simplified/traditional | ✓ yes | via OpenCC's `t2s` |
| **長句聯想** | ✗ **M8 suggestions** | **needs a corpus**, see below |
| **數字快打** | ✗ **M8 numeric quick input** | **does not need a corpus**, can be done directly |
| **雲端同步** | ✗ **M8 cloud sync** | research conclusion: MVP, local only |
| text templates / personal dictionary | ✓ quick input (v0.10.9) | plain text, not part of learning |
| English suggestions / smart Chinese-English switching | ✗ no | not on the roadmap |

## 4. Priority of the three (my judgement)

### Numeric quick input — can be done now

**Needs no corpus**, rules are clear, all six front-ends benefit (digit keys are the same
everywhere). What has to be settled first:

1. **Which keys trigger it**: digit keys selecting candidates in the candidate row, or digits
   in the input stream converted to full-width / upper-case numerals?
2. **Conversion rules**: `1` → 一 / 壹 / １, all three are useful — how to choose?
3. **Relationship with the numeric keypad**: desktops have a separate keypad, phones only have
   one digit row.

This is the only one of the three that **needs no external input**.

### Suggestions — stuck on the corpus

Continuation words after the candidate row. Learning "what usually follows this sentence"
needs real typing corpus.

Self-sampling from the language model **can only give self-consistency** (the existing
benchmark is done this way; the 78.82% figure itself is marked "upper bound"). Learning
suggestions from it is letting the model learn what it wrote itself — it produces plausible
continuations nobody would actually type.

**Either find a public Bopomofo typing corpus (with segmentation and user-choice history),
or drop this item.** This is a material problem, not an engineering-effort problem.

### Cloud sync — conclusion: do not do it, but can leave an interface

`research/04` §4.5.4's advice is "MVP, local only": the privacy cost is high and there is no
trustworthy public format to interoperate with.

If it is ever done, the most conservative form is **user-supplied storage** (the user names a
directory / WebDAV); we handle only the format and conflict resolution, and never touch the
server. That solves "changing machines" without taking on hosting responsibility.

## 5. What this document should not teach you

自然輸入法 has stopped being updated; **its product shape is not the goal**. It sells
「長句聯想」 as a selling point — whether we do it, and what it looks like, should be decided
by **the user's typing behaviour**, not by "what competitors have".

This document has one purpose only: **to know which requirements really existed and which
someone really paid for**.
