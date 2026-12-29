# Release checklist

**This file must be in the repository.** The release process used to live only in the local
`docs/HANDOFF-*-发版.md`, which is gitignored — so the rule "when should the TSF DLL filename
change" was missed once at v0.10.3: the filename staying put was correct (`windows/` had zero
changes since v0.10.2), but a rule written where only one person reads it leaves the next
person with only memory. This file is where that rule lives.

## 1. The version number appears in these places

| File | Field |
|---|---|
| `README.md`, `README.zh-CN.md` | download links, versions in the platform table |
| `engine/package.json`, `engine/README.md` | `version`, tarball links |
| `android/app/build.gradle.kts` | `versionName` and `versionCode` |
| `harmonyos/` four places: `AppScope/app.json5`, `entry/oh-package.json5`, `keyboard/oh-package.json5`, `cpp/types/libpingzhu/oh-package.json5` | `versionName` / `version` |
| `windows/build.bat`, `windows/tsf/tests/test_com.cpp` | TSF DLL filename — **see section 2** |
| `fcitx5-pingzhu.spec`, `debian/changelog` | `Version:` |
| `linux/fcitx5/pingzhu.conf` | `Version=` — **this is the one that takes effect**: it is what `fcitx5-diagnose` shows ✗ |
| `docs/release-notes-vX.Y.Z.md` | add a new one |

Two places that waste effort:

- `linux/fcitx5/CMakeLists.txt`'s `project(... VERSION x.y.z)` is a **dead value** ✗ —
  `PROJECT_VERSION` is not referenced anywhere else in the tree, so changing it never reaches
  the package. What is actually installed is the `Version=` in the static
  `linux/fcitx5/pingzhu.conf` ✓.
- `harmonyos/AppScope/app.json5`'s `versionCode` stayed **1000000** from v0.10.0 to v0.10.3 ✗
  (Android's was incrementing 5 → 6 ✓). No app store yet, so nothing broke; **before
  publishing it must increment every time** — changed to 1000001 from v0.10.4 ✓.

The way to check all at once is to follow the previous release:

```bash
git show <previous release commit> --stat
```

## 2. The TSF DLL filename: change on demand, not on every release

The version in `pingzhu-tsf-<version>.dll` is not decoration: Windows locks a loaded DLL for
the lifetime of the process, and an input method is loaded into Notepad, Explorer, WeChat…
During an upgrade you simply cannot overwrite the file (you get a bare `Permission denied`).
**A new filename is a new file.**

So the rule is:

> **Change the filename only when files compiled into the TSF DLL have changed since the
> previous tag.**

Because the TSF DLL compiles `windows/src/*.cpp` (`candidate_window`, `router`, `engine_api`,
…) and `windows/tsf/*.cpp` — touching those changes the DLL's contents, and the old filename
then becomes "same name, different content", which is the situation to avoid.

**The criterion is "what is compiled into the DLL", not the whole `windows/` directory**:
`package.sh`, `README.md`, `install.cmd` do not affect the DLL's bytes; changing the filename
for those only makes users download another 100 KB for nothing. The v0.10.9 change was
`package.sh` (adding `shortcuts.tsv` to the installer) — not one byte of the DLL changed, so
the filename did not move. That note was added then, because the old wording would have
wrongly called it "should change".

How to check:

```bash
git log --oneline <previous tag>..HEAD -- windows/src windows/tsf
```

Output means change it; no output means leave it (between tags v0.8.0 and v0.9.1 it was
always `pingzhu-tsf-0.7.6.dll`; from v0.10.6 through v0.10.9 it was `pingzhu-tsf-0.10.6.dll`).
**Two places must be changed together**, or the COM contract test cannot find the DLL:

- `set TSFDLL=` in `windows/build.bat`
- the default filename in `windows/tsf/tests/test_com.cpp`

## 3. How to build the artefacts

| Artefact | How |
|---|---|
| Windows zip + `setup.exe` | `bash windows/package.sh <version>` |
| Android APK | `bash android/build-rust.sh --release` then `./gradlew assembleRelease` |
| HarmonyOS project zip | **only from CI** (`harmonyos.yml` artifact): there is no OHOS NDK locally, that cross-compile does not run |
| engine tarball | `cd engine && bash publish.sh` |
| Linux `.deb` / `.rpm` | the `debian/` directory and `fcitx5-pingzhu.spec` at the repository root |

Two easy traps:

- **Android needs `assembleRelease`, not `assembleDebug`** — the published APK's certificate
  is this project's own (`CN=PingZhu, OU=PingZhu, O=PingZhu, L=Shanghai, C=CN`), not the
  Android debug key. It needs `android/keystore.properties` and a keystore, both **not in the
  repository** ✗ — anyone without them can only build a debug version.
- **Build Linux packages with rustup's `rustc`** ✗: the distro's apt-installed one is often
  1.75, while `core-rs` requires ≥ 1.77; `dpkg-checkbuilddeps` only sees the apt one and so
  wrongly reports unmet dependencies. Put `$HOME/.cargo/bin` first on `PATH`.

## 4. Three checks before a release (all actually done; written down so they are not rethought each time)

```bash
# 1) does the Linux package install where fcitx5 will really look
dpkg-deb -c fcitx5-pingzhu_<version>_amd64.deb | grep -E "fcitx5/(libpingzhu.so|addon|inputmethod)|/usr/share/pingzhu"
rpm -qpl   fcitx5-pingzhu-<version>-1.x86_64.rpm

# 2) Android's certificate is the project's own, not the debug key
apksigner verify --print-certs pingzhu-<version>-android.apk

# 3) the TSF filename in the Windows package matches the section-2 judgement
unzip -l pingzhu-<version>-win-x64.zip | grep tsf
```

"Installed somewhere the program does not look" is a failure shape that repeats in this
project (`lib/fcitx5` vs `${CMAKE_INSTALL_LIBDIR}/fcitx5`, `/usr/local` not scanned, a
HarmonyOS extension declared in the wrong place) — so the first check is not a formality.

## 5. What is not done here

**The release itself is decided and carried out by the human**: creating the tag, writing
release notes and uploading assets are outward-facing actions ✗. This file is only about
"how to build, and what to check after building".
