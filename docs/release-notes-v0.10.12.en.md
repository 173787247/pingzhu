# v0.10.12 — phrases actually work on the phone now

## In one sentence

v0.10.10 said it had fixed Android quick input. **It had fixed only half** — the APK carried
the phrase table, but nothing unpacked it into the directory the engine actually reads. This
release adds the missing middle step, and verified it on the emulator.

## 1. What the previous release fixed, and what it missed

v0.10.10 did two things:

1. made the APK include `assets/shortcuts.tsv` ✓
2. made the engine look for `data_dir/shortcuts.tsv` ✓

**What was missing in between** ✗: `PingZhuImeService.ensureData()` unpacked only
`bopomofo-lm.tsv` and `ts-conversion.tsv`, the two model files; the phrase table was never
copied into `filesDir/data/`.

So on the phone, both 0.10.10 and 0.10.11 were "looks fixed, feature still dead": the file was
right there in the APK, and the engine could not read it. Typing a phrase did nothing.

## 2. The fix

Extract a helper `extractIfMissing(target, name)` and run all three files through it. **The
policy is deliberately different**:

| File | Policy |
|---|---|
| `bopomofo-lm.tsv`, `ts-conversion.tsv` | copy if missing |
| `shortcuts.tsv` | **extract only when missing, never overwrite** — it is meant for the user to edit |
| `shortcuts.tsv` absent from the APK | not an error; that is a normal "no phrases" install |

The third one matters: a trimmed package (dropping the phrase table to save size) must not
make the input method fail to start.

## 3. Measured on the emulator

The release build is not debuggable (`run-as` does not work), so the debug build was used to
verify the same code:

```
$ adb shell run-as tw.pingzhu.ime ls -l files/data/
-rw-------  bopomofo-lm.tsv   6443958
-rw-------  shortcuts.tsv         707   ← this line is what was fixed
-rw-------  ts-conversion.tsv   34552
```

**This step is not optional.** Compiled, unit-tested, CI green — the feature was still dead.
Errors like "did not unpack the file" are only visible by actually running it.

## 4. How far it was verified

| Platform | Verification |
|---|---|
| Android | **measured on the emulator**: all three files land in `filesDir/data/`; CI green |
| the other five front-ends | unchanged in this release; CI not triggered for their paths |
| macOS / HarmonyOS real devices | still unverified |

## 5. Downloads

- Windows: `pingzhu-0.10.12-setup.exe` or `pingzhu-0.10.12-win-x64.zip`
- Android: `pingzhu-0.10.12-android.apk` (`versionCode` 14) — **this is the one where it actually works**
- Linux: `fcitx5-pingzhu_0.10.12_amd64.deb` or `fcitx5-pingzhu-0.10.12-1.x86_64.rpm`
- HarmonyOS: `pingzhu-0.10.12-harmonyos-project.zip`
- engine: `pingzhu-engine-0.10.12.tgz`

**Windows upgrade**: the TSF DLL filename **does not change** (`pingzhu-tsf-0.10.11.dll`) —
this release touched neither `windows/src` nor `windows/tsf`; the DLL bytes are unchanged.
