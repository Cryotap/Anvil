//! The Reformat button. These are careful tidy-up formatters (indentation, trailing spaces,
//! blank lines, final newline; JSON is fully re-printed). They never reorder or rewrite code.

use crate::json;
use crate::lang::{Fmt, Lang, Registry};
use crate::lex::{find, string_at, string_body, starts};

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Lit {
    None,
    Block,
    Str(char, bool),
}

pub struct LineInfo {
    pub leading: usize,
    pub opens: i32,
    pub closes: i32,
}

/// Scans one line (no newline). Tracks brackets outside strings and comments and the
/// literal state that carries over to the next line.
pub fn scan_line(lang: &Lang, line: &[char], st: &mut Lit) -> LineInfo {
    let n = line.len();
    let mut i = 0;
    let mut info = LineInfo { leading: 0, opens: 0, closes: 0 };
    let mut leading = true;
    match *st {
        Lit::Block => {
            let close = lang.block.as_ref().map(|b| b.1.clone()).unwrap_or_default();
            match find(line, 0, &close) {
                Some(p) => {
                    i = p + close.chars().count();
                    *st = Lit::None;
                    leading = false;
                }
                None => return info,
            }
        }
        Lit::Str(q, triple) => {
            let (end, closed) = string_body(lang, line, 0, q, triple);
            if !closed {
                return info;
            }
            i = end;
            *st = Lit::None;
            leading = false;
        }
        Lit::None => {}
    }
    while i < n {
        let ch = line[i];
        if ch == ' ' || ch == '\t' {
            i += 1;
            continue;
        }
        if lang.line_comments.iter().any(|m| starts(line, i, m)) {
            break;
        }
        if let Some((o, cl)) = &lang.block {
            if starts(line, i, o) {
                match find(line, i + o.chars().count(), cl) {
                    Some(p) => {
                        i = p + cl.chars().count();
                        leading = false;
                        continue;
                    }
                    None => {
                        *st = Lit::Block;
                        break;
                    }
                }
            }
        }
        if let Some(r) = string_at(lang, line, i) {
            leading = false;
            if !r.closed && (r.triple || lang.multiline.contains(&r.q)) {
                *st = Lit::Str(r.q, r.triple);
                break;
            }
            i = r.end.max(i + 1);
            continue;
        }
        match ch {
            '{' | '[' | '(' => {
                info.opens += 1;
                leading = false;
            }
            '}' | ']' | ')' => {
                info.closes += 1;
                if leading {
                    info.leading += 1;
                }
            }
            _ => leading = false,
        }
        i += 1;
    }
    info
}

struct Out {
    lines: Vec<String>,
    blanks: usize,
    max_blank: usize,
}

impl Out {
    fn new(max_blank: usize) -> Out {
        Out { lines: vec![], blanks: 0, max_blank }
    }
    fn line(&mut self, s: String) {
        self.blanks = 0;
        self.lines.push(s);
    }
    fn blank(&mut self) {
        if self.lines.is_empty() {
            return;
        }
        if self.blanks < self.max_blank {
            self.lines.push(String::new());
        }
        self.blanks += 1;
    }
    fn raw(&mut self, s: &str) {
        self.blanks = 0;
        self.lines.push(s.to_string());
    }
    fn finish(mut self) -> String {
        while self.lines.last().map(|l| l.trim().is_empty()).unwrap_or(false) {
            self.lines.pop();
        }
        if self.lines.is_empty() {
            return String::new();
        }
        let mut s = self.lines.join("\n");
        s.push('\n');
        s
    }
}

pub fn format(reg: &Registry, lang: &Lang, text: &str, tab: usize, use_tabs: bool) -> Result<String, String> {
    let text = text.replace("\r\n", "\n").replace('\r', "\n");
    let tab = tab.clamp(1, 8);
    let unit = if use_tabs { "\t".to_string() } else { " ".repeat(tab) };
    match lang.fmt {
        Fmt::None => Err(format!("There is no formatter for {}", lang.name)),
        Fmt::Json => {
            if text.trim().is_empty() {
                return Ok(String::new());
            }
            let v = json::parse(&text).map_err(|e| e.text())?;
            let mut s = json::pretty(&v, &unit);
            s.push('\n');
            Ok(s)
        }
        Fmt::Braces => Ok(braces(lang, &text, &unit, 1)),
        Fmt::Indent => Ok(indent_fmt(lang, &text, &unit, tab, 2)),
        Fmt::Markup => Ok(markup(reg, &text, &unit, 1)),
        Fmt::Basic => Ok(basic(lang, &text)),
    }
}

