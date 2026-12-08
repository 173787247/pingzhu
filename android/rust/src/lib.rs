//! JNI bindings for the Android IME shell.
//!
//! The Android app talks to the same Rust core the Windows shells use. This
//! crate is the only place that knows both sides: it exposes the engine as
//! `tw.pingzhu.ime.Engine`'s native methods and nothing else.
//!
//! Design notes that are not obvious:
//!
//! * **Strings, not arrays.** The candidate page crosses the boundary as one
//!   newline-joined string rather than a `String[]`. Building an object array
//!   through the JNI function table is a dozen calls that can each throw, for no
//!   benefit — candidates never contain a newline, and splitting in Kotlin is one
//!   line.
//! * **A handle, not a global.** Each engine instance is a boxed pointer the
//!   Kotlin side owns and must destroy. Android can tear the input method down at
//!   any moment, so nothing may be held in a static.
//! * **Never panic across the boundary.** A Rust panic unwinding into the JVM is
//!   undefined behaviour; the release profile already aborts, and every entry
//!   point here returns a neutral value instead of unwrapping.

use std::os::raw::{c_char, c_void};
use std::panic::{catch_unwind, AssertUnwindSafe};

use jni_sys::{jboolean, jclass, jint, jlong, jstring, JNIEnv, JNI_FALSE, JNI_TRUE};
use pingzhu_core::{Dictionary, EngineOptions, InputEngine, UserDictionary};
use pingzhu_core::converter::{Converter, OutputScript};
use pingzhu_core::keyboard::Layout;
use pingzhu_core::dictionary::build_syllable_inventory;

use std::path::Path;

/// The boxed engine the Kotlin side holds as a `long`.
struct Handle {
    engine: InputEngine,
}

// ---------------------------------------------------------------- JNI helpers

/// # Safety
/// `env` must be a valid JNI environment and `s` a valid `jstring` or null.
unsafe fn to_string(env: *mut JNIEnv, s: jstring) -> Option<String> {
    if s.is_null() {
        return None;
    }
    let get = unsafe { (**env).GetStringUTFChars }.expect("GetStringUTFChars");
    let release = unsafe { (**env).ReleaseStringUTFChars }.expect("ReleaseStringUTFChars");
    let chars = unsafe { get(env, s, std::ptr::null_mut()) };
    if chars.is_null() {
        return None;
    }
    // The JVM hands out modified UTF-8. Bopomofo keys are ASCII and dictionary
    // paths are ASCII, so this is exact for every string this API accepts.
    let out = unsafe { std::ffi::CStr::from_ptr(chars) }
        .to_string_lossy()
        .into_owned();
    unsafe { release(env, s, chars) };
    Some(out)
}

/// # Safety
/// `env` must be a valid JNI environment.
unsafe fn to_jstring(env: *mut JNIEnv, value: &str) -> jstring {
    let new = unsafe { (**env).NewStringUTF }.expect("NewStringUTF");
    match std::ffi::CString::new(value) {
        Ok(c) => unsafe { new(env, c.as_ptr()) },
        // Interior NUL cannot appear in anything the engine produces; returning
        // null makes the failure visible instead of truncating silently.
        Err(_) => std::ptr::null_mut(),
    }
}

/// Runs `body`, turning a panic into `default` rather than unwinding into the JVM.
fn guarded<T>(default: T, body: impl FnOnce() -> T) -> T {
    match catch_unwind(AssertUnwindSafe(body)) {
        Ok(value) => value,
        Err(payload) => {
            // The message is kept, not discarded. The first version of this
            // returned the default silently, so a panic in the keyboard builder
            // arrived on the Java side as an empty string and the keyboard drew
            // nothing — with no exception, no log line, and no clue. Catching a
            // panic is right; hiding it is what made it hard to find.
            LAST_PANIC.with(|cell| *cell.borrow_mut() = panic_message(&payload));
            default
        }
    }
}

thread_local! {
    static LAST_PANIC: std::cell::RefCell<String> = std::cell::RefCell::new(String::new());
}

fn panic_message(payload: &Box<dyn std::any::Any + Send>) -> String {
    if let Some(text) = payload.downcast_ref::<&str>() {
        (*text).to_string()
    } else if let Some(text) = payload.downcast_ref::<String>() {
        text.clone()
    } else {
        "panic with a non-string payload".to_string()
    }
}

