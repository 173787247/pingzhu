# 01 · Competitor teardown: 自然輸入法 (IQT / 網際智慧)

> Evidence date: 2026-09-26 ｜ Sources: the iqt.ai website, the text.tw product site, the
> support.iqt.ai help centre (Zendesk public API, 201 articles), Google News RSS coverage.
> Raw captures and tooling: [07-research-tooling.md](07-research-tooling.md).

## 1. The company and its product line

網際智慧股份有限公司 (IQ Technology Inc.); the website's copyright notice reads
**Copyright © 1995–2026**.

But **the product is older than the company**: 自然輸入法's full name is
「自然智慧型中文輸入系統」, invented in 1990 by **許聞廉博士 of the Institute of Information
Science, Academia Sinica**, and called 「**國音輸入法**」 early on. Its technical spine is the
1993 paper with 陳克健, 〈「自然」智慧型輸入系統的語意分析─脈絡會意法〉. The early official
history page says it applied "whole-sentence semantic analysis", used pattern matching to build
contextual features for characters and words, and was tested on **8 million characters of
newspaper corpus** with an average accuracy of **95%**.

**Two things follow:**

1. This product line has accumulated **35 years** of semantic-analysis research. Any
   alternative project cannot catch up on "smart character choice" in the short term — that
   is a premise to accept.
2. Its **technical route is 「脈絡會意法」** (pattern matching + contextual features),
   not plain character/word frequency statistics. That explains why it has led on
   context-based character choice for so long.

### Version history (2018 archive of the official history page + Wikipedia + current release notes)

| Year | Version | Major features / events |
|---|---|---|
| 1990 | 國音輸入法 (DOS) | developed by 許聞廉; whole-sentence semantic analysis, automatic homophone identification |
| 1993 | 國音輸入法 V2.11 | first 十大傑出中文資訊產品獎 |
| 1994 | 自然注音輸入法 V3.1 | reached Windows 3.1 |
| 1996 | V4.0 「Open Chinese 開放式中文輸入系統」 | — |
| 1998–1999 | V5.0 / V5.04 | awarded by the Minister of Justice and the Minister of Education |
| 2001–2002 | V6.0 / V6.5 | merged Bopomofo, Cangjie, pinyin, voice and fault tolerance |
| 2003–2004 | V7.0 / V7.5 | Big5E external characters, kana, Unicode, simplified output, radical lookup; Ministry of Education 金學獎 |
| 2005 | V8.0 華語教學加強版 | phonetic symbols, polyphones, near-homophones, speech; 僑委會海華獎 |
| 2009 | V9.0 | better character choice; online-game nouns, emoji, special symbols |
| 2013 | **V10.0** | cloud dictionary backup/restore; **first split into a free 「注音版」 and a paid 「專業版」** |
| **2014** | **Mac version** | first step off Windows |
| 2016 | V11 | major release (**maintenance stopped 2022**) |
| 2020 | V12 | numeric quick input, symbols 2.0, word management 2.0 (**maintenance stopped 2025**) |
| 2021 | V12 update | **switched to subscription** (yearly / quarterly / monthly, auto-renewing) |
| 2023 | **V13** | long-sentence suggestions, English suggestions, smart Chinese/English switching; perpetual and subscription side by side; Lite (Windows only) |
| 2026 | V13 security update | released 2026/09/08 |

### Its place in Taiwanese input-method history

- **Turned "automatic character choice" into a product**: before Microsoft's New Bopomofo was
  mature, it already offered usable whole-sentence input by 脈絡會意法.
- **Where the Hsu keyboard was invented**: the Hsu keyboard was created by 許聞廉 (25 keys,
  initials and finals not separated), which is why its Hsu support is **native**, not
  "compatible".
- **The de facto standard of the judicial system**: the Judicial Yuan commissioned IQT to
  rewrite 大易's 「追音輸入法」 as 「司法院智慧型輸入法」, and the official statement says 「每一套都包含
  了一套自然輸入法軟體在裡面」. That is direct evidence of its place in core public-sector
  document workflows.

### Current product line (iqt.ai site tour)

