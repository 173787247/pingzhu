# v0.10.10 — custom phrases work on the phone too now

## In one sentence

v0.10.9 said quick input needed "zero shell changes". **True for five front-ends, not true for
Android** — it silently did nothing on the phone, with no error anywhere. This release fixes
it, and adds the first tests to that crate.

## 1. The phrase table was never read on Android

Android has its own Rust shell (`android/rust/src/lib.rs`). It **does not go through** the C
ABI's `engine_create`; instead `nativeCreate` **calls** `Dictionary::load` itself.

When v0.10.9 added `load_with_shortcuts` to `ffi.rs`, that one did not follow. The result:

| Platform | Phrase table |
|---|---|
| Windows / Linux / macOS / HarmonyOS / browser demo | ✓ works |
| **Android** | ✗ **silently dead** — no error, no crash, phrases just never appear |

The HarmonyOS side goes through `engine_create`, so it was fixed automatically.

The fix is one line: switch to `load_with_shortcuts`, the same logic as the desktop FFI — find
the **optional** `shortcuts.tsv` in the data directory; if it is absent, that is a normal "no
phrases" install.

## 2. First tests for that crate

`android/rust` had **zero tests** before (`cargo test` reported `0 passed`). This kind of error
should have been caught by a test.

Two added:

- the shipped `data/` directory really contains the phrase table
- an engine built from that directory can read it (the first candidate for `ㄉㄧˋ-ㄓˇ` is the
  whole address, with the language model's own 「地址」 behind it)

⚠️ **Honestly**: these two **guard the rule, not that call site**. To catch the original error
you would need `nativeCreate` itself to be testable — that needs injecting a `JNIEnv`, not
worth it. This time it was caught by a human reading the code; the tests are so that "next
time this kind of error, at least one test goes red".

## 3. Two documentation corrections

From the AtomGit Code Review task's PR (`!1`):

- in `docs/06`, "each of the six front-ends has one page of full-width punctuation" was
  tightened to "the five shells and the browser demo" — the original read easily as six
  shells, while there are only five shells
- the README gained **usage instructions for custom phrases** — the feature shipped, but the
  user-facing documentation did not have a single word

## 4. How far it was verified

| Platform | Verification |
|---|---|
| TS engine | all 72 tests pass |
| Rust core | 32 unit + 6 test files all pass (1,532 lines of differential, 225 scenarios) |
| Android | **2 new tests** pass; CI green |
| the five shells | CI all green |
| macOS / HarmonyOS real devices | **still unverified** (needs an Apple Developer ID and a device) |

## 5. Downloads

- Windows: `pingzhu-0.10.10-setup.exe` or `pingzhu-0.10.10-win-x64.zip`
- Android: `pingzhu-0.10.10-android.apk` (`versionCode` 12) — **this is the one where it is
  actually useful**; the previous version installed fine but could not type phrases
- Linux: `fcitx5-pingzhu_0.10.10_amd64.deb` or `fcitx5-pingzhu-0.10.10-1.x86_64.rpm`
- HarmonyOS: `pingzhu-0.10.10-harmonyos-project.zip`
- engine: `pingzhu-engine-0.10.10.tgz`

**Windows upgrade**: the TSF DLL filename is unchanged (`pingzhu-tsf-0.10.6.dll`) — this
release has zero changes in `windows/src` and `windows/tsf`; by the criterion in
`RELEASING.md` section 2, the DLL bytes are unchanged.