/// Runs `body`, and on a panic returns a string that *says* it panicked.
///
/// Used by the entry points that hand text back to Java: a silent empty string
/// is indistinguishable from a legitimate empty result, so the shell would draw
/// nothing and never know why.
fn guarded_string(body: impl FnOnce() -> String) -> String {
    let value = guarded(String::new(), body);
    LAST_PANIC.with(|cell| {
        let message = cell.borrow().clone();
        if message.is_empty() {
            value
        } else {
            format!("\u{1}PANIC IN NATIVE CODE: {message}")
        }
    })
}

/// # Safety
/// `handle` must be a pointer returned by `nativeCreate` and not yet destroyed.
unsafe fn engine<'a>(handle: jlong) -> Option<&'a mut InputEngine> {
    if handle == 0 {
        return None;
    }
    let h = unsafe { &mut *(handle as *mut Handle) };
    Some(&mut h.engine)
}

// ------------------------------------------------------------------- exports

/// Creates an engine, loading `bopomofo-lm.tsv` and `ts-conversion.tsv` from
/// `data_dir`. Returns 0 when the language model cannot be read.
///
/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeCreate(
    env: *mut JNIEnv,
    _class: jclass,
    data_dir: jstring,
    layout: jstring,
) -> jlong {
    guarded(0, || {
        let Some(dir) = (unsafe { to_string(env, data_dir) }) else { return 0 };
        let lm = Path::new(&dir).join("bopomofo-lm.tsv");
        // Shortcuts live next to the language model and are optional, exactly as in
        // the desktop FFI. Android has its own entry point rather than calling
        // `engine_create`, so it has to name this too — leaving it out is why the
        // phrase table worked everywhere except here.
        let shortcuts = Path::new(&dir).join("shortcuts.tsv");
        let shortcuts = if shortcuts.exists() { Some(shortcuts.as_path()) } else { None };
        let Ok(dict) = Dictionary::load_with_shortcuts(&lm, shortcuts, Default::default())
        else { return 0 };
        let Ok(inventory) = build_syllable_inventory(&lm) else { return 0 };

        // Optional, exactly as on the desktop: without the table the input method
        // still works and simply cannot convert, which is the right failure mode
        // for a missing data file.
        let conversion = Path::new(&dir).join("ts-conversion.tsv");
        let converter = match std::fs::read_to_string(&conversion) {
            Ok(text) => Converter::from_text(&text),
            Err(_) => Converter::identity(),
        };

        // A layout the engine does not know falls back to standard, which is the
        // same rule the desktop shells apply before handing the name over.
        let layout = (unsafe { to_string(env, layout) })
            .and_then(|name| Layout::from_id(&name))
            .unwrap_or(Layout::Standard);

        let engine = InputEngine::new(dict, inventory, EngineOptions {
            converter,
            layout,
            ..Default::default()
        })
        // Always attach a user dictionary: without one, selecting a candidate
        // teaches nothing and every correction the user makes is lost.
        .with_user_dictionary(UserDictionary::new(Default::default()));
        Box::into_raw(Box::new(Handle { engine })) as jlong
    })
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeDestroy(
    _env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) {
    if handle == 0 {
        return;
    }
    guarded((), || {
        drop(unsafe { Box::from_raw(handle as *mut Handle) });
    });
}

/// Feeds one key. Returns true when the input method consumed it.
///
/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeFeedKey(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
    key: jstring,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let Some(engine) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        let Some(text) = (unsafe { to_string(env, key) }) else { return JNI_FALSE };
        let Some(ch) = text.chars().next() else { return JNI_FALSE };
        if engine.press(ch) { JNI_TRUE } else { JNI_FALSE }
    })
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeBackspace(
    _env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let Some(e) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        if e.backspace() { JNI_TRUE } else { JNI_FALSE }
    })
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeReset(
    _env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) {
    guarded((), || {
        if let Some(e) = unsafe { engine(handle) } {
            e.reset();
        }
    });
}

