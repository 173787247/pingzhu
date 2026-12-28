# Corpus sources and licensing

Suggestions need a corpus. This document records **which sources can be used, on which
clause**, and **which are clearly unusable, and why**.

There is only one principle: **the licence must allow modification and commercial use**. This
project is MIT — other people may take it and use it commercially. Something trained on a
corpus that is "academic research only, no derivative works" passes that restriction on to
every user.

**This is not legal advice** — it quotes the licence text so the judgement has a basis.

## 1. Adopted: Government Open Data Licence, version 1

Enacted 27 July 2015 (ROC year 104). Taiwan's government open-data platforms generally use
this version — the terms pages of [Taichung](https://opendata.taichung.gov.tw/license-terms),
[Taipei](https://data.taipei/rule/) and [Taoyuan](https://opendata.tycg.gov.tw/rules) have
identical content.

### Rights granted (original text)

> 各機關所提供之開放資料，授權使用者**不限目的、時間及地域、非專屬、不可撤回、免授權金**
> 進行利用，利用之方式包括重製、散布、公開傳輸、公開播送、公開口述、公開上映、公開演出、
> 編輯、**改作**，包括但不限於**開發各種產品或服務型態之衍生物**。
>
> 使用者**得再轉授權他人**為前項之利用。
>
> 使用者依本條款規定利用開放資料，無須另行取得各資料提供機關之書面或其他方式授權。
>
> 本條款之授權範圍**不包括專利權及商標權**。

(In English: agencies' open data is licensed for use **without limit of purpose, time or
place, non-exclusive, irrevocable, royalty-free**; the modes of use include reproduction,
distribution, public transmission, public broadcast, public recitation, public performance,
public showing, editing, and **adaptation**, including but not limited to **developing
derivatives in any form of product or service**. The user **may sublicense** others for the
same uses. No separate written permission is needed. The licence **does not include patent or
trademark rights**.)

**Why this one works**:

| Requirement | Clause |
|---|---|
| commercial use | 「不限目的」 (no limit of purpose) ✓ |
| adaptation (computing statistics counts) | 「改作」 (adaptation) explicitly listed ✓ |
| sublicensing (put into an MIT project) | 「得再轉授權他人」 ✓ |
| free | 「免授權金」 ✓ |
| irrevocable | 「不可撤回」 — cannot be retroactively changed later ✓ |

### Obligations (original text)

> 使用者利用依本條款提供之開放資料，及後續之衍生物，應以符合附件所示「**顯名聲明**」要求
> 之方式，明確標示原資料提供機關。

(In English: users of the open data, and of derivatives, must clearly indicate the original
providing agency in the manner required by the "attribution statement" in the annex.)

**This must be followed** — details in section 4 below.

## 2. Adopted: public-domain text

Works whose copyright term has expired. Taiwan's rule is **50 years after the author's death**
(Copyright Act, Article 30), so works by authors who died before 1975 have no economic rights
left.

**Usable**:

- Qing-era and Japanese-era documents, classical poetry and prose
- newspapers from the 1910–1940s (most authors have been dead over 50 years, but **check
  item by item**; the newspaper itself may have an editorial copyright)

**Be careful**: the public domain is the **original work**, not **modern annotated editions,
punctuated editions, or vernacular translations** — those are new works with their own
copyright. Before using something, confirm it is the **original text**, not an **annotated
edition**.

## 3. Not adopted: three sources that were considered

### Academia Sinica's Sinica Corpus (漢語平衡語料庫)

**Unusable** — it requires signing an [authorisation
agreement](https://www.aclclp.org.tw/use_asbc_c.php), which states:

> 本資料庫僅使用於個人或單位之**學術研究**，**絕不使用於營利商業用途**。

(In English: this database is used only for **academic research** by individuals or
organisations, **never for profit-making commercial use**.)

It also costs money (NT$5,000 for an individual). **Contractual obligations outrank
copyright** — even if "statistical output is not the original author's work", signing the
agreement binds you to it.

Also, its [CKIP licence agreement](http://www.aclclp.org.tw/doc/ckip_agr_c.pdf) is stronger:

> 五、中文詞知識庫內之部份或全部內容，及其**直接衍生資料不得包含／引用於任何商業產品中**
> 六、本人**不得**將中文詞知識庫之全部或部份移轉給第三人

(In English: 5. part or all of the Chinese word-knowledge base, and its **directly derived
data, must not be included in or referenced by any commercial product**; 6. **must not**
transfer part or all of the knowledge base to a third party.)

### Wikipedia (CC BY-SA 4.0)

**Not used** — not "cannot be used", but **the licence is contagious**. BY-SA requires
derivatives to be released under the same licence, and "does training a continuation model
count as a derivative" currently has **no settled answer and no case law**.

This project wants "as permissive as MIT"; BY-SA does not reach that. **The risk is not worth
taking**.

### PTT, forums, news sites

**Unusable** — the content's copyright is retained by each party, default "all rights
reserved". This kind of text is plentiful and sounds the most like a real person, but the
licence does not stand up.

## 4. How to do the attribution statement

The clause requires "clearly indicate the original providing agency". The method:

1. **`data/corpus/SOURCES.md`** — list item by item: providing agency, dataset name, download
   date, URL, licence version
2. **a paragraph in `NOTICE`** — corpus source and attribution statement
3. **the data section of the README** — points at the two places above

Template:

```
本專案之語料取自下列政府開放資料，依「政府資料開放授權條款－第 1 版」利用：

- 立法院，「立法院議事錄」，取自立法院開放資料服務平台
  https://data.ly.gov.tw/ ，下載日期 YYYY-MM-DD。
```

(In English: this project's corpus is taken from the following government open data, used
under "Government Open Data Licence, version 1": — Legislative Yuan, "Legislative Yuan
Gazette", from the Legislative Yuan open-data service platform https://data.ly.gov.tw/,
downloaded YYYY-MM-DD.)

## 5. The first source: the Legislative Yuan gazette

Chosen as the first because:

- **clear licence** — the Legislative Yuan open-data platform
  ([data.ly.gov.tw](https://data.ly.gov.tw/)) provides 6 categories (proceedings, interpellation,
  members, meetings, originals, …), 35 datasets in total, **no application required**
- **right register** — meeting records are **verbatim transcripts of real people speaking**,
  a mix of spoken and written language, exactly what a continuation model wants
- **large** — accumulated over sessions, enough to train a small word→word table
- **content is public affairs** — does not involve personal privacy details (relatively
  speaking)

Do only this one source first: get "download → extract words → compute continuations → emit a
small table → engine reads it" working end to end, then talk about expanding.
