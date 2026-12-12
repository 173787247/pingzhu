# Contributing to PingZhu

Thanks for looking. This file is about **where a change has to be made** — the repository
has six front-ends over one decoder, and most of the mistakes I have made here were made
by changing four files out of five.

Before anything else: `README.md` explains what the project is. `docs/` explains why it is
built this way. `START-HERE.md` is not in the repository — it is the previous session's
handover, kept locally, and it will not help you.

---

## The shape of the repository

```
core-rs/        the decoder, in Rust. One copy, four platforms.
core-rs/include/pingzhu.h    the complete C ABI — read this first
engine/src/     the same decoder in TypeScript, for the browser demo only
data/           bopomofo-lm.tsv, bigram.tsv, ts-conversion.tsv, shortcuts.tsv
windows/        TSF input method + a portable shell
harmonyos/      ArkTS keyboard over a NAPI wrapper
android/        Kotlin keyboard over JNI
linux/          fcitx5 addon (C++ over the C ABI)
macos/          InputMethodKit
demo/           the browser demo (uses engine/src/)
```

**Rust is the decoder.** Everything that decides "which characters does this reading
produce" lives in `core-rs/`. The front-ends decide *where* to draw and *when* to ask.

The TypeScript engine is a **separate implementation**, not a binding. `core-rs/tests`
contains a differential test that runs the same inputs through both and compares — if you
change one, change the other, or the differential test will tell you.

---

## Building

All commands assume you are at the repository root.

```bash
# the Rust core and its tests
cargo test --manifest-path core-rs/Cargo.toml

# the TypeScript engine and the demo (package.json lives in engine/)
cd engine && npm ci && npm test && npm run build && cd ..

# Windows (from WSL is fine; it calls the Windows toolchain)
bash windows/build.sh          # artefacts land in %LOCALAPPDATA%\pingzhu-build

# Linux fcitx5
cmake -S linux/fcitx5 -B linux/fcitx5/build
cmake --build linux/fcitx5/build
linux/fcitx5/build/tests/engine_smoke data

# Android
android/build-rust.sh                       # BOTH ABIs — see the trap below
cd android && ./gradlew :app:assembleDebug

# HarmonyOS
# needs DevEco Studio; see harmonyos/README.md
```

The C ABI has its own smoke test, and it is the one to run before touching `ffi.rs`:

```bash
cargo build --release --manifest-path core-rs/Cargo.toml
gcc -Wall -I core-rs/include core-rs/tests/c_abi_smoke.c -o /tmp/smoke \
    core-rs/target/release/libpingzhu_core.a -lm -lpthread -ldl
/tmp/smoke data
```

It is a plain C program, not a `cargo test` — deliberately, because the thing under test is
the C ABI and a Rust test would not catch `strcmp(NULL)`.

---

## ★ The trap that catches everyone

**A change is not done when it compiles.** In this repository, adding *one* exported
function or *one* data file means touching several lists, and forgetting any one of them
produces no error — just a feature that silently does not exist.

### Adding a data file

It has to be copied into each package's assets *and* extracted at runtime. The list:

| Where | What |
|---|---|
| `android/app/build.gradle.kts` | the `copyEngineData` task |
| `android/.../PingZhuImeService.kt` | `extractIfMissing(...)` — **two branches**, early-return and first-run |
| `harmonyos/.../InputMethodExtensionAbility.ets` | reads from rawfile after engine create |
| `windows/build.sh` | copies `data/*.tsv` next to the DLL |
| `windows/build.bat` | the TSF source list, if you added a `.cpp` |

### Adding an exported function to the C ABI

| Where | What |
|---|---|
| `core-rs/src/ffi.rs` | the `extern "C"` function |
| `core-rs/include/pingzhu.h` | the declaration — **there is a test that fails if you forget** |
| `core-rs/tests/c_abi_smoke.c` | at least one call |
| `android/rust/src/lib.rs` | the JNI wrapper, if Android should see it |
| `android/.../Engine.kt` | the `external fun` + the public wrapper — **two places** |
| `harmonyos/.../napi_init.cpp` | the NAPI wrapper |
| `harmonyos/.../types/libpingzhu/index.d.ts` | the TypeScript declaration — **the one everybody forgets** |
| `windows/src/engine_api.cpp` | the `Engine::` method, **inside `namespace pingzhu`** |