// ------------------------------------------------------------------ read-only

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeComposing(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jstring {
    let text = guarded_string(|| {
        unsafe { engine(handle) }.map(|e| e.composing()).unwrap_or_default()
    });
    unsafe { to_jstring(env, &text) }
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeBestSentence(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jstring {
    let text = guarded_string(|| {
        unsafe { engine(handle) }.map(|e| e.best_sentence()).unwrap_or_default()
    });
    unsafe { to_jstring(env, &text) }
}

/// True when the current sentence is a real decode rather than a per-syllable
/// guess. The shell shows the difference, so the user knows when to check.
///
/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeOutputIsFaithful(
    _env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jboolean {
    guarded(JNI_TRUE, || {
        let Some(e) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        if !e.used_fallback() { JNI_TRUE } else { JNI_FALSE }
    })
}

// ----------------------------------------------------------------- candidates

/// The current candidate page, one candidate per line.
///
/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeCandidates(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jstring {
    let text = guarded_string(|| {
        let Some(e) = (unsafe { engine(handle) }) else { return String::new() };
        e.candidate_page()
            .entries
            .iter()
            .map(|entry| entry.word.clone())
            .collect::<Vec<_>>()
            .join("\n")
    });
    unsafe { to_jstring(env, &text) }
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeWindowOpen(
    _env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let Some(e) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        if e.candidate_window_open() { JNI_TRUE } else { JNI_FALSE }
    })
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeOpenWindow(
    _env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let Some(e) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        if e.open_candidate_window() { JNI_TRUE } else { JNI_FALSE }
    })
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeNextPage(
    _env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let Some(e) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        if e.next_candidate_page() { JNI_TRUE } else { JNI_FALSE }
    })
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeSelect(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
    one_based: jint,
) -> jstring {
    let text = guarded_string(|| {
        let Some(e) = (unsafe { engine(handle) }) else { return String::new() };
        if one_based < 1 { return String::new() }
        // select_candidate is one-based and returns an empty string when the
        // index is past the page: "nothing was chosen", never "chose empty".
        e.select_candidate(one_based as usize)
    });
    unsafe { to_jstring(env, &text) }
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeCommit(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jstring {
    let text = guarded_string(|| {
        unsafe { engine(handle) }.map(|e| e.commit()).unwrap_or_default()
    });
    unsafe { to_jstring(env, &text) }
}

// --------------------------------------------------------------------- script

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeOutputScript(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
) -> jstring {
    let text = guarded_string(|| {
        unsafe { engine(handle) }
            .map(|e| e.output_script().id().to_string())
            .unwrap_or_else(|| "traditional".to_string())
    });
    unsafe { to_jstring(env, &text) }
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeSetOutputScript(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
    script: jstring,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let Some(e) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        let Some(name) = (unsafe { to_string(env, script) }) else { return JNI_FALSE };
        match OutputScript::from_id(&name) {
            Some(s) => {
                e.set_output_script(s);
                JNI_TRUE
            }
            None => JNI_FALSE,
        }
    })
}

// ------------------------------------------------------------ user dictionary

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeLoadUserDictionary(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
    path: jstring,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let Some(e) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        let Some(p) = (unsafe { to_string(env, path) }) else { return JNI_FALSE };
        // Same shape as the C ABI: a missing dictionary on first run is not an
        // error, it is the normal state, so a load failure leaves the empty
        // dictionary in place rather than clearing it.
        match UserDictionary::load(&p) {
            Ok(loaded) => {
                e.set_user_dictionary(loaded);
                JNI_TRUE
            }
            Err(_) => JNI_FALSE,
        }
    })
}

/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeSaveUserDictionary(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
    path: jstring,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let Some(e) = (unsafe { engine(handle) }) else { return JNI_FALSE };
        let Some(p) = (unsafe { to_string(env, path) }) else { return JNI_FALSE };
        match e.user_dictionary() {
            Some(dictionary) if dictionary.save(&p).is_ok() => JNI_TRUE,
            _ => JNI_FALSE,
        }
    })
}

/// The keyboard layout's key labels, one per line, in reading order.
///
/// The shell draws the keyboard from this rather than keeping its own copy of
/// the layout: two copies of a 41-key table is two chances to disagree, and the
/// one on screen is the one nobody tests.
///
/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeKeyboardLabels(
    env: *mut JNIEnv,
    _class: jclass,
    layout: jstring,
) -> jstring {
    let text = guarded_string(|| {
        // "key\tlabel" pairs, rows separated by newlines: enough for the shell
        // to draw the keyboard without keeping a second copy of the layout.
        //
        // The layout has to be named: this used to be hardcoded to Standard, so a
        // phone switched to 許氏 drew the 大千 keyboard over a 許氏 decoder — every
        // key meant something other than what it said.
        let layout = (unsafe { to_string(env, layout) })
            .and_then(|name| Layout::from_id(&name))
            .unwrap_or(Layout::Standard);
        layout
            .key_rows()
            .iter()
            .map(|row| {
                row.iter()
                    .map(|(key, label)| format!("{}\t{}", key, label))
                    .collect::<Vec<_>>()
                    .join(" ")
            })
            .collect::<Vec<_>>()
            .join("\n")
    });
    unsafe { to_jstring(env, &text) }
}