fn basic(lang: &Lang, text: &str) -> String {
    let md = lang.id == "markdown";
    let mut out = Out::new(1);
    let mut fence = false;
    for raw in text.split('\n') {
        let t = raw.trim_end();
        if md && t.trim_start().starts_with("```") {
            fence = !fence;
        }
        if fence {
            out.raw(raw.trim_end_matches([' ', '\t']));
            continue;
        }
        if t.is_empty() {
            out.blank();
        } else if md && raw.ends_with("  ") {
            out.line(format!("{}  ", t));
        } else {
            out.line(t.to_string());
        }
    }
    out.finish()
}

fn braces(lang: &Lang, text: &str, unit: &str, max_blank: usize) -> String {
    let mut out = Out::new(max_blank);
    let mut st = Lit::None;
    let mut depth: i32 = 0;
    let mut block_indent: Option<String> = None;
    for raw in text.split('\n') {
        let chars: Vec<char> = raw.chars().collect();
        if st != Lit::None {
            let was_block = st == Lit::Block;
            let t = raw.trim();
            let line = if was_block {
                match &block_indent {
                    Some(bi) if t.starts_with('*') => format!("{} {}", bi, t),
                    _ => raw.trim_end().to_string(),
                }
            } else {
                raw.to_string()
            };
            let info = scan_line(lang, &chars, &mut st);
            depth = (depth + info.opens - info.closes).max(0);
            if st != Lit::Block {
                block_indent = None;
            }
            out.raw(&line);
            continue;
        }
        let t = raw.trim();
        if t.is_empty() {
            out.blank();
            continue;
        }
        let tc: Vec<char> = t.chars().collect();
        let info = scan_line(lang, &tc, &mut st);
        let level = (depth - info.leading as i32).max(0) as usize;
        let ind = unit.repeat(level);
        if st == Lit::Block {
            block_indent = Some(ind.clone());
        }
        out.line(format!("{}{}", ind, t));
        depth = (depth + info.opens - info.closes).max(0);
    }
    out.finish()
}

fn width(lead: &str, tab: usize) -> usize {
    lead.chars().map(|c| if c == '\t' { tab } else { 1 }).sum()
}

fn indent_fmt(lang: &Lang, text: &str, unit: &str, tab: usize, max_blank: usize) -> String {
    let mut out = Out::new(max_blank);
    let mut stack: Vec<usize> = vec![0];
    let mut st = Lit::None;
    let mut bd: i32 = 0;
    let mut backslash = false;
    let mut logical_old = 0usize;
    let mut logical_new = String::new();
    for raw in text.split('\n') {
        let chars: Vec<char> = raw.chars().collect();
        if st != Lit::None {
            let line = if st == Lit::Block { raw.trim_end().to_string() } else { raw.to_string() };
            let info = scan_line(lang, &chars, &mut st);
            bd = (bd + info.opens - info.closes).max(0);
            out.raw(&line);
            continue;
        }
        let t = raw.trim();
        if t.is_empty() {
            out.blank();
            continue;
        }
        let lead = &raw[..raw.len() - raw.trim_start().len()];
        let w = width(lead, tab);
        let tc: Vec<char> = t.chars().collect();
        let is_comment = lang.line_comments.iter().any(|m| starts(&tc, 0, m));
        let line;
        if bd > 0 || backslash {
            let extra = w.saturating_sub(logical_old);
            line = format!("{}{}{}", logical_new, " ".repeat(extra), t);
        } else if is_comment {
            let level = stack.iter().filter(|&&s| s <= w).count().saturating_sub(1);
            line = format!("{}{}", unit.repeat(level), t);
        } else {
            while stack.len() > 1 && *stack.last().unwrap() > w {
                stack.pop();
            }
            if *stack.last().unwrap() < w {
                stack.push(w);
            }
            logical_old = w;
            logical_new = unit.repeat(stack.len() - 1);
            line = format!("{}{}", logical_new, t);
        }
        let info = scan_line(lang, &tc, &mut st);
        bd = (bd + info.opens - info.closes).max(0);
        backslash = t.ends_with('\\') && !is_comment;
        out.line(line);
    }
    out.finish()
}

const VOID: [&str; 16] = [
    "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr", "command", "keygen",
];

fn tag_end(c: &[char], from: usize) -> Option<usize> {
    let mut i = from;
    let mut q: Option<char> = None;
    while i < c.len() {
        match q {
            Some(qc) => {
                if c[i] == qc {
                    q = None;
                }
            }
            None => {
                if c[i] == '"' || c[i] == '\'' {
                    q = Some(c[i]);
                } else if c[i] == '>' {
                    return Some(i);
                }
            }
        }
        i += 1;
    }
    None
}

