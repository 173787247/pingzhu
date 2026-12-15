# 03 · The five-platform input-method frameworks and their limits

> Every claim carries a confidence marker: **[verified]** = official documentation or original
> source code; **[inferred]** = engineering reasoning from verified facts; **[to check]** =
> no trustworthy source obtained yet, not usable as a conclusion.
> Full evidence and URLs: [research/03-platform-ime-frameworks.md](../research/03-platform-ime-frameworks.md).

## Summary

| Platform | Official framework | Can third parties write one? | Main obstacle | Distribution |
|---|---|---|---|---|
| **Windows** | Text Services Framework (TSF), COM in-proc DLL | **Yes**, fully open | COM registration + language settings; TSF's own complexity | download from the website; signing recommended |
| **macOS** | InputMethodKit (IMK) | **Yes**, fully open | legacy Info.plist keys have no modern documentation; App Store sandboxing conflicts with how IMEs install | Developer ID + **notarisation** (not the App Store) |
| **Android** | `InputMethodService` | **Yes**, fully open | the user has to be guided through enabling and switching | Google Play / F-Droid, both work |
| **HarmonyOS NEXT** | IME Kit | **the framework explicitly supports third-party input methods**, but is bound by both security controls and Huawei's commercial process | ① basic mode forbids network ② signing / AGC / sideloading ③ some capabilities are system-IME-only | AppGallery (qualification requirements **[to check]**) |

**One sentence**: the first three are technically straightforward with mature paths;
**HarmonyOS is the only one of the four where "technically possible ≠ commercially
deliverable"** — the difficulty is not the API, it is the governance.

---

## Windows · Text Services Framework

### Where the framework sits [verified]

