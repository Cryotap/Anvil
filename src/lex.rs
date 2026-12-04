//! Syntax highlighting. Produces (start, end, kind) spans; offsets are converted to UTF-16 for Android.

use crate::lang::{Lang, Mode, Prop, Registry};

pub const K_KEYWORD: u8 = 1;
pub const K_TYPE: u8 = 2;
pub const K_STRING: u8 = 3;
pub const K_NUMBER: u8 = 4;
pub const K_COMMENT: u8 = 5;
pub const K_FUNC: u8 = 6;
pub const K_PROP: u8 = 7;
pub const K_TAG: u8 = 8;
pub const K_ATTR: u8 = 9;
pub const K_META: u8 = 10;
pub const K_CONST: u8 = 11;
pub const K_VAR: u8 = 12;
pub const K_HEAD: u8 = 13;
pub const K_EMPH: u8 = 14;

pub type Span = (usize, usize, u8);

pub const MAX_CHARS: usize = 400_000;

pub fn starts(c: &[char], i: usize, pat: &str) -> bool {
    let mut k = i;
    for p in pat.chars() {
        if k >= c.len() || c[k] != p {
            return false;
        }
        k += 1;
    }
    true
}

pub fn find(c: &[char], from: usize, pat: &str) -> Option<usize> {
    if pat.is_empty() {
        return None;
    }
    let mut i = from;
    while i < c.len() {
        if starts(c, i, pat) {
            return Some(i);
        }
        i += 1;
    }
    None
}

fn find_ci(c: &[char], from: usize, pat_lower: &str) -> Option<usize> {
    let p: Vec<char> = pat_lower.chars().collect();
    let mut i = from;
    while i + p.len() <= c.len() {
        if (0..p.len()).all(|k| c[i + k].to_ascii_lowercase() == p[k]) {
            return Some(i);
        }
        i += 1;
    }
    None
}

fn is_start(ch: char) -> bool {
    ch.is_alphabetic() || ch == '_'
}
fn is_part(ch: char) -> bool {
    ch.is_alphanumeric() || ch == '_'
}

/// Scans the inside of a string starting at `j` (after the opening quote). Returns (end, closed).
pub fn string_body(lang: &Lang, c: &[char], j: usize, q: char, triple: bool) -> (usize, bool) {
    let n = c.len();
    let ml = lang.multiline.contains(&q);
    let mut j = j;
    while j < n {
        let ch = c[j];
        if ch == '\\' {
            j += 2;
            continue;
        }
        if triple {
            if ch == q && j + 2 < n && c[j + 1] == q && c[j + 2] == q {
                return (j + 3, true);
            }
            j += 1;
            continue;
        }
        if ch == q {
            return (j + 1, true);
        }
        if ch == '\n' && !ml {
            return (j, false);
        }
        j += 1;
    }
    (n, false)
}

pub struct StrRes {
    pub end: usize,
    pub closed: bool,
    pub q: char,
    pub triple: bool,
}

/// A string literal starting at `i`, if there is one.
pub fn string_at(lang: &Lang, c: &[char], i: usize) -> Option<StrRes> {
    let q = c[i];
    if !lang.quotes.contains(&q) {
        return None;
    }
    let n = c.len();
    if lang.triple && i + 2 < n && c[i + 1] == q && c[i + 2] == q {
        let (end, closed) = string_body(lang, c, i + 3, q, true);
        return Some(StrRes { end, closed, q, triple: true });
    }
    if lang.lifetimes && q == '\'' {
        // 'a' or '\n' is a char literal, 'a is a lifetime
        let is_char = (i + 1 < n && c[i + 1] == '\\' && c[i + 2..n.min(i + 8)].contains(&'\''))
            || (i + 2 < n && c[i + 2] == '\'' && c[i + 1] != '\'');
        if !is_char {
            return None;
        }
    }
    let (end, closed) = string_body(lang, c, i + 1, q, false);
    Some(StrRes { end, closed, q, triple: false })
}