fn markup(reg: &Registry, text: &str, unit: &str, max_blank: usize) -> String {
    let mut out = Out::new(max_blank);
    let mut depth: i32 = 0;
    let mut in_comment = false;
    let mut raw_tag: Option<String> = None;
    let mut inner_depth: i32 = 0;
    let mut inner_st = Lit::None;
    let mut pending: Option<String> = None;
    for raw in text.split('\n') {
        if in_comment {
            out.raw(raw.trim_end());
            if raw.contains("-->") {
                in_comment = false;
            }
            continue;
        }
        if let Some(name) = raw_tag.clone() {
            let lower = raw.to_lowercase();
            if !lower.contains(&format!("</{}", name)) {
                if name == "script" || name == "style" {
                    let t = raw.trim();
                    if t.is_empty() {
                        out.blank();
                        continue;
                    }
                    let lang = reg.get(if name == "script" { "javascript" } else { "css" });
                    if let Some(l) = lang {
                        let tc: Vec<char> = t.chars().collect();
                        if inner_st != Lit::None {
                            let info = scan_line(l, &tc, &mut inner_st);
                            inner_depth = (inner_depth + info.opens - info.closes).max(0);
                            out.raw(raw.trim_end());
                            continue;
                        }
                        let info = scan_line(l, &tc, &mut inner_st);
                        let level = depth + (inner_depth - info.leading as i32).max(0);
                        inner_depth = (inner_depth + info.opens - info.closes).max(0);
                        out.line(format!("{}{}", unit.repeat(level.max(0) as usize), t));
                        continue;
                    }
                }
                out.raw(raw);
                continue;
            }
            raw_tag = None;
            inner_depth = 0;
            inner_st = Lit::None;
            if name == "pre" || name == "textarea" {
                out.raw(raw);
                depth = (depth - 1).max(0);
                continue;
            }
        }
        let t = raw.trim();
        if t.is_empty() {
            out.blank();
            continue;
        }
        let c: Vec<char> = t.chars().collect();
        let n = c.len();
        let mut i = 0;
        let mut leading = true;
        let mut leading_closers = 0i32;
        let mut opens = 0i32;
        let mut closes = 0i32;
        let mut continuation = false;
        let mut starts_with_gt = false;
        if let Some(pname) = pending.take() {
            continuation = true;
            starts_with_gt = c[0] == '>' || starts(&c, 0, "/>");
            match tag_end(&c, 0) {
                Some(j) => {
                    let selfc = j > 0 && c[j - 1] == '/';
                    if !selfc && !VOID.contains(&pname.as_str()) {
                        opens += 1;
                    }
                    i = j + 1;
                    leading = false;
                }
                None => {
                    pending = Some(pname);
                    let lvl = depth + 1;
                    out.line(format!("{}{}", unit.repeat(lvl.max(0) as usize), t));
                    continue;
                }
            }
        }
        while i < n {
            if starts(&c, i, "<!--") {
                match find(&c, i + 4, "-->") {
                    Some(p) => i = p + 3,
                    None => {
                        in_comment = true;
                        break;
                    }
                }
                leading = false;
                continue;
            }
            if c[i] == '<' && i + 1 < n {
                if c[i + 1] == '/' && i + 2 < n && c[i + 2].is_alphabetic() {
                    closes += 1;
                    if leading {
                        leading_closers += 1;
                    }
                    i = tag_end(&c, i).map(|j| j + 1).unwrap_or(n);
                    continue;
                }
                if c[i + 1].is_alphabetic() {
                    leading = false;
                    let mut j = i + 1;
                    while j < n && (c[j].is_alphanumeric() || matches!(c[j], '-' | ':' | '_' | '.')) {
                        j += 1;
                    }
                    let name: String = c[i + 1..j].iter().collect::<String>().to_lowercase();
                    match tag_end(&c, j) {
                        None => {
                            pending = Some(name);
                            break;
                        }
                        Some(e) => {
                            let selfc = e > 0 && c[e - 1] == '/';
                            if !selfc && !VOID.contains(&name.as_str()) {
                                opens += 1;
                                if matches!(name.as_str(), "script" | "style" | "pre" | "textarea") {
                                    let rest: String = c[e + 1..].iter().collect::<String>().to_lowercase();
                                    if !rest.contains(&format!("</{}", name)) {
                                        raw_tag = Some(name);
                                        break;
                                    }
                                }
                            }
                            i = e + 1;
                            continue;
                        }
                    }
                }
                if c[i + 1] == '!' || c[i + 1] == '?' {
                    leading = false;
                    i = tag_end(&c, i).map(|j| j + 1).unwrap_or(n);
                    continue;
                }
            }
            if !c[i].is_whitespace() {
                leading = false;
            }
            i += 1;
        }
        let mut level = depth - leading_closers;
        if continuation && !starts_with_gt {
            level += 1;
        }
        out.line(format!("{}{}", unit.repeat(level.max(0) as usize), t));
        depth = (depth + opens - closes).max(0);
    }
    out.finish()
}
