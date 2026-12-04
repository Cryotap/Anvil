//! Anvil core. Language definitions, syntax highlighting, the Reformat engine and GitHub sync
//! planning live here; the Kotlin shell hosts the UI, files, terminal and network, and calls in over JNI.

pub mod fmt;
pub mod json;
pub mod lang;
pub mod lex;
pub mod merge;
pub mod sha1;
pub mod sync;

use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jint, jintArray, jstring, JNI_TRUE};
use jni::JNIEnv;
use std::sync::Mutex;

static REG: Mutex<Option<lang::Registry>> = Mutex::new(None);

fn with_reg<T>(f: impl FnOnce(&mut lang::Registry) -> T) -> T {
    let mut g = REG.lock().unwrap_or_else(|e| e.into_inner());
    f(g.get_or_insert_with(lang::Registry::new))
}

fn get(env: &mut JNIEnv, s: &JString) -> String {
    env.get_string(s).map(|s| s.into()).unwrap_or_default()
}

fn ret(env: &mut JNIEnv, s: &str) -> jstring {
    env.new_string(s).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

fn fmt_name(f: lang::Fmt) -> &'static str {
    match f {
        lang::Fmt::Braces => "braces",
        lang::Fmt::Indent => "indent",
        lang::Fmt::Markup => "markup",
        lang::Fmt::Json => "json",
        lang::Fmt::Basic => "basic",
        lang::Fmt::None => "none",
    }
}

/// "<conflicts>\n<merged text>", or "-1" when the files are too large to merge here.
pub fn merge_text(b: &str, o: &str, t: &str) -> String {
    match merge::merge3(b, o, t, "mine", "theirs") {
        Some(m) => format!("{}\n{}", m.conflicts, m.text),
        None => "-1".into(),
    }
}

pub fn languages_text(reg: &lang::Registry) -> String {
    reg.all()
        .iter()
        .map(|l| format!("{}\t{}\t{}\t{}\t{}\t{}", l.id, l.name, l.exts.join(","), if l.builtin { 1 } else { 0 }, l.run, fmt_name(l.fmt)))
        .collect::<Vec<_>>()
        .join("\n")
}

pub fn highlight_ids(reg: &lang::Registry, id: &str, text: &str) -> Vec<i32> {
    match reg.get(id) {
        Some(l) => lex::highlight(reg, l, text),
        None => vec![],
    }
}

pub fn format_text(reg: &lang::Registry, id: &str, text: &str, tab: i32, tabs: bool) -> String {
    match reg.get(id) {
        None => "1Unknown language".into(),
        Some(l) => match fmt::format(reg, l, text, tab.max(1) as usize, tabs) {
            Ok(s) => format!("0{}", s),
            Err(e) => format!("1{}", e),
        },
    }
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_languages(mut env: JNIEnv, _c: JClass) -> jstring {
    let s = with_reg(|r| languages_text(r));
    ret(&mut env, &s)
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_detectLanguage(mut env: JNIEnv, _c: JClass, name: JString) -> jstring {
    let name = get(&mut env, &name);
    let s = with_reg(|r| r.detect(&name));
    ret(&mut env, &s)
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_highlight(mut env: JNIEnv, _c: JClass, id: JString, text: JString) -> jintArray {
    let id = get(&mut env, &id);
    let text = get(&mut env, &text);
    let v = with_reg(|r| highlight_ids(r, &id, &text));
    match env.new_int_array(v.len() as jint) {
        Ok(arr) => {
            let _ = env.set_int_array_region(&arr, 0, &v);
            arr.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_format(mut env: JNIEnv, _c: JClass, id: JString, text: JString, tab: jint, tabs: jboolean) -> jstring {
    let id = get(&mut env, &id);
    let text = get(&mut env, &text);
    let s = with_reg(|r| format_text(r, &id, &text, tab, tabs == JNI_TRUE));
    ret(&mut env, &s)
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_commentToken(mut env: JNIEnv, _c: JClass, id: JString) -> jstring {
    let id = get(&mut env, &id);
    let s = with_reg(|r| r.get(&id).and_then(|l| l.line_comments.first().cloned()).unwrap_or_default());
    ret(&mut env, &s)
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_runTemplate(mut env: JNIEnv, _c: JClass, id: JString) -> jstring {
    let id = get(&mut env, &id);
    let s = with_reg(|r| r.get(&id).map(|l| l.run.clone()).unwrap_or_default());
    ret(&mut env, &s)
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_pluginRegister(mut env: JNIEnv, _c: JClass, json: JString) -> jstring {
    let json = get(&mut env, &json);
    let s = with_reg(|r| match r.add_plugin(&json) {
        Ok(_) => String::new(),
        Err(e) => e,
    });
    ret(&mut env, &s)
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_pluginsClear(_env: JNIEnv, _c: JClass) {
    with_reg(|r| r.plugins.clear());
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_blobSha(mut env: JNIEnv, _c: JClass, data: JByteArray) -> jstring {
    let bytes = env.convert_byte_array(&data).unwrap_or_default();
    let s = sha1::git_blob(&bytes);
    ret(&mut env, &s)
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_planPush(mut env: JNIEnv, _c: JClass, b: JString, l: JString, r: JString) -> jstring {
    let (b, l, r) = (get(&mut env, &b), get(&mut env, &l), get(&mut env, &r));
    ret(&mut env, &sync::plan_push(&b, &l, &r))
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_planPull(mut env: JNIEnv, _c: JClass, b: JString, l: JString, r: JString) -> jstring {
    let (b, l, r) = (get(&mut env, &b), get(&mut env, &l), get(&mut env, &r));
    ret(&mut env, &sync::plan_pull(&b, &l, &r))
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_safePath(mut env: JNIEnv, _c: JClass, p: JString) -> jstring {
    let p = get(&mut env, &p);
    ret(&mut env, &sync::safe_path(&p))
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_isIgnored(mut env: JNIEnv, _c: JClass, p: JString) -> jboolean {
    let p = get(&mut env, &p);
    if sync::is_ignored(&p) { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_merge3(mut env: JNIEnv, _c: JClass, b: JString, o: JString, t: JString) -> jstring {
    let (b, o, t) = (get(&mut env, &b), get(&mut env, &o), get(&mut env, &t));
    ret(&mut env, &merge_text(&b, &o, &t))
}

#[no_mangle]
pub extern "system" fn Java_com_anvil_ide_Native_version(mut env: JNIEnv, _c: JClass) -> jstring {
    ret(&mut env, env!("CARGO_PKG_VERSION"))
}

#[cfg(test)]
mod tests;
