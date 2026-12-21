# 07 · Research tooling (reproducible evidence)

> Every fact in this repository should be re-obtainable. This file records the tools and
> methods, so the question "where did these numbers come from" has an answer.

## Background: `web_search` failed throughout this research

During this research, dsh's `web_search` tool failed on every query:

```
DeepSeek returned an unprocessable response body: SyntaxError: Unexpected token 'e',
"e \u0000\u0010-\u0000\u0000����"... is not valid JSON
```

The root cause is known: dsh installed undici 8.x's
`ProxyAgent` as the global dispatcher for Node's built-in fetch (undici 7.x). Across major
versions, **response headers were lost**, so brotli-compressed responses reached `JSON.parse`
without being decompressed. The fix is to have dsh use the undici matching Node's version —
but **it needs a dsh restart to take effect**, and restarting would have interrupted the work
in progress, so the whole research was done through the alternative channels below.

**The side effect**: this repository's tooling depends on no "AI search" service; everything
is re-runnable HTTP requests.

## Tools

| Tool | Use |
|---|---|
| `tools/search.py` | multi-engine search (Bing RSS / Google News RSS / Wikipedia API / Hacker News / PTT / GitHub) |
| `tools/webfetch.sh` | fetch one URL through the proxy and convert to plain text |
| `tools/h2t.py` | HTML → plain text (stdlib, no dependencies) |
| `tools/crawl.sh` | batch-fetch a URL list, saving both HTML and plain text |
| `tools/page.py` | print the body text of crawl results after dedup (skipping navigation) |
| `tools/zd.py` | dump a Zendesk help centre (this project's most important single source) |

All tools go through `HTTPS_PROXY`; nothing extra to configure.

## Channels that actually worked

| Channel | Endpoint | Result |
|---|---|---|
| Google News RSS | `news.google.com/rss/search?q=…&hl=zh-TW&gl=TW&ceid=TW:zh-Hant` | ✅ the best for finding press coverage |
| Bing RSS | `bing.com/search?q=…&format=rss` | ✅ Chinese queries are unstable, English works |
| Wikipedia API | `zh.wikipedia.org/w/api.php?action=query&list=search` | ✅ |
| Hacker News (Algolia) | `hn.algolia.com/api/v1/search` | ✅ |
| PTT site search | `ptt.cc/bbs/{board}/search?q=…` | ✅ evidence of pain points |
| GitHub API | via `gh api` (logged in, avoiding anonymous rate limits) | ✅ the workhorse for licence and activity checks |
| **Zendesk public API** | `{site}/api/v2/help_center/{locale}/articles.json` | ✅ **the key breakthrough of this research** |
| DuckDuckGo / Mojeek direct | — | ❌ CAPTCHA |
| Yep API | `api.yep.com/fs/2/search` | ❌ 403 |

## The key breakthrough: the help centre is a public API

`text.tw` is a **Strikingly** site; the body text is fetched from JSON by JS, so fetching the
HTML directly yields only navigation. But the navigation exposes a URL: `support.iqt.ai` —
that is **Zendesk**, and Zendesk's Help Center API is public by default:

```bash
python3 tools/zd.py https://support.iqt.ai zh-tw /tmp/pingzhu-zendesk
# → 201 articles with title, update time and body
```

This data is far more valuable than a marketing page: **it unintentionally reveals the
product's real problem distribution** (25% of the articles are licence/subscription/payment
problems, Android-related articles are zero). A marketing page says how good it is; a help
centre says what users actually run into.

## Another pit: Strikingly's body text is escaped

After fetching `text.tw`'s HTML, the `<script>` contains `\uXXXX`-escaped JSON, so "strip
tags" also throws away the body text. The right approach is to **unescape first, then strip**:

```python
s = re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m.group(1), 16)), s)
s = re.sub(r'\\n|\\t', ' ', s)
s = re.sub(r'(?is)<(script|style)[^>]*>.*?</\1>', ' ', s)
t = re.sub(r'(?s)<[^>]+>', ' ', s)
```

`tools/h2t.py` keeps the "plain HTML" path; the variant above is for Strikingly sites.

## Evidence table

| Claim | Source | How obtained |
|---|---|---|
| 自然輸入法 has no Android / iOS / Linux version | support.iqt.ai article titles | Zendesk API, see [01](01-competitive-analysis.md) |
| pricing from NT$2,800; subscription from NT$129/month | iqt.ai/price | crawl + unescape |
| V13 released in 2023-09 | 工商時報 (Google News RSS) | `search.py news` |
| 51 of 201 help articles are licence / subscription / payment | support.iqt.ai, all articles | classification script (see [01](01-competitive-analysis.md) §5) |
| McBopomofo is MIT, 840★ | GitHub API | `gh api repos/openvanilla/McBopomofo` |
| libchewing rewritten in Rust, moved to Codeberg | Codeberg API + crates.io | `codeberg.org/api/v1/repos/chewing/libchewing`, `crates.io/api/v1/crates/chewing` |
| libchewing-data is CC BY 4.0 | Codeberg file tree | `LICENSES/CC-BY-4.0.txt` |
| all RIME official front-ends are GPL-3.0 | GitHub API | `gh api repos/rime/weasel` etc. |

## How to re-run

```bash
# 1. crawl the official sites (product, pricing, platform support)
bash tools/crawl.sh /tmp/pingzhu-crawl research/_urls_text.tw.txt
bash tools/crawl.sh /tmp/pingzhu-crawl research/_urls_iqt.ai.txt

# 2. dump the help centre (201 articles)
python3 tools/zd.py https://support.iqt.ai zh-tw /tmp/pingzhu-zendesk

# 3. find press coverage
python3 tools/search.py news "自然輸入法"

# 4. check an open-source project's licence and activity
python3 tools/search.py gh "bopomofo"
gh api repos/openvanilla/McBopomofo --jq '{license:.license.spdx_id, stars:.stargazers_count}'
```

`research/02-opensource-stack.md` is a separate technical-stack research report with a more
complete licence table and source list.