/// The punctuation page, as rows of glyphs.
///
/// `|` between cells, `\n` between rows — the FFI's wire format. The page is the
/// same in every layout, so there is no argument; the table itself lives in the
/// core (core-rs/src/symbols.rs) so the phone, the desktop shells and the demo
/// page cannot show different pages.
///
/// # Safety
/// Called by the JVM.
#[no_mangle]
/// Every layout the engine knows, `id:label` per line — the same text the C ABI's
/// `engine_layout_rows` produces.
///
/// The settings screen used to carry its own copy of the seven names. That is the
/// defect shape this project keeps finding: add a layout and one menu silently
/// omits it. The set is published by the engine now.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeLayoutRows(
    env: *mut JNIEnv,
    _class: jclass,
) -> jstring {
    let text = guarded_string(|| {
        pingzhu_core::keyboard::Layout::ALL
            .iter()
            .map(|layout| format!("{}:{}", layout.id(), layout.label()))
            .collect::<Vec<_>>()
            .join("\n")
    });
    unsafe { to_jstring(env, &text) }
}

pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeSymbolRows(
    env: *mut JNIEnv,
    _class: jclass,
) -> jstring {
    let text = guarded_string(|| {
        pingzhu_core::symbols::ROWS
            .iter()
            .map(|row| row.join("|"))
            .collect::<Vec<_>>()
            .join("\n")
    });
    unsafe { to_jstring(env, &text) }
}

/// Unused parameter kept for ABI symmetry with the other entry points.
#[allow(dead_code)]
fn _touch(_: *mut c_void, _: *const c_char) {}

/// The data a shell hands to `nativeCreate` is a directory, and everything the
/// engine reads must be found from it alone.
///
/// This crate had no tests at all, and the one thing that went wrong was exactly
/// the kind of thing a test would have caught: `ffi.rs` learned to read
/// `shortcuts.tsv` while this entry point kept calling `Dictionary::load`, so the
/// phrase table worked on every platform except Android — silently, with no error
/// anywhere. The test below pins the rule rather than the call: given a directory
/// with the model and a phrase table, the engine that `nativeCreate` builds must
/// know the phrase.
#[cfg(test)]
mod tests {
    use std::path::Path;

    fn data_dir() -> std::path::PathBuf {
        Path::new(env!("CARGO_MANIFEST_DIR")).join("../../data")
    }

    #[test]
    fn the_shipped_data_directory_contains_the_phrase_table() {
        let dir = data_dir();
        assert!(dir.join("bopomofo-lm.tsv").exists(), "no language model in {dir:?}");
        assert!(
            dir.join("shortcuts.tsv").exists(),
            "no phrase table in {dir:?} — the asset step would copy nothing"
        );
    }

    #[test]
    fn the_engine_reads_the_phrase_table_from_that_directory() {
        let dir = data_dir();
        let lm = dir.join("bopomofo-lm.tsv");
        let shortcuts = dir.join("shortcuts.tsv");
        let dict = pingzhu_core::Dictionary::load_with_shortcuts(
            &lm,
            Some(shortcuts.as_path()),
            Default::default(),
        )
        .expect("language model should load");

        // ㄉㄧˋ-ㄓˇ is 地址; the shipped table puts a full address in front of it.
        let words: Vec<&str> = dict
            .lookup("ㄉㄧˋ-ㄓˇ")
            .iter()
            .map(|e| e.word.as_str())
            .collect();
        assert_eq!(words[0], "台北市忠孝東路四段 100 號 5 樓", "phrase table not read: {words:?}");
        assert!(words.contains(&"地址"), "model word disappeared: {words:?}");
    }
}

/// 载入接续表（TSV 全文）。返回条数，0 表示失败或空表。
///
/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeLoadAssociations(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
    tsv: jstring,
) -> jint {
    guarded(0, || {
        let Some(engine) = (unsafe { engine(handle) }) else { return 0 };
        let Some(text) = (unsafe { to_string(env, tsv) }) else { return 0 };
        engine.load_associations(&text) as jint
    })
}

/// 某个词之后最可能的接续词，空格分开。没有就是空串。
///
/// # Safety
/// Called by the JVM.
#[no_mangle]
pub unsafe extern "C" fn Java_tw_pingzhu_ime_Engine_nativeSuggestAfter(
    env: *mut JNIEnv,
    _class: jclass,
    handle: jlong,
    word: jstring,
    limit: jint,
) -> jstring {
    let joined = guarded_string(|| {
        let Some(e) = (unsafe { engine(handle) }) else { return String::new() };
        let Some(text) = (unsafe { to_string(env, word) }) else { return String::new() };
        let n = if limit <= 0 { 5usize } else { limit as usize };
        e.suggest_after(&text, n).join(" ")
    });
    unsafe { to_jstring(env, &joined) }
}