> "Text Services Framework is designed for use by **Component Object Model (COM) programmers
> using the C/C++ programming languages**."
> — [learn.microsoft.com/windows/win32/tsf](https://learn.microsoft.com/en-us/windows/win32/tsf/text-services-framework)

**What that means**: a TSF text service is an **in-proc COM server (DLL)**, not a separate
exe. It is loaded into the user's application process, so the core engine must be **thread-safe,
low-latency and re-entrant**.

### Core interfaces [verified]

| Interface | Responsibility |
|---|---|
| `ITfTextInputProcessor` / `ITfTextInputProcessorEx` | entry point, `Activate` / `Deactivate` |
| `ITfThreadMgr` (`CLSID_TF_ThreadMgr`) | per-thread manager |
| `ITfThreadMgrEventSink` | focus and document changes |
| `ITfKeyEventSink` (6 methods) | intercept keys, installed via `ITfKeystrokeMgr::AdviseKeyEventSink` |
| `ITfComposition` / `ITfContextComposition` | the composing string |
| `ITfDisplayAttributeProvider` | how the composing string looks |

### Registration [verified] — the core of installing a third-party IME

```
1. ITfInputProcessorProfiles::Register           register the CLSID and description
2. ITfInputProcessorProfiles::AddLanguageProfile add a language profile
                                                 (zh-TW is mandatory, or the language bar will not appear)
3. ITfCategoryMgr::RegisterCategory              register into TSF categories
```

Plus standard registry for a COM in-proc server (`HKLM\SOFTWARE\Microsoft\CTF\TIP\{CLSID}`).

### Signing [verified]

The official wording: **"Text service providers *should* provide digital signatures with
their binary executables."** — *should*, not *must*.

- **No mandatory EV certificate.**
- **No policy found in which Microsoft restricts non-store IMEs.** Windows 11/12 does not
  block third-party input methods.

**But that does not mean signing is unnecessary**: an unsigned DLL triggers SmartScreen
warnings, so in practice it should be signed. **That is a user-experience problem, not a
platform restriction.**

### What was measured on a real device (2026-09-27, HUAWEI Mate XT, HarmonyOS 6.1 / API 20)

**All three of these were [to check] before; now they are measurements:**

**① Sideloading a third-party IME: possible.** The whole path went through with no approval:

```
hdc install -r keyboard-default-signed.hap     → install bundle successfully
hdc shell ime -e tw.pingzhu.ime                → Succeeded, status: BASIC_MODE
hdc shell ime -s tw.pingzhu.ime                → Succeeded
hdc shell ime -l                               → tw.pingzhu.ime, BASIC_MODE
```

**② Signing material: DevEco's "automatic signing" handles all of it.** With the account
logged in and `Associate with registered application` ticked, it generates and downloads:

```
~/.ohos/config/default_harmonyos_<hash>.p12    keystore
~/.ohos/config/default_harmonyos_<hash>.cer    certificate
~/.ohos/config/default_harmonyos_<hash>.p7b    profile (issued by AGC)
```

**That checkbox is the key** — it was not ticked the first time, so there was no `.p7b`, and
installation failed with `error: no signature file.` (code 9568320).

**③ Third-party HarmonyOS input methods already exist, and they are alive.** On the same phone:

```
com.iflytek.inputmethod.iFlytekInputIME    status: BASIC_MODE
com.huawei.hmos.inputmethod                (system built-in)
```

**iFlytek runs in BASIC_MODE** — exactly like this project. So "a third-party input method can
be published on HarmonyOS NEXT and works normally in basic access mode" is not speculation;
it is an existing fact.

### Precedent: shunti Japanese IME — a one-person cross-platform IME already on AppGallery

**This is the closest case to this project found so far**, far more useful than iFlytek —
iFlytek is a large company.

```
repo:   github.com/shuntilettuce/Japanese-IME-for-HarmonyOS-next
```

| | **shunti** | **pingzhu** |
|---|---|---|
| Language | Japanese | **Bopomofo** |
| Platforms | HarmonyOS + Android + Windows | HarmonyOS + Android + Windows + macOS + Linux |
| Licence | MIT | MIT |
| Scale | **one person** (README says 「個人開発」) | one person |
| Network | no network (conversion on device) | **no network** (basic access mode requires it) |
| **AppGallery** | ✅ **published** | ← the goal |

**It proves**: an individual developer, open source, a **non-Chinese** input method, can get
onto AppGallery — and with the same enable path:

```
設定 → システム → 入力方法 → 選 shunti Japanese IME
```

### Its repo layout (worth imitating where useful)

```
AppScope/   entry/   hvigor/   android/   desktop/   docs/   .github/
build-profile.json5   hvigorfile.ts   oh-package.json5
NOTICE   THIRD_PARTY_NOTICES.md   DATA_SOURCES.md   CHANGELOG.md
```

**Two things worth learning:**

**① The HarmonyOS project sits at the repository root.** It has `build-profile.json5`,
`hvigorfile.ts` and `entry/` directly at the top, so DevEco can **open the whole repo**.
This project keeps it in a `harmonyos/` subdirectory, so DevEco has to be opened at that
level — and `core-rs/` has to be its sibling for CMake to find it.

**② `THIRD_PARTY_NOTICES.md` lists derived data item by item.** This project already has
[NOTICE](../NOTICE) and [04-data-and-licensing.md](04-data-and-licensing.md) verifies the
licence of every dataset — but that file is more granular: it names which files are derived
works and which clause governs them.

### What is still missing for AppGallery [todo]

**The technical path is open; what remains is governance:**

| Item | Status |
|---|---|
| Enterprise developer account | ✅ exists (company) |
| Test signing and real-device installation | ✅ done today |
| **Software copyright registration (软著)** | ⏳ usually 1–3 months, can be expedited |
| **AppGallery category and qualification requirements** | ⏳ **to check** — whether input methods are a special category |
| Privacy policy and data-safety form | ⏳ this project has no network, no upload; the form is minimal |

**Note**: this input method **makes no network calls in basic access mode**, which is both a
framework requirement and what makes its data-safety review very simple.

### Risk assessment

Still the heaviest of the five platforms. COM apartment models, TSF's asynchronous edit
sessions (`ITfEditSession::DoEditSession` callbacks), and the edge cases of the composing
state machine are the usual sources of overrun in this kind of project.

**But there is an important risk-reducer**: TSF registration and lifecycle have been walked
through for years by open-source projects such as RIME Weasel, and Microsoft's official
samples are MIT. **Low unknowns, high work** — the exact opposite of HarmonyOS.

---

## macOS · InputMethodKit

> ⚠️ **This section corrects a common mistake.** Online IMK tutorials often attach methods
> to the wrong protocol; the following was checked word by word against Apple's official
> JSON documentation.

### Core interfaces [verified]

| Component | Belongs to | Responsibility |
|---|---|---|
| `IMKServer` | class | establishes the connection. **Only two initializers**: `init(name:bundleIdentifier:)` and `init(name:controllerClass:delegateClass:)` — **there is no four-argument version** |
| `handle(_:client:)` | **`IMKServerInput`** protocol | receives keys |
| `inputText(_:client:)` | **`IMKServerInput`** | emits a string |
| `commitComposition(_:)` | **`IMKServerInput`** | commits the composition |
| `candidates(_:)` | **`IMKServerInput`** | candidates |
| `activateServer(_:)` / `deactivateServer(_:)` | **`IMKStateSetting`** protocol | enable / disable |
| `IMKTextInput` (client protocol) | protocol | send text to the current field, read the caret position |

**Note**: `handle(_:client:)`, `activateServer` and the rest are **not on
`IMKInputController`** — they are in the `IMKServerInput` and `IMKStateSetting` protocols.
Following a wrong tutorial produces the "my method is never called" wall.

### Info.plist [verified, reconstructed from shipping products]

`tsInputModeListKey` and `ComponentInputModeDict` are **critical legacy keys**; **Apple's
modern documentation lists only 2 constants**, which amounts to no documentation. The method
was reading the Info.plist of real products (McBopomofo, Squirrel) and reconstructing them
verbatim. `research/03` §3.3 has a minimal working skeleton.

### Installation, sandboxing and notarisation [verified]

- Install location: `/Library/Input Methods/` or `~/Library/Input Methods/`
- **App Store conflicts with the IME model**: App Store Review Guideline 2.4.5(i)(ii) requires
  apps to be sandboxed **and not installed to a shared location**. An input method **must**
  install into `/Library/Input Methods/`. The two are incompatible.
- **Empirical evidence**: neither Squirrel nor McBopomofo ships through the Mac App Store;
  both use Developer ID signing + `notarytool` notarisation.
- macOS 26: **no new input-method API found**; IMK is still the only path.

### Risk assessment

Medium. IMK is relatively stable, and there is an MIT-licensed, active, 840★ complete peer
(McBopomofo) to compare against item by item. **The main risk is packaging and notarisation,
not program logic.**

---

## Android · Input Method Framework

### Core interfaces [verified]

| Component | Responsibility |
|---|---|
| `InputMethodService` | the IME service; `onCreateInputView()` returns the keyboard View |
| `onStartInput` / `onFinishInput` | field focus changes |
| `InputConnection` | `setComposingText()` for composing, `commitText()` to commit |
| `InputMethodManager` | system-side manager; the user must enable and select it manually |
| `method.xml` (`<subtype>`) | declares language / mode |

### ⚠️ Correction: the candidates view is not deprecated

The common claim online that `CandidatesView` is deprecated **is wrong**.

- Android's official reference has **no deprecation marker** on `onCreateCandidatesView()`
- In AOSP master source that method has **no `@Deprecated`**

What *is* deprecated are other methods (`onUpdateCursor` → `onUpdateCursorAnchorInfo`,
`onViewClicked` → `onUpdateEditorToolType`, `getInputMethodWindowRecommendedHeight`, etc.);
the list is in `research/03` §4.2.

**The practical advice is still to draw your own candidate row**, but the reason is not "the
API is deprecated" — it is that **the candidate row and the keyboard have to coordinate their
height in one layout**, which is harder to control with `CandidatesView`.

### targetSdk and publication [verified]

- **Google Play has required targetSdk 36 (Android 16) since 2026-08-31**
- **No IME-specific Play policy found.** Counter-evidence: Trime ships on both Google Play and
  F-Droid.
- The input-method category requires a data-safety form — this project makes no network calls
  and uploads nothing, so the form is minimal.

### Risk assessment

Low to medium, **the lowest of the five**. The UI is the hard part: 37 Bopomofo keys plus tone
keys in portrait phone layout needs real design work. That is a **design problem, not an
engineering problem**, but it will decide success.

**This is the highest return-on-investment section**: commercial competitors are entirely
absent here (see [01](01-competitive-analysis.md)), and the technical risk is the lowest.

---

## HarmonyOS NEXT · IME Kit

### Technical feasibility: **possible** [verified]

Official OpenHarmony documentation (the same source as Huawei's `@kit.IMEKit` API, and
downloadable as plain Markdown) provides five pieces of direct evidence:

| Evidence | Source / location |
|---|---|
| The IME engine module explicitly targets third parties | `@ohos.inputMethodEngine` describes itself as "for input method applications (including system input methods and **third-party input methods**)" |
| hdc explicitly supports third parties | `hdc shell ime -e <bundle> [-f]`: "supports enabling **third-party input methods** in basic mode or full experience mode" |
| The Extension is open to all developers | `InputMethodExtensionAbility` (not system-only) |
| A complete official development guide | `inputmethod-application-guide.md` |
| **An official sample app** | **KikaInput** (a complete IME implementation, ArkTS) |

The development path:

```
module.json5  extensionAbilities: type = "inputMethod"
              metadata: ohos.extension.input_method
      ▼
InputMethodExtensionAbility
      ▼
inputMethodEngine.getInputMethodAbility() / getKeyboardDelegate()
      ▼
createPanel() + setUiContent() loads the ArkUI page (the keyboard UI must be ArkUI)
```

### ⚠️ The real constraint: basic access mode (official text)

> "To reduce the risk of `InputMethodExtensionAbility` capabilities being abused by third-party
> applications, input method applications are now subject to security controls through the
> **basic access mode** constraints. **Note:** strictly follow the basic access mode
> constraints. In this mode, developers should **provide only basic typing functionality and
> must not provide any form of network interaction**. The system will **gradually add**
> security controls to basic access mode, including but not limited to: **running the
> Extension process in an isolated process and sandbox; prohibiting the Extension process from
> creating child processes; inter-process communication and network access**, etc. Failure to
> comply may therefore cause the application to malfunction."

That paragraph has a **direct and mandatory** effect on architecture:

| Official restriction | Effect on this project |
|---|---|
| No network interaction | **cloud dictionaries and cloud suggestions are not viable**. This project does no cloud sync anyway — here it goes from "design choice" to "platform requirement" |
| Future: no child processes, restricted IPC | the core engine must be **in-process**, not a separate daemon |
| Future: separate sandbox | cannot rely on file paths shared across apps |
| Some capabilities are system-IME-only (error code `12800010`) | some advanced capabilities (`privateCommand`, `exitCurrentInputType`) are unavailable to third parties |

**The good news**: this project's core is already a **purely local, synchronous, in-process
C ABI library** (see [02](02-architecture.md) decision 2), so these restrictions cause almost
no architectural change. **The only thing they rule out is cloud sync — which this project
does not do.**

### Still to check (**this is currently the largest unknown**)

| Item | Status |
|---|---|
| Signing material (`.p12` / `.cer` / `.p7b`) and AGC credential flow details | ✅ **verified (2026-09-27, real device)** |
| **Whether sideloading a third-party input method works, and any device-count limit** | ✅ **verified: it works** (below) |
| AppGallery review, whether the input-method category needs special qualification | ⏳ todo (below) |
| **Whether third-party HarmonyOS input methods are already published** | ✅ **verified: yes, and alive** |
| ~~Whether third-party HarmonyOS IMEs are published~~ (Sogou / Baidu / iFlytek HarmonyOS builds) | ~~**[to check]**~~ — a tool limitation, not proof they do not exist |
| Any RIME / Trime port to HarmonyOS | **[verified: none found]**, again limited by the tools available |

### Difficulty estimate [inferred]

| Aspect | Difficulty | Note |
|---|---|---|
| Getting an IME Extension running (demo keyboard) | **low–medium** | official guide and KikaInput sample exist |
| A usable Bopomofo input method | **medium–high** | Bopomofo composition and dictionaries; ArkTS restriction raises porting cost |
| A purely local, high-performance dictionary engine (C ABI) | **medium** | NDK/NAPI available, but must obey the restrictions above |
| AppGallery review | **[to check]** | depends on qualification requirements |
| Making users actually pick it | **medium** | users must be guided through enabling; the system does not allow switching in lock-screen/password contexts |

### Validation plan (two weeks, build first)

**The first step is not writing code — it is confirming whether the market already has the
answer:**

1. **Check whether AppGallery already has a third-party Bopomofo / Chinese input method**
   (the most important item: if yes, commercial viability is immediately confirmed; if no,
   that is a first-mover opportunity)
2. Build a minimal `InputMethodExtensionAbility` with DevEco Studio and make it appear as a
   selectable input method on a real device
3. Hard-code a tiny dictionary in ArkTS and type 「你好」
4. Confirm whether NAPI can load the shipped C ABI static library

**Success** → M7 is funded.
**Failure** → fall back to "open the engine and dictionaries to HarmonyOS developers" and do
not build a shell for it.

---

## The cross-platform core strategy

| Option | Rating | Why |
|---|---|---|
| **(a) C/C++ core + native shells per platform** | ★★★★★ | **the only empirically proven path**: librime → Weasel / Squirrel / Trime / fcitx5-rime |
| **(b) Rust core + uniffi / cbindgen** | ★★★★ | safe and modern; but **HarmonyOS has no Rust target**, so a NAPI layer still has to be handwritten |
| (c) Kotlin Multiplatform | ★★ | fine for Android; Windows TSF and macOS IMK have no usable output form |
| (d) Flutter | ★ | an IME must live inside the OS framework; Flutter's model fundamentally conflicts with that |
| (e) WASM core | ★★ | needs a host runtime, adds startup cost, no demand for it in an IME |

**This project's choice: Rust core + C ABI** (see [02](02-architecture.md) decision 3).
Reason: Rust's safety and toolchain beat C++, and the C ABI boundary makes the five platform
shells architecturally equivalent to option (a) — **same risk as the proven path, better
language**. The one thing to remember: HarmonyOS still needs its own NAPI bridge.

### Dictionary index technology

RIME's approach is worth noting: **a libmarisa static trie + LevelDB**. marisa's own
benchmark (9.8 million keys): **50.7 MB**, versus 376 MB for darts-clone and 127 MB for
tx-trie.

**This project does not need it yet**: a 6.4 MB TSV loads in 249 ms at startup and decodes in
13.2 µs per key. If memory becomes tight on mobile, introduce it then (see
[06](06-engine-design.md)).

### Latency target

**[inferred]** Target <16 ms per key (one 60 Hz frame). No citable official or academic
source was found; the number is engineering convention, not a standard.

---

## The C ABI shared by all six shells

```c
EngineHandle* engine_create(const char* data_dir, const char* layout, const char* candidate_order);
void         engine_destroy(EngineHandle);
void         engine_feed_key(EngineHandle, const char* key);   // UTF-8, a single keystroke
void         engine_backspace(EngineHandle);
void         engine_reset(EngineHandle);
const char*  engine_composing(EngineHandle);
const char*  engine_best_sentence(EngineHandle);
int          engine_candidate_count(EngineHandle);
const char*  engine_candidate_at(EngineHandle, int index);
const char*  engine_commit(EngineHandle);
const char*  engine_choose(EngineHandle, int index);
```

Three design constraints:

1. **Ownership of returned strings stays with the engine**; callers do not free them — so six
   shells do not each invent their own memory management.
2. **Keys arrive as UTF-8 characters, not keycodes** — keyboard-layout knowledge stays in the
   core, so adding a new layout does not touch five platforms.
3. **No asynchronous interface.** Decoding is a 13.2 µs pure function; a synchronous call is
   enough. Introducing async would make six shells each invent a callback lifecycle.
