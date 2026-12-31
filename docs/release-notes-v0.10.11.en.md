# v0.10.11 — add a layout, and no selection menu on three platforms can silently miss it again

## In one sentence

The names of the seven layouts used to exist once in the engine, and again, copied, in three
shells. Now there is only one copy — the shells ask the engine.

## 1. Why touch this

This is not abstract tidiness. The consequence of copying is: **you add a layout and some
menu silently lacks it**; or a menu lists a name the engine does not recognise, clicking it
makes the engine fall back to the standard layout, and the user thinks nothing happened.

This repository had just suffered the same shape on 11-07: quick input's phrase table worked
in five front-ends, **and was silently dead in Android alone** — because Android has its own
Rust entry point and it had not been changed along.

## 2. What changed

| Where | Change |
|---|---|
| engine | `Layout::ALL` is the single place the set is written; `engine_layout_rows()` hands it out as `id:label`, one per line |
| **Windows** | `isKnownLayout` takes a list instead of carrying its own whitelist; `loadConfig` takes the list too |
| **Android** | `nativeLayoutRows()` → `Engine.layoutRows()`, the settings page's menu is generated from it |
| **HarmonyOS** | napi gains `layoutRows`, the long-press menu is generated from it |

The localised labels in `R.string` are kept (Android), with the engine's own traditional
labels as fallback — use the translation where there is one, the engine's where there is not.

**A side benefit**: `loadConfig` no longer opens the DLL itself, so the config tests do not
need to link the engine; the tests are cleaner.

## 3. Windows upgrade note: the TSF DLL filename changed

This release changed source files under `windows/src/` and `windows/tsf/` — **the DLL's bytes
changed**. By the criterion in `docs/RELEASING.md` section 2, the filename changes from
`pingzhu-tsf-0.10.6.dll` to **`pingzhu-tsf-0.10.11.dll`**.

The rename lets the new contents overwrite the locked old file — Windows locks a loaded DLL
for the lifetime of the process. **Just install over it**; the installer carries the file with
the new name.

(The previous release v0.10.10 did not rename, because it changed only two Markdown files —
not one byte of the DLL changed.)

## 4. How far it was verified

| Platform | Verification |
|---|---|
| Windows | compiles + all tests pass (config / router / candidate-window / 27 shared vectors) |
| Android | `BUILD SUCCESSFUL` (Kotlin and Rust both compile) |
| Rust core | 32 tests + each test file (including the layout list ↔ `from_id` consistency) |
| HarmonyOS | CI compiles (no DevEco locally; **no real-device check**) |
| macOS | CI compiles (this release its runner was cancelled twice on GitHub's side — unrelated to the code) |

## 5. Downloads

- Windows: `pingzhu-0.10.11-setup.exe` or `pingzhu-0.10.11-win-x64.zip`
- Android: `pingzhu-0.10.11-android.apk` (`versionCode` 13)
- Linux: `fcitx5-pingzhu_0.10.11_amd64.deb` or `fcitx5-pingzhu-0.10.11-1.x86_64.rpm`
- HarmonyOS: `pingzhu-0.10.11-harmonyos-project.zip`
- engine: `pingzhu-engine-0.10.11.tgz`
