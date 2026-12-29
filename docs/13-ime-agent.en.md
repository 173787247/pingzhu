# Input method × Agent: what it can do, and what it will not do

This document answers one question: **can association suggestions be wired to an AI agent**?

It exists because on 2026-11-18 a full association-word input was measured on a real device
(see section 5), and the discussion naturally extended to "can an agent predict my next
sentence" and "could AI glasses be used too". This document fixes the conclusions so the
conversation does not restart from zero every time.

It is conclusions and reasons, not a roadmap. What is done says it is done; what is not done
says why not.

---

## 1. What exists now

Association suggestions already work, based on a **statistical continuation table**
(`data/bigram.tsv`, 8,850 lines):

```
word <TAB> continuation <TAB> count
```

Built by `tools/build-bigram.mjs` from 12 State Council policy documents (87,525 characters).
After a word is committed, the tail of the committed text is tried from longest to shortest;
the first hit in the table is the answer.

**Three properties of it decide a lot**:

| Property | What it means |
|---|---|
| **offline** | no network needed; works with the network down |
| **instant** | microseconds; never in the typing latency path |
| **read-only** | writes nothing, uploads nothing, makes no network calls |

**Three platforms used it at the time**: the web demo, a real HarmonyOS device, a real Windows
TSF device.

### Its ceiling is the same three properties

**It only knows "the previous word".** It does not know what document you are writing, what
the last three sentences said, or that you wrote a similar paragraph yesterday. **So after
「发展」 it always offers 「提升」 (14 times), whatever you are writing.**

---

## 2. What an agent could add

| Now | With an agent |
|---|---|
| looks at the previous word only | looks at the whole paragraph, the whole document, even history |
| the highest-frequency continuation | **suggestions by current context** |
| a character or a word | **whole-sentence completion** |
| fixed | changes with what you are writing |

**That is exactly the 「長句聯想」 自然輸入法 V13 sells** (`docs/11-m8-requirements.md` records
its 1995–2023 feature list and pricing). Not a new idea.

---

## 3. The two-layer structure — this is the core conclusion

**The model must not sit in the typing path.**

An input method must deliver "press, and the character appears". The statistical table
delivers that speed; a network model does not. **Once a model takes part in producing
characters, the input method becomes "typing has to wait"** — unusable.

So two layers:

```
layer 1: statistical continuation table   ← instant, offline, privacy-safe, always there
layer 2: model completion (asynchronous)   ← runs only after a pause; result is shown as a suggestion
```

**Layer 2's trigger is a pause, not a keystroke**:

- the user has stopped typing for 1.5–2 seconds
- and the current paragraph has enough context (say more than 10 characters)
- only then is one request sent

**What comes back is not inserted into the document** — it appears in the association window,
and **the user has to press a digit key to accept**. Exactly like today's association words,
just with one more candidate source.

**The latency is hidden**: while the user types, layer 2 runs in the background; by the time
the user pauses to look, the result is already there.

---

## 4. Four hard constraints

These are not suggestions; they are **premises for building this feature**. If any one is not
met, the feature should not ship.

### 1. Off by default

**Nothing is collected, nothing goes on the network after installation.** Only an explicit
opt-in by the user counts as consent.

**Why**: an input method receives every keystroke at the system level — the mechanism is
**exactly the same as a keylogger's** (not a metaphor; that is how it works). Giving an
understanding capability to something that already sees everything requires the starting
point to be "the user asked for it".

### 2. Visible

**A clear indicator in the status bar** (e.g. the tray icon changes colour), **one click to
turn it off**.

**Why**: an invisible collecting state is the same as having no off switch.

### 3. Local first

**The model runs locally first** (Ollama / llama.cpp and the like). When going to the cloud,
it must:

- say in the settings "will send to X"
- let the user see it once before sending
- be excludable per application (e.g. password fields, banking sites never send)

### 4. Never interrupt typing

**See section 3.** No layer-2 result may enter the keystroke path.

---

## 5. Real-device record (2026-11-18)

The complete chain verified on a real machine:

```
type ㄏㄠˇ → space commits 「好」
  → association window shows 「接下：本 发展 房 生态 生活」
  → press 2 → 「发展」 is inserted after 「好」
  → association window changes to 「发展」's continuations 「提升 改革 第十 道 型」
  → keep pressing digit keys…
```

Eight clicks in a row produced:

```
好发展改革创新的知识产权保护规则和政策措施
```

The cursor stayed at the end, and the association window followed every append.

**The string itself shows the statistical table's limit**: it can assemble fluent
official-document sentences because the corpus is official documents. Switch to writing a love
letter or code comments and it fails — **it only learned those 12 documents**.

---

## 6. Why we do not touch AI glasses

**Technically buildable, not useful when built, and it should not be this project that builds
it.**

### Four technical dead ends

1. **Battery** — camera + microphone + location all on, it does not last a few hours. A
   physical limit.
2. **On-device compute is not there** — a multimodal model on glasses: current chips' power,
   thermals and memory are all insufficient.
3. **Cloud has latency** — a voice assistant needs to answer "like a person"; hundreds of
   milliseconds to seconds will not do.
4. **No mature open-source multimodal fusion** — turning voice, vision and position into one
   understanding of "what you are doing" is being explored by everyone.

### One non-technical problem (but it must be written down)

**An input method only looks while you type — you are consciously entering text. Glasses are
worn all day, looking all day, listening all day, and know where you are — there is no "time
when you are not typing".**

**And it cannot be avoided**: an input method can be "not installed"; once glasses are on,
**the people being filmed do not know**.

The two are different in kind: the former is "what you chose to enter", the latter is
"everything recorded about you passively". The input-method feature can still be held in check
by the four constraints in section 4; the glasses one cannot.

**So this project does not touch glasses.** Not because it is hard, but because it changes
what this project is.

---

## 7. Status now (2026-12-29)

| Item | Status |
|---|---|
| statistical continuation table | ✓ carried by all six front-ends: web, HarmonyOS, Windows, Android, Linux (engine verified by `engine_smoke`, panel not seen), macOS (engine layer + test only; the shell is not wired) |
| digit-key selection | ✓ Windows only (Android / HarmonyOS: tap the word) |
| Android association | ✓ done and verified on a real device (2026-12-08) |
| macOS association | ✓ engine layer (2026-12-13); shell ✗ — needs a Mac |
| model completion (layer 2) | ✗ not done; this document only sets the design |
| glasses | ✗ not doing |

**If work starts next, the order is**: the macOS shell half of associations → verify the Linux
panel on a real desktop session → the layer-2 local-model prototype → then decide about the
cloud.