### A native library is not rebuilt by `cargo build`

`android/app/src/main/jniLibs/` holds **prebuilt** `.so` files. `cargo build` alone updates
neither of them, and neither does `./gradlew`. Use:

```bash
android/build-rust.sh          # builds aarch64 AND x86_64
```

Skipping this produces `UnsatisfiedLinkError: No implementation found for ...` at runtime,
which is a confusing way to learn that your code never shipped.

### A control that exists is not a control that appears

The association bar on Android was built, wired to its callbacks, and its `visibility` was
being set to `VISIBLE` — but it was never `addView`ed to the layout. It took a screenshot to
notice. **Compiling does not mean it works.**

---

## Things that genuinely need doing

These are real gaps, not a wish list. Each one is self-contained.

### 1. macOS association support — the shell half

`Sources/Engine.swift` now has `loadAssociations(directory:)` and `suggestAfter(_:limit:)`,
and `Tests/Engine/main.swift` asserts that 「好」continues with 「本 发展 房 生态 生活」.
Both are type-checked, and the test **runs on Linux** against the same Rust core — see
[macos/README.md](macos/README.md) for the exact commands.

**What is left needs a Mac:** `PingZhuInputController.swift` has to remember the last committed
word and show the suggestions near its candidate window. `InputMethodKit` exists only on macOS,
so this half cannot be exercised anywhere else.

### 2. Linux association UI

The engine layer is done and tested (`engine_smoke` checks it, including
`after 好: 本 发展 房 生态 生活`). What is unverified is whether
`inputPanel().setAuxDown(...)` renders where and when it should.

**What is already known about the setup**, so you do not repeat it:

```bash
cmake --install linux/fcitx5/build --prefix "$HOME/.local"
```

installs `libpingzhu.so`, both `pingzhu.conf` files and the data under `~/.local/share/pingzhu`.
Starting fcitx5 then logs:

```
Loaded addon pingzhu
Found 1 input method(s) in addon pingzhu
```

— so the addon is found and its input method is registered. **In this environment the daemon
then shuts down immediately**, unloading every addon, which looks like the addon was rejected
but is not: `wayland`, `xcb`, `dbus` and the rest unload in the same block. It is a headless /
no-session-bus problem, not a plugin problem.

So the work here needs a **real desktop session**, not WSL. With one, the question is narrow:
commit「好」and see whether the association row appears above the candidate list.

### 3. HarmonyOS: rebuild `libpingzhu_core.a`

`core-rs/target/aarch64-unknown-linux-ohos/release/libpingzhu_core.a` is checked in and it is
**stale** — it predates the association FFI, so `hvigorw assembleHap` fails with
`undefined symbol: engine_associations_load`. The settings that need to line up:

```
rustup target add aarch64-unknown-linux-ohos      (on the Windows rustup, if building there)
CARGO_TARGET_AARCH64_UNKNOWN_LINUX_OHOS_LINKER = <DevEco SDK>/native/llvm/bin/aarch64-unknown-linux-ohos-clang.cmd
```

Both "WSL cargo + Windows linker" and "Windows cargo + SDK `.cmd` linker" were tried and
both failed; the second got further. Details are in the local handover.

### 4. English documentation

`README.md` is English. `docs/` is Chinese. The design documents are worth reading by people
who do not read Chinese; translating them is a large, mechanical, genuinely useful job.

---

## Sending a change

- One topic per commit. The message says **what changed and why it should be that way** —
  not how you found the problem or how long it took.
- Run the tests for the layer you touched. `cargo test`, `npm test`, and the fcitx5
  `engine_smoke` are the three that matter.
- If you changed the decoder, run the differential test. If it fails, say so in the pull
  request rather than adjusting the expected output.
- The repository is mirrored to GitHub, GitCode, AtomGit and Gitee. Open pull requests on
  GitHub; they are merged there.

---

## Licence

Dual-licensed MIT and Apache-2.0. By contributing you agree your work is released under the
same terms.