pub fn highlight(reg: &Registry, lang: &Lang, text: &str) -> Vec<i32> {
    let chars: Vec<char> = text.chars().collect();
    if chars.len() > MAX_CHARS || lang.mode == Mode::Plain {
        return vec![];
    }
    let mut spans: Vec<Span> = Vec::new();
    lex(reg, lang, &chars, 0, &mut spans);
    // char index -> UTF-16 index
    let mut off = Vec::with_capacity(chars.len() + 1);
    let mut u = 0usize;
    for ch in &chars {
        off.push(u);
        u += ch.len_utf16();
    }
    off.push(u);
    let mut out = Vec::with_capacity(spans.len() * 3);
    for (s, e, k) in spans {
        if s < e && e <= chars.len() {
            out.push(off[s] as i32);
            out.push(off[e] as i32);
            out.push(k as i32);
        }
    }
    out
}

pub fn lex(reg: &Registry, lang: &Lang, c: &[char], base: usize, out: &mut Vec<Span>) {
    match lang.mode {
        Mode::Plain => {}
        Mode::Code => code(lang, c, base, out),
        Mode::Markup | Mode::Php => markup(reg, lang, c, base, out),
        Mode::Markdown => markdown(c, base, out),
    }
}

fn next_non_space(c: &[char], mut i: usize) -> Option<usize> {
    while i < c.len() && (c[i] == ' ' || c[i] == '\t') {
        i += 1;
    }
    if i < c.len() { Some(i) } else { None }
}

fn at_line_start(c: &[char], i: usize) -> bool {
    let mut k = i;
    while k > 0 {
        k -= 1;
        if c[k] == '\n' {
            return true;
        }
        if c[k] != ' ' && c[k] != '\t' {
            return false;
        }
    }
    true
}

const DEF_WORDS: [&str; 6] = ["fn", "def", "func", "function", "fun", "sub"];
const TYPE_WORDS: [&str; 12] = ["class", "struct", "enum", "trait", "interface", "impl", "type", "namespace", "module", "object", "record", "extends"];

