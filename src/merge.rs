//! Three-way text merge (diff3 style) for the Connections merge tool.
//! Lines are compared exactly; edits that touch or overlap become a conflict block.

struct Hunk<'a> {
    bs: usize,
    be: usize,
    lines: Vec<&'a str>,
}

pub struct Merged {
    pub text: String,
    pub conflicts: usize,
}

const MAX_CELLS: usize = 4_000_000;

fn hunks<'a>(base: &[&'a str], other: &[&'a str]) -> Option<Vec<Hunk<'a>>> {
    let mut p = 0;
    while p < base.len() && p < other.len() && base[p] == other[p] {
        p += 1;
    }
    let mut s = 0;
    while s < base.len() - p && s < other.len() - p && base[base.len() - 1 - s] == other[other.len() - 1 - s] {
        s += 1;
    }
    let a = &base[p..base.len() - s];
    let b = &other[p..other.len() - s];
    if a.is_empty() && b.is_empty() {
        return Some(vec![]);
    }
    if (a.len() + 1) * (b.len() + 1) > MAX_CELLS {
        return None;
    }
    let w = b.len() + 1;
    let mut t = vec![0u32; (a.len() + 1) * w];
    for i in (0..a.len()).rev() {
        for j in (0..b.len()).rev() {
            t[i * w + j] = if a[i] == b[j] { t[(i + 1) * w + j + 1] + 1 } else { t[(i + 1) * w + j].max(t[i * w + j + 1]) };
        }
    }
    let mut out = Vec::new();
    let (mut i, mut j) = (0, 0);
    let (mut hi, mut hj) = (0, 0); // start of the current unmatched gap
    while i < a.len() && j < b.len() {
        if a[i] == b[j] {
            if hi < i || hj < j {
                out.push(Hunk { bs: p + hi, be: p + i, lines: other[p + hj..p + j].to_vec() });
            }
            i += 1;
            j += 1;
            hi = i;
            hj = j;
        } else if t[(i + 1) * w + j] >= t[i * w + j + 1] {
            i += 1;
        } else {
            j += 1;
        }
    }
    if hi < a.len() || hj < b.len() {
        out.push(Hunk { bs: p + hi, be: p + a.len(), lines: other[p + hj..p + b.len()].to_vec() });
    }
    Some(out)
}

fn apply(base: &[&str], hs: &[&Hunk], gs: usize, ge: usize) -> String {
    let mut s = String::new();
    let mut c = gs;
    for h in hs {
        for l in &base[c..h.bs] {
            s.push_str(l);
        }
        for l in &h.lines {
            s.push_str(l);
        }
        c = h.be;
    }
    for l in &base[c..ge] {
        s.push_str(l);
    }
    s
}

fn nl(mut s: String) -> String {
    if !s.is_empty() && !s.ends_with('\n') {
        s.push('\n');
    }
    s
}

/// None when the files are too large to diff here.
pub fn merge3(base: &str, ours: &str, theirs: &str, ours_label: &str, theirs_label: &str) -> Option<Merged> {
    let b: Vec<&str> = base.split_inclusive('\n').collect();
    let o: Vec<&str> = ours.split_inclusive('\n').collect();
    let t: Vec<&str> = theirs.split_inclusive('\n').collect();
    let ha = hunks(&b, &o)?;
    let hb = hunks(&b, &t)?;
    let (mut i, mut j) = (0usize, 0usize);
    let mut pos = 0usize;
    let mut out = String::new();
    let mut conflicts = 0;
    while i < ha.len() || j < hb.len() {
        let mut ga: Vec<&Hunk> = vec![];
        let mut gb: Vec<&Hunk> = vec![];
        let take_a = match (ha.get(i), hb.get(j)) {
            (Some(a), Some(c)) => a.bs <= c.bs,
            (Some(_), None) => true,
            _ => false,
        };
        let (gs, mut ge);
        if take_a {
            gs = ha[i].bs;
            ge = ha[i].be;
            ga.push(&ha[i]);
            i += 1;
        } else {
            gs = hb[j].bs;
            ge = hb[j].be;
            gb.push(&hb[j]);
            j += 1;
        }
        loop {
            let mut moved = false;
            if let Some(a) = ha.get(i) {
                if a.bs <= ge {
                    ge = ge.max(a.be);
                    ga.push(a);
                    i += 1;
                    moved = true;
                }
            }
            if let Some(c) = hb.get(j) {
                if c.bs <= ge {
                    ge = ge.max(c.be);
                    gb.push(c);
                    j += 1;
                    moved = true;
                }
            }
            if !moved {
                break;
            }
        }
        for l in &b[pos..gs] {
            out.push_str(l);
        }
        pos = ge;
        let ot = if ga.is_empty() { None } else { Some(apply(&b, &ga, gs, ge)) };
        let tt = if gb.is_empty() { None } else { Some(apply(&b, &gb, gs, ge)) };
        match (ot, tt) {
            (Some(x), None) | (None, Some(x)) => out.push_str(&x),
            (Some(x), Some(y)) => {
                if x == y {
                    out.push_str(&x);
                } else {
                    conflicts += 1;
                    out.push_str(&format!("<<<<<<< {}\n{}=======\n{}>>>>>>> {}\n", ours_label, nl(x), nl(y), theirs_label));
                }
            }
            _ => {}
        }
    }
    for l in &b[pos..] {
        out.push_str(l);
    }
    Some(Merged { text: out, conflicts })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn m(b: &str, o: &str, t: &str) -> Merged {
        merge3(b, o, t, "mine", "theirs").unwrap()
    }

    #[test]
    fn clean_merge_of_separate_edits() {
        let r = m("a\nb\nc\nd\ne\n", "A\nb\nc\nd\ne\n", "a\nb\nc\nd\nE\n");
        assert_eq!(r.text, "A\nb\nc\nd\nE\n");
        assert_eq!(r.conflicts, 0);
    }

    #[test]
    fn same_change_both_sides() {
        let r = m("a\nb\n", "a\nX\n", "a\nX\n");
        assert_eq!((r.text.as_str(), r.conflicts), ("a\nX\n", 0));
    }

    #[test]
    fn overlapping_change_conflicts() {
        let r = m("a\nb\nc\n", "a\nB1\nc\n", "a\nB2\nc\n");
        assert_eq!(r.conflicts, 1);
        assert_eq!(r.text, "a\n<<<<<<< mine\nB1\n=======\nB2\n>>>>>>> theirs\nc\n");
    }

    #[test]
    fn insert_and_delete() {
        let r = m("a\nb\nc\n", "a\nb\nc\nnew\n", "b\nc\n");
        assert_eq!((r.text.as_str(), r.conflicts), ("b\nc\nnew\n", 0));
    }

    #[test]
    fn delete_vs_edit_conflicts() {
        let r = m("a\nb\nc\n", "a\nc\n", "a\nB\nc\n");
        assert_eq!(r.conflicts, 1);
        assert!(r.text.contains("<<<<<<< mine\n=======\nB\n>>>>>>> theirs"));
    }

    #[test]
    fn no_trailing_newline_and_empty() {
        assert_eq!(m("", "x", "x").text, "x");
        assert_eq!(m("a", "a", "a").conflicts, 0);
        let r = m("a\nb\nc", "a\nb\nc\nd", "z\nb\nc");
        assert_eq!((r.text.as_str(), r.conflicts), ("z\nb\nc\nd", 0));
    }

    #[test]
    fn too_big_returns_none() {
        let big: String = (0..3000).map(|i| format!("{}\n", i)).collect();
        let other: String = (0..3000).map(|i| format!("x{}\n", i)).collect();
        assert!(merge3(&big, &other, &big, "a", "b").is_none());
    }
}