| Category | Products |
|---|---|
| Text expression | 自然輸入法, 追音輸入法, 台灣台語輸入法 (Ministry of Education project), EmojiBurger |
| Voice creation | VoAI 絕好聲創, AI NOWCAST, 文字MP3 專業版, offline TTS engine, TextMP3 |
| Ad compliance | XComply 快合規 |

**Observation**: the input-method business is no longer the company's focus; the focus has
clearly moved to AI voice and compliance services. Input-method releases have therefore
become mostly **maintenance updates**, with a "abandon every three years" rhythm
(ship V11 without fixing V10's bugs; V11 stopped in 2022, V12 in 2025).

**Note**: IQT **does** have an iOS product — but that is the Ministry of Education's
「台灣台語輸入法」 (Tâi-lô, App Store v1.0.7, rated 4.62), **not Bopomofo**. That makes it even
clearer that the Bopomofo mobile version was strategically abandoned, not beyond their ability.

## 2. Version and platform support matrix (as of 2026-09)

| Platform | Version | Requirements | Source |
|---|---|---|---|
| Windows | V13.1.1.35084 64bit (2026/09/08) | Windows 11, Windows 10 1903+, **supports Windows on Arm**, not S mode | text.tw/download |
| macOS | 13.2.1 (35084) (2026/09/08) | macOS Catalina 10.15+, **the site explicitly says 「不支援 iOS、iPadOS」** | text.tw/download |
| iOS / iPadOS | — | **not supported** | help article 【不支援】…iPad、iPhone… |
| Linux | — | **not supported** | help article 【不支援】自然輸入法有Linux版嗎？ |
| Android | — | **not supported** (including Android tablets) | help article + 追音輸入法 FAQ |
| Windows tablets | works | only tablets running Windows | help article 【不支援】如何在WIN10平板上使用… |

The platform distribution across the help centre's 201 articles directly reflects the
product's focus:

| Word in title | Articles |
|---|---|
| Windows | 34 |
| Mac / macOS | 29 |
| Android | **0** |
| iOS / iPhone / iPad | 1 (that "not supported" article) |

**This is the project's core opportunity**: the most mature Bopomofo input method in Taiwan
still had only two desktop platforms in 2026, with mobile entirely empty.

## 3. Pricing (iqt.ai/price, single-seat retail)

| Product | Licence | Term | Installations | Price |
|---|---|---|---|---|
| 自然輸入法 V13 Pro | 1 person, 2 machines | perpetual | 2 (Windows or Mac) | NT$2,800 |
| 自然輸入法 V13 Pro | 1 person, 3 machines | perpetual | 3 | NT$3,900 |
| same, subscription | monthly | 1 month | 2 | NT$129 |
| same, subscription | quarterly | 3 months | 2 | NT$329 |
| same, subscription | yearly | 12 months | 2 | NT$899 |
| same, subscription | yearly | 12 months | 3 | NT$1,299 |
| same, subscription | yearly | 12 months | 4 | NT$1,649 |
| 自然輸入法 追音版 | — | perpetual | 2 Windows machines | NT$3,500 |
| EmojiBurger | — | — | — | free |

The official wording on "perpetual" is worth quoting:

> 可永久使用，但限購買當時的版本。因作業系統、Office 軟體、瀏覽器軟體會不斷更新改版，
> 一年後若您電腦環境更新了可能會相容問題，您就需要購買本公司新版軟體。

The company also ran a promotion with 「yearly, 3 machines, $1,199」 and 「yearly, 4 machines,
$1,549」 (until 2024/05, code NPS34M).

### Lite (free) limitations

| Limit | Description |
|---|---|
| must register an account | only 網際智慧 subscription-platform members can install it |
| no Mac | the official text says 「不支援 Mac 作業系統」 |
| no offline | the official text says 「不支援離線使用」 |
| standard Bopomofo only | no Hsu, Eten, Cangjie or other keyboards |
| no technical support | — |
| some features locked | — |
| licence scope | personal use only; public bodies and companies are outside the licence |

The company also announced: **from 2026/10/15 old versions can no longer sign in to a
subscription account** (forced update).

## 4. Feature list (V13 Pro)

Items marked ⭐ are, per the company, "things users said they cannot live without after a
user survey".

**Smart core**

- ⭐ AI smart character choice (semantic processing, claimed to lower the correction rate)
- ⭐ smart auto-learning: remembers after 1 use, permanently after 3
- ⭐ smart Chinese/English switching (V13 only, standard Bopomofo only): space, punctuation
  or backspace returns to Chinese mode automatically
- ⭐ three space-key modes: input a space / quick-switch common characters (top five) / open
  the candidate list
- manual word break: `Tab` at the cursor
- near-homophone table: `↑` shows homophones (for the ㄗㄓ, ㄣㄥ confusions)
- radical/stroke table: `Ctrl`+`↑` toggle

**Input methods**

- Bopomofo: standard, Hsu, Eten, Eten 26-key
- Hanyu Pinyin, Tongyong Pinyin (can output passport pinyin)
- Cangjie (3rd and 5th generation), Jianyi (Quick)
- add your own customary input methods

**Efficiency**

- ⭐ numeric quick input: Chinese numerals, thousands separators, calculator, date, time formats
- ⭐ English suggestions: e.g. `vby` brings up vocabulary
- idiom quick input: `【,】+【,】` then the first sounds of any two characters
- remembered first-code quick input: three initial Bopomofo letters bring back long sentences you typed before
- ⭐ personal dictionary, ⭐ text templates, ⭐ long-sentence suggestions, ⭐ symbol table (48 built-in sets, customisable to 500)
- word packs (export/import), CSV export/import, ⭐ cloud-synced shared dictionaries
- batch import of scratch words into the personal dictionary
- ⭐ easy simplified Chinese (one-click traditional/simplified toggle)

**Other**

- show the corresponding codes (Bopomofo / pinyin / Cangjie alongside)
- ⭐ speech while typing (proofreading, teaching)
- dark mode, font scaling, toolbar sizing (Windows only), hide toolbar
- Chinese/English toggle key: CapsLock or Shift (Shift works on Mac too)

## 5. Technical architecture and privacy policy

### 5.1 The engine is not in-house (third-party disclosure)

The technical notes of vChewing (another project by the same author as 小麥注音) state that
**自然輸入法 v10–v13 is built on the OpenVanilla framework and the 「煙草輸入法引擎」
(OVIMTobacco, by 姜天戩)**, and that **the user dictionary is an unencrypted SQLite file
(`profile.db`)**.

Source: [vchewing.github.io/manual/onboarding_goingime.html](https://vchewing.github.io/manual/onboarding_goingime.html)

What this means for an alternative project:

1. **It is not an unreproducible black box.** A 35-year-old product's recent engines come
   from the open-source ecosystem (OpenVanilla is MIT). That shows "assembling a commercial
   Bopomofo input method from open-source parts" is a validated path.
2. **An unencrypted local SQLite dictionary** is a reasonable design (portable, backable,
   exportable); this project's plain-text TSV is the same philosophy one step further.

### 5.2 Privacy policy (revised 2025-12-31)

The official privacy policy states that cloud backup data is uploaded encrypted and then
**may be de-identified into "aggregated non-personal information"** (group preferences,
common words), **transferred across borders (excluding mainland China)**, and **used for
marketing**.

Source: [iqt.ai/privacy](https://www.iqt.ai/privacy)

**This project's answer is simple: no cloud sync, no account system.** With no upload there
is no such issue, and it saves the support burden too (see the next section). Moving the
dictionary between devices is done by exporting and importing a file.

### 5.3 No security incidents or procurement controversies found

This research **found none** — no actual security incident reports, no government procurement
disputes; the government joint supply contract is still in place. That must be recorded
honestly — an unverified "privacy concern" should not be used as marketing material.

---

## 6. User pain points: the help centre is itself the evidence

Classifying the 201 help articles by topic:

| Topic | Articles | Share |
|---|---|---|
| **licence / subscription / payment** | **51** | **25%** |
| feature operation | 33 | 16% |
| install / remove / update | 32 | 16% |
| Mac-specific | 20 | 10% |
| Windows-specific | 19 | 9% |
| other product lines (文字MP3 / VoAI / 快合規…) | 13 | 6% |
| other | 33 | 16% |

**One article in four is about licence, subscription or payment** — not about teaching a user
to type. Actual article titles (excerpt):

- 【授權問題】授權狀態尚未更新，請重新登入／註冊以便立即更新
- 【訂閱版】授權已滿，如何移除授權？
- 【授權移轉】換電腦或電腦壞了的時候，如何將自然輸入法從舊電腦移到新電腦？
- 【授權移轉】換電腦要如何操作
- 【Windows】註冊後又出現授權到期
- 【訂閱版】訂閱服務扣款失敗該怎麼處理
- 【訂閱版】登入失敗、帳號無法登入
- 【取消訂閱】自然輸入法訂閱版
- 【Windows】換電腦如何登出
- 【免費版】Mac 有免費版嗎？
- 【訂閱版】訂閱制如何更換方案（且官方說明：剩餘到期日大於 60 天就不能換方案）

These are not "the feature is hard to use" — **the licensing mechanism itself creates work for
both users and support**. For an alternative project, the most direct differentiation is not
being smarter; it is **not having these problems**.

Media coverage shows the same signal: 2026-06, 中時新聞網 published 〈「這兩詞」每次都要重選 網怒
微軟注音是史上最爛 大推這2種輸入法〉 — dissatisfaction with existing character choice quality
is a persistent theme in public discourse.

## 7. Where an alternative can enter

### Market structure: one paid desktop commercial Bopomofo product is left

| Product | Platforms | Licence | Status |
|---|---|---|---|
| 自然輸入法 | Windows / macOS | commercial (perpetual / subscription) | active, 2026/09 security update |
| 新酷音 TSF | Windows | **GPL-3.0** | **very active, v26.1.1.0 (2026/01/11)** |
| 小麥注音 McBopomofo | macOS | **MIT** | active, 3.1.1 (2026/09/02) |
| RIME (小狼毫／鼠鬚管) | multi-platform | BSD-3 (core) / GPL-3 (front-ends) | active |
| Yahoo!奇摩輸入法 | Windows / macOS | open-sourced (`yahoo/KeyKey`) | **discontinued 2013/01/15** |
| Microsoft Bopomofo | Windows | built-in | users complain about character choice |
| gcin / hime | Linux | — | gcin still maintained; hime forked in 2011 |
| Google 注音輸入法 / IQQI 智能輸入法 | mobile | — | **both gone from Taiwan's App Store** |

Two key facts:

1. **Free competitors update more often than the paid product** (新酷音 TSF 2026/01,
   小麥注音 2026/09); the paid product's justification rests on "smarter character choice +
   desktop integration + support".
2. **Mobile had products (Google 注音, IQQI) and now has none.** It is not "nobody has tried,
   so we don't know if it works" — it is "tried, retreated, now a vacuum".

### The response

| Gap | PingZhu's answer |
|---|---|
| no Android / iOS | the Android shell is M6; mobile is the largest blank |
| no HarmonyOS | listed for research (see [03](03-platform-matrix.md)); the pure HarmonyOS ecosystem currently has no mature Bopomofo input method |
| no Linux | the fcitx5 add-on is optional (low cost, ecosystem ready) |
| licensing friction | permissive core licence, works offline, no forced account |
| per-seat limits | no seat concept; device count unlimited |
| perpetual licence tied to that year's version | open source means no version lock |
| "abandon every three years" | open source: anyone can pick it up when maintenance stops |
| cloud dictionary and de-identified reuse | no cloud sync; the dictionary is plain-text TSV, freely exportable and importable |
| keyboards | Daqian and Eten supported directly; Hsu and Eten 26 need an authoritative source (see [04](04-data-and-licensing.md)) |

### What we should not pretend we can do

**The goal is not to "defeat 自然輸入法".** Its maturity on Windows — 35 years of 脈絡會意法,
Bopomofo / pinyin / Cangjie modes, numeric quick input, speech while typing, its de facto
standard status in the Judicial Yuan — cannot be fully matched in the short term.

PingZhu's goal is to **make "typing Bopomofo" usable, trustworthy and long-lived on the
platforms where it does not exist**, and to give a friction-free choice where 自然輸入法 does
what users need but makes them pay painfully (licensing, device counts, version lock).