pub fn code(lang: &Lang, c: &[char], base: usize, out: &mut Vec<Span>) {
    let n = c.len();
    let mut i = 0;
    let mut depth: i32 = 0;
    let mut last = String::new();
    let push = |s: usize, e: usize, k: u8, out: &mut Vec<Span>| out.push((base + s, base + e, k));
    while i < n {
        let ch = c[i];
        if ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r' {
            i += 1;
            continue;
        }
        if lang.line_comments.iter().any(|m| starts(c, i, m)) {
            let mut j = i;
            while j < n && c[j] != '\n' {
                j += 1;
            }
            push(i, j, K_COMMENT, out);
            i = j;
            continue;
        }
        if let Some((o, cl)) = &lang.block {
            if starts(c, i, o) {
                let from = i + o.chars().count();
                let end = find(c, from, cl).map(|p| p + cl.chars().count()).unwrap_or(n);
                push(i, end, K_COMMENT, out);
                i = end;
                last.clear();
                continue;
            }
        }
        if lang.directive && ch == '#' && at_line_start(c, i) {
            let mut j = i;
            while j < n && c[j] != '\n' {
                j += 1;
            }
            push(i, j, K_META, out);
            i = j;
            continue;
        }
        if let Some(r) = string_at(lang, c, i) {
            let mut kind = K_STRING;
            if lang.prop == Prop::Colon && !lang.css {
                if let Some(k) = next_non_space(c, r.end) {
                    if c[k] == ':' {
                        kind = K_PROP;
                    }
                }
            }
            push(i, r.end, kind, out);
            i = r.end;
            last.clear();
            continue;
        }
        let prev_is_part = i > 0 && is_part(c[i - 1]);
        if ch.is_ascii_digit() || (ch == '.' && i + 1 < n && c[i + 1].is_ascii_digit() && !prev_is_part) {
            let hex = ch == '0' && i + 1 < n && matches!(c[i + 1], 'x' | 'X');
            let mut j = i + 1;
            while j < n {
                let d = c[j];
                if d.is_alphanumeric() || d == '_' {
                    j += 1;
                } else if d == '.' && j + 1 < n && c[j + 1].is_ascii_digit() {
                    j += 1;
                } else if (d == '+' || d == '-') && !hex && matches!(c[j - 1], 'e' | 'E') && j + 1 < n && c[j + 1].is_ascii_digit() {
                    j += 1;
                } else if d == '%' && lang.css {
                    j += 1;
                    break;
                } else {
                    break;
                }
            }
            push(i, j, K_NUMBER, out);
            i = j;
            last.clear();
            continue;
        }
        if lang.css && ch == '#' && i + 1 < n && c[i + 1].is_alphanumeric() {
            let mut j = i + 1;
            while j < n && (c[j].is_alphanumeric() || c[j] == '-' || c[j] == '_') {
                j += 1;
            }
            push(i, j, if depth > 0 { K_NUMBER } else { K_TYPE }, out);
            i = j;
            continue;
        }
        if lang.at_meta && ch == '@' && i + 1 < n && is_start(c[i + 1]) {
            let mut j = i + 1;
            while j < n && (is_part(c[j]) || c[j] == '.' || (lang.css && c[j] == '-')) {
                j += 1;
            }
            push(i, j, K_META, out);
            i = j;
            continue;
        }
        if lang.dollar_vars && ch == '$' {
            if i + 1 < n && is_start(c[i + 1]) {
                let mut j = i + 1;
                while j < n && is_part(c[j]) {
                    j += 1;
                }
                push(i, j, K_VAR, out);
                i = j;
                continue;
            }
            if i + 1 < n && (c[i + 1].is_ascii_digit() || "@?#*!$".contains(c[i + 1])) {
                push(i, i + 2, K_VAR, out);
                i += 2;
                continue;
            }
        }
        if ch == '{' {
            depth += 1;
        } else if ch == '}' {
            depth -= 1;
        }
        let dash_start = lang.dash_idents && ch == '-' && i + 1 < n && is_start(c[i + 1]) && !prev_is_part && lang.css;
        if is_start(ch) || (ch == '$' && !lang.dollar_vars) || dash_start {
            let mut j = i + 1;
            while j < n
                && (is_part(c[j])
                    || (c[j] == '$' && !lang.dollar_vars)
                    || (lang.dash_idents && c[j] == '-' && j + 1 < n && is_part(c[j + 1]))
                    || (lang.id_dot() && c[j] == '.' && j + 1 < n && is_start(c[j + 1]) && lang.prop == Prop::Equals))
            {
                j += 1;
            }
            let word: String = c[i..j].iter().collect();
            let key = if lang.nocase { word.to_lowercase() } else { word.clone() };
            let nn = next_non_space(c, j);
            let kind = if lang.kw.contains(&key) {
                Some(K_KEYWORD)
            } else if lang.ty.contains(&key) {
                Some(K_TYPE)
            } else if lang.bi.contains(&key) {
                Some(K_CONST)
            } else if lang.prop == Prop::Colon && is_prop_colon(lang, c, j, nn, depth) {
                Some(K_PROP)
            } else if lang.prop == Prop::Equals && nn.map(|k| c[k] == '=' && !(k + 1 < n && c[k + 1] == '=')).unwrap_or(false) && at_line_start(c, i) {
                Some(K_PROP)
            } else if DEF_WORDS.contains(&last.as_str()) {
                Some(K_FUNC)
            } else if TYPE_WORDS.contains(&last.as_str()) {
                Some(K_TYPE)
            } else if nn.map(|k| c[k] == '(').unwrap_or(false) {
                Some(K_FUNC)
            } else if lang.css && depth <= 0 && i > 0 && c[i - 1] == '.' {
                Some(K_TYPE)
            } else if lang.pascal && ch.is_uppercase() && word.chars().any(|x| x.is_lowercase()) {
                Some(K_TYPE)
            } else if lang.pascal && word.chars().count() > 1 && word.chars().all(|x| x.is_uppercase() || x.is_ascii_digit() || x == '_') {
                Some(K_CONST)
            } else {
                None
            };
            if let Some(k) = kind {
                push(i, j, k, out);
            }
            last = key;
            i = j;
            continue;
        }
        last.clear();
        i += 1;
    }
}

impl Lang {
    fn id_dot(&self) -> bool {
        self.prop == Prop::Equals
    }
}

fn is_prop_colon(lang: &Lang, c: &[char], j: usize, nn: Option<usize>, depth: i32) -> bool {
    let k = match nn {
        Some(k) if c[k] == ':' => k,
        _ => return false,
    };
    let n = c.len();
    if k + 1 < n && c[k + 1] == ':' {
        return false;
    }
    if lang.css {
        if depth <= 0 {
            return false;
        }
        // a selector like `a:hover {` has a '{' before the next ';' or '}'
        let mut m = k + 1;
        while m < n {
            match c[m] {
                '{' => return false,
                ';' | '}' | '\n' => break,
                _ => m += 1,
            }
        }
        return true;
    }
    let _ = j;
    k + 1 >= n || c[k + 1] == ' ' || c[k + 1] == '\t' || c[k + 1] == '\n' || c[k + 1] == '\r' || c[k + 1] == '"' || c[k + 1] == '{' || c[k + 1] == '['
}

