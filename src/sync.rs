//! Helpers for GitHub sync: three-way change planning and path safety.

use std::collections::{BTreeMap, HashMap};

fn tree(s: &str) -> HashMap<&str, &str> {
    s.lines()
        .filter_map(|l| {
            let mut it = l.splitn(2, '\t');
            match (it.next(), it.next()) {
                (Some(p), Some(h)) if !p.is_empty() => Some((p, h.trim())),
                _ => None,
            }
        })
        .collect()
}

fn render(ops: BTreeMap<&str, &str>) -> String {
    ops.iter().map(|(p, o)| format!("{}\t{}", o, p)).collect::<Vec<_>>().join("\n")
}

/// What must be sent to GitHub. `base` = tree at the last sync, `local` = files here, `remote` = GitHub now.
pub fn plan_push(base: &str, local: &str, remote: &str) -> String {
    let (b, l, r) = (tree(base), tree(local), tree(remote));
    let mut ops: BTreeMap<&str, &str> = BTreeMap::new();
    for (p, ls) in &l {
        let rs = r.get(p);
        if rs == Some(ls) {
            continue;
        }
        let bs = b.get(p);
        let local_changed = bs != Some(ls);
        match rs {
            None => {
                if bs.is_none() {
                    ops.insert(p, "add");
                } else if local_changed {
                    ops.insert(p, "conflict");
                }
            }
            Some(_) => {
                if !local_changed {
                    continue;
                }
                if rs != bs {
                    ops.insert(p, "conflict");
                } else {
                    ops.insert(p, "mod");
                }
            }
        }
    }
    for (p, bs) in &b {
        if l.contains_key(p) {
            continue;
        }
        if let Some(rs) = r.get(p) {
            ops.insert(p, if rs == bs { "del" } else { "conflict" });
        }
    }
    render(ops)
}

/// What must change on this device to match GitHub.
pub fn plan_pull(base: &str, local: &str, remote: &str) -> String {
    let (b, l, r) = (tree(base), tree(local), tree(remote));
    let mut ops: BTreeMap<&str, &str> = BTreeMap::new();
    for (p, rs) in &r {
        let ls = l.get(p);
        if ls == Some(rs) {
            continue;
        }
        let bs = b.get(p);
        let remote_changed = bs != Some(rs);
        match ls {
            None => {
                if bs.is_none() {
                    ops.insert(p, "add");
                } else if remote_changed {
                    ops.insert(p, "conflict");
                }
            }
            Some(_) => {
                if !remote_changed {
                    continue;
                }
                if ls != bs {
                    ops.insert(p, "conflict");
                } else {
                    ops.insert(p, "mod");
                }
            }
        }
    }
    for (p, bs) in &b {
        if r.contains_key(p) {
            continue;
        }
        if let Some(ls) = l.get(p) {
            ops.insert(p, if ls == bs { "del" } else { "conflict" });
        }
    }
    render(ops)
}

/// Clean relative path with '/' separators, or "" if it could escape the project folder.
pub fn safe_path(p: &str) -> String {
    if p.contains('\0') {
        return String::new();
    }
    let p = p.replace('\\', "/");
    if p.starts_with('/') {
        return String::new();
    }
    let mut parts: Vec<&str> = Vec::new();
    for seg in p.split('/') {
        match seg {
            "" | "." => {}
            ".." => return String::new(),
            s if s.len() == 2 && s.ends_with(':') => return String::new(),
            s => parts.push(s),
        }
    }
    parts.join("/")
}

const IGNORED: [&str; 8] = [".git", ".anvil", "node_modules", "__pycache__", ".gradle", ".idea", ".DS_Store", "Thumbs.db"];

pub fn is_ignored(p: &str) -> bool {
    p.split('/').any(|s| IGNORED.contains(&s))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn push_cases() {
        let base = "a\t1\nb\t1\nc\t1\nd\t1";
        let local = "a\t1\nb\t2\nd\t2\ne\t9\nf\t5";
        let remote = "a\t1\nb\t1\nc\t1\nd\t3\nf\t5\ng\t7";
        let p = plan_push(base, local, remote);
        assert_eq!(p, "mod\tb\ndel\tc\nconflict\td\nadd\te");
    }

    #[test]
    fn first_push_without_base() {
        let p = plan_push("", "a\t1\nb\t2", "a\t1\nb\t3\nc\t4");
        assert_eq!(p, "conflict\tb");
        let p = plan_push("", "a\t1\nn\t2", "a\t1");
        assert_eq!(p, "add\tn");
    }

    #[test]
    fn pull_cases() {
        let base = "a\t1\nb\t1\nc\t1";
        let local = "a\t1\nb\t2\nc\t1";
        let remote = "a\t5\nb\t3\nd\t4";
        let p = plan_pull(base, local, remote);
        assert_eq!(p, "mod\ta\nconflict\tb\ndel\tc\nadd\td");
    }

    #[test]
    fn paths() {
        assert_eq!(safe_path("./a//b/c.txt"), "a/b/c.txt");
        assert_eq!(safe_path("../x"), "");
        assert_eq!(safe_path("a/../../x"), "");
        assert_eq!(safe_path("/etc/passwd"), "");
        assert_eq!(safe_path("a\\b"), "a/b");
        assert!(is_ignored("x/node_modules/y"));
        assert!(!is_ignored("src/main.rs"));
    }
}