fn markup(reg: &Registry, lang: &Lang, c: &[char], base: usize, out: &mut Vec<Span>) {
    let n = c.len();
    let mut i = 0;
    let php = lang.mode == Mode::Php;
    while i < n {
        if c[i] == '<' {
            if starts(c, i, "<!--") {
                let end = find(c, i + 4, "-->").map(|p| p + 3).unwrap_or(n);
                out.push((base + i, base + end, K_COMMENT));
                i = end;
                continue;
            }
            if php && starts(c, i, "<?") && !starts(c, i, "<?xml") {
                let open = if starts(c, i, "<?php") { 5 } else if starts(c, i, "<?=") { 3 } else { 2 };
                let close = find(c, i + open, "?>");
                let code_end = close.unwrap_or(n);
                out.push((base + i, base + i + open, K_META));
                code(lang, &c[i + open..code_end], base + i + open, out);
                if let Some(cp) = close {
                    out.push((base + cp, base + cp + 2, K_META));
                    i = cp + 2;
                } else {
                    i = n;
                }
                continue;
            }
            if starts(c, i, "<!") || starts(c, i, "<?") {
                let mut j = i;
                while j < n && c[j] != '>' {
                    j += 1;
                }
                let end = (j + 1).min(n);
                out.push((base + i, base + end, K_META));
                i = end;
                continue;
            }
            let closing = i + 1 < n && c[i + 1] == '/';
            let ns = if closing { i + 2 } else { i + 1 };
            if ns < n && c[ns].is_alphabetic() {
                i = tag(reg, c, base, i, closing, out);
                continue;
            }
        } else if c[i] == '&' {
            let mut j = i + 1;
            while j < n && j < i + 12 && (c[j].is_alphanumeric() || c[j] == '#') {
                j += 1;
            }
            if j < n && c[j] == ';' && j > i + 1 {
                out.push((base + i, base + j + 1, K_CONST));
                i = j + 1;
                continue;
            }
        }
        i += 1;
    }
}

/// Lexes one tag starting at `st`. Returns the index after it (and after script/style bodies).
fn tag(reg: &Registry, c: &[char], base: usize, st: usize, closing: bool, out: &mut Vec<Span>) -> usize {
    let n = c.len();
    let mut j = st + if closing { 2 } else { 1 };
    let ns = j;
    while j < n && (c[j].is_alphanumeric() || matches!(c[j], '-' | ':' | '_' | '.')) {
        j += 1;
    }
    let name: String = c[ns..j].iter().collect::<String>().to_lowercase();
    out.push((base + st, base + j, K_TAG));
    let mut self_close = false;
    loop {
        while j < n && c[j].is_whitespace() {
            j += 1;
        }
        if j >= n {
            break;
        }
        if c[j] == '>' {
            out.push((base + j, base + j + 1, K_TAG));
            j += 1;
            break;
        }
        if c[j] == '/' && j + 1 < n && c[j + 1] == '>' {
            out.push((base + j, base + j + 2, K_TAG));
            j += 2;
            self_close = true;
            break;
        }
        if c[j] == '<' {
            break;
        }
        if c[j] == '"' || c[j] == '\'' {
            let q = c[j];
            let mut k = j + 1;
            while k < n && c[k] != q {
                k += 1;
            }
            let e = (k + 1).min(n);
            out.push((base + j, base + e, K_STRING));
            j = e;
            continue;
        }
        let k0 = j;
        while j < n && !c[j].is_whitespace() && !matches!(c[j], '=' | '/' | '>' | '"' | '\'' | '<') {
            j += 1;
        }
        if j == k0 {
            j += 1;
            continue;
        }
        out.push((base + k0, base + j, K_ATTR));
        let mut m = j;
        while m < n && c[m].is_whitespace() {
            m += 1;
        }
        if m < n && c[m] == '=' {
            m += 1;
            while m < n && c[m].is_whitespace() {
                m += 1;
            }
            if m < n && (c[m] == '"' || c[m] == '\'') {
                let q = c[m];
                let mut k = m + 1;
                while k < n && c[k] != q {
                    k += 1;
                }
                let e = (k + 1).min(n);
                out.push((base + m, base + e, K_STRING));
                j = e;
            } else {
                let v0 = m;
                while m < n && !c[m].is_whitespace() && c[m] != '>' {
                    m += 1;
                }
                if m > v0 {
                    out.push((base + v0, base + m, K_STRING));
                }
                j = m;
            }
        }
    }
    if !closing && !self_close && (name == "script" || name == "style") {
        let end = find_ci(c, j, &format!("</{}", name)).unwrap_or(n);
        let embedded = reg.get(if name == "script" { "javascript" } else { "css" });
        if let Some(l) = embedded {
            code(l, &c[j..end], base + j, out);
        }
        return end;
    }
    j
}

fn markdown(c: &[char], base: usize, out: &mut Vec<Span>) {
    let n = c.len();
    let mut ls = 0;
    let mut fence = false;
    while ls <= n {
        let mut le = ls;
        while le < n && c[le] != '\n' {
            le += 1;
        }
        let line = &c[ls..le];
        let mut lead = 0;
        while lead < line.len() && (line[lead] == ' ' || line[lead] == '\t') {
            lead += 1;
        }
        let rest = &line[lead..];
        let rs: String = rest.iter().take(3).collect();
        if rs == "```" || rs == "~~~" {
            fence = !fence;
            out.push((base + ls, base + le, K_STRING));
        } else if fence {
            if le > ls {
                out.push((base + ls, base + le, K_STRING));
            }
        } else if !rest.is_empty() && rest[0] == '#' {
            let h = rest.iter().take_while(|x| **x == '#').count();
            if h <= 6 && (rest.len() == h || rest[h] == ' ') {
                out.push((base + ls, base + le, K_HEAD));
            }
        } else if !rest.is_empty() && rest[0] == '>' {
            out.push((base + ls, base + le, K_COMMENT));
        } else if rest.len() >= 3 && rest.iter().all(|x| *x == '-') || rest.len() >= 3 && rest.iter().all(|x| *x == '*') || rest.len() >= 3 && rest.iter().all(|x| *x == '_') {
            out.push((base + ls, base + le, K_COMMENT));
        } else if !rest.is_empty() {
            let mut st = lead;
            if rest.len() >= 2 && matches!(rest[0], '-' | '*' | '+') && rest[1] == ' ' {
                out.push((base + ls + lead, base + ls + lead + 1, K_KEYWORD));
                st = lead + 1;
            } else {
                let d = rest.iter().take_while(|x| x.is_ascii_digit()).count();
                if d > 0 && d + 1 < rest.len() && matches!(rest[d], '.' | ')') && rest[d + 1] == ' ' {
                    out.push((base + ls + lead, base + ls + lead + d + 1, K_KEYWORD));
                    st = lead + d + 1;
                }
            }
            inline(line, st, base + ls, out);
        }
        ls = le + 1;
    }
}

fn inline(line: &[char], from: usize, base: usize, out: &mut Vec<Span>) {
    let n = line.len();
    let mut i = from;
    while i < n {
        let ch = line[i];
        if ch == '`' {
            if let Some(e) = (i + 1..n).find(|&k| line[k] == '`') {
                out.push((base + i, base + e + 1, K_STRING));
                i = e + 1;
                continue;
            }
        } else if (ch == '*' || ch == '_') && i + 1 < n && line[i + 1] == ch {
            let pat: String = [ch, ch].iter().collect();
            if let Some(e) = find(line, i + 2, &pat) {
                if e > i + 2 {
                    out.push((base + i, base + e + 2, K_EMPH));
                    i = e + 2;
                    continue;
                }
            }
        } else if ch == '[' {
            if let Some(e) = find(line, i + 1, "](") {
                if let Some(p) = (e + 2..n).find(|&k| line[k] == ')') {
                    out.push((base + i, base + e + 1, K_ATTR));
                    out.push((base + e + 1, base + p + 1, K_STRING));
                    i = p + 1;
                    continue;
                }
            }
        }
        i += 1;
    }
}
