use crate::lang::Registry;
use crate::{format_text, highlight_ids};

fn fmt(id: &str, s: &str) -> String {
    let r = Registry::new();
    let out = format_text(&r, id, s, 4, false);
    assert!(out.starts_with('0'), "format failed: {}", out);
    out[1..].to_string()
}

fn kinds(id: &str, s: &str) -> Vec<(String, i32)> {
    let r = Registry::new();
    let v = highlight_ids(&r, id, s);
    let u: Vec<u16> = s.encode_utf16().collect();
    v.chunks(3).map(|t| (String::from_utf16_lossy(&u[t[0] as usize..t[1] as usize]), t[2])).collect()
}

#[test]
fn detect() {
    let r = Registry::new();
    assert_eq!(r.detect("src/Main.KT"), "kotlin");
    assert_eq!(r.detect("index.php"), "php");
    assert_eq!(r.detect("README"), "plaintext");
    assert_eq!(r.detect("a/b/style.css"), "css");
    assert_eq!(r.detect(".bashrc"), "shell");
}

#[test]
fn highlight_rust() {
    let k = kinds("rust", "fn main<'a>(x: &'a str) { let n = 42; // hi\n println!(\"s\"); }");
    assert!(k.contains(&("fn".into(), 1)));
    assert!(k.contains(&("main".into(), 6)));
    assert!(k.contains(&("42".into(), 4)));
    assert!(k.contains(&("// hi".into(), 5)));
    assert!(k.contains(&("\"s\"".into(), 3)));
    assert!(k.contains(&("str".into(), 2)));
}

#[test]
fn highlight_utf16_offsets() {
    let k = kinds("javascript", "const s = \"😀\"; let x = 1;");
    assert!(k.contains(&("\"😀\"".into(), 3)));
    assert!(k.contains(&("1".into(), 4)));
}

#[test]
fn highlight_html_with_script() {
    let k = kinds("html", "<!doctype html>\n<div class=\"a\">x &amp; y</div>\n<script>let a = 1;</script>");
    assert!(k.contains(&("<div".into(), 8)));
    assert!(k.contains(&("class".into(), 9)));
    assert!(k.contains(&("\"a\"".into(), 3)));
    assert!(k.contains(&("&amp;".into(), 11)));
    assert!(k.contains(&("let".into(), 1)));
}

#[test]
fn highlight_php_and_json_and_css() {
    let k = kinds("php", "<h1><?php echo $name; ?></h1>");
    assert!(k.contains(&("echo".into(), 1)));
    assert!(k.contains(&("$name".into(), 12)));
    let k = kinds("json", "{\"a\": [1, true, \"x\"]}");
    assert!(k.contains(&("\"a\"".into(), 7)));
    assert!(k.contains(&("true".into(), 11)));
    let k = kinds("css", ".card:hover { color: #fff; margin: 10px; }");
    assert!(k.contains(&("color".into(), 7)));
    assert!(k.contains(&("#fff".into(), 4)));
    assert!(!k.contains(&("card".into(), 7)));
}

#[test]
fn spans_sorted_and_disjoint() {
    let r = Registry::new();
    for id in ["rust", "html", "php", "markdown", "css", "python", "yaml"] {
        let src = "<?php\n# x\n```\n<a href='x'>y</a>\n.b{c:d}\n'''\nfn f()";
        let v = highlight_ids(&r, id, src);
        let mut last = 0;
        for t in v.chunks(3) {
            assert!(t[0] >= last && t[1] > t[0], "{} overlap", id);
            last = t[1];
        }
    }
}

#[test]
fn format_braces() {
    let src = "function f(a,\n b) {\nif (a) {\nreturn \"}\";\n}\n  else {\nx();\n}\n}\n\n\n\nconst o = {\na: [\n1,\n2\n],\n};  \n";
    let out = fmt("javascript", src);
    assert_eq!(
        out,
        "function f(a,\n    b) {\n    if (a) {\n        return \"}\";\n    }\n    else {\n        x();\n    }\n}\n\nconst o = {\n    a: [\n        1,\n        2\n    ],\n};\n"
    );
}

#[test]
fn format_rust_lifetimes_and_comments() {
    let out = fmt("rust", "fn f<'a>(x: &'a str) -> &'a str {\n/* a\n  * b\n */\nx\n}\n");
    assert_eq!(out, "fn f<'a>(x: &'a str) -> &'a str {\n    /* a\n     * b\n     */\n    x\n}\n");
}

#[test]
fn format_json() {
    assert_eq!(fmt("json", "{\"a\":[1,2],\"b\":{}}"), "{\n    \"a\": [\n        1,\n        2\n    ],\n    \"b\": {}\n}\n");
    let r = Registry::new();
    let e = format_text(&r, "json", "{\"a\": }", 4, false);
    assert!(e.starts_with('1'));
}

#[test]
fn format_python() {
    let src = "def f(x):\n  if x:\n    return [1,\n        2]\n  else:\n    return 0\n\n\n\n\nclass A:\n\tdef g(self):\n\t\tpass\n";
    let out = fmt("python", src);
    assert_eq!(out, "def f(x):\n    if x:\n        return [1,\n        2]\n    else:\n        return 0\n\n\nclass A:\n    def g(self):\n        pass\n".replace("        2]", "            2]"));
}

#[test]
fn format_html() {
    let src = "<!doctype html>\n<html>\n<head>\n<title>x</title>\n</head>\n<body>\n<div\nclass=\"a\">\n<p>hi</p>\n<br>\n<script>\nif (a) {\nb();\n}\n</script>\n</div>\n</body>\n</html>";
    let out = fmt("html", src);
    assert_eq!(
        out,
        "<!doctype html>\n<html>\n    <head>\n        <title>x</title>\n    </head>\n    <body>\n        <div\n            class=\"a\">\n            <p>hi</p>\n            <br>\n            <script>\n                if (a) {\n                    b();\n                }\n            </script>\n        </div>\n    </body>\n</html>\n"
    );
}

#[test]
fn format_idempotent() {
    for (id, src) in [
        ("javascript", "function f() {\nif (x) {\ny();\n}\n}\n"),
        ("python", "def f():\n  x = [\n    1,\n  ]\n  return x\n"),
        ("html", "<div>\n<ul>\n<li>a</li>\n</ul>\n</div>\n"),
        ("css", "a{\ncolor:red;\n}\n"),
    ] {
        let once = fmt(id, src);
        assert_eq!(fmt(id, &once), once, "{} not idempotent", id);
    }
}

#[test]
fn plugins() {
    let mut r = Registry::new();
    let p = r##"{"plugin":"Elixir","languages":[{"id":"elixir","name":"Elixir","extensions":["ex",".exs"],"lineComment":"#","strings":["\""],"keywords":["def","defmodule","do","end"],"formatter":"basic","run":"elixir {file}"}]}"##;
    assert_eq!(r.add_plugin(p).unwrap(), 1);
    assert_eq!(r.detect("a/b.exs"), "elixir");
    let v = crate::lex::highlight(&r, r.get("elixir").unwrap(), "defmodule A do\nend # x");
    assert!(!v.is_empty());
    assert!(r.add_plugin("{\"id\":\"Bad Id\",\"extensions\":[\"x\"]}").is_err());
    assert!(r.add_plugin("{\"id\":\"x\"}").is_err());
    assert!(r.add_plugin("{\"id\":\"x\",\"extensions\":[\"x\"],\"formatter\":\"nope\"}").is_err());
    assert!(r.add_plugin("not json").is_err());
    // a plugin can override a built-in
    r.add_plugin("{\"id\":\"rust\",\"extensions\":[\"rs\"],\"keywords\":[\"zzz\"]}").unwrap();
    assert!(r.get("rust").unwrap().kw.contains("zzz"));
    assert_eq!(r.all().iter().filter(|l| l.id == "rust").count(), 1);
}

#[test]
fn no_panics_on_garbage() {
    let r = Registry::new();
    let inputs = ["", "<", "<a", "<a b='", "\"", "'''", "/*", "{{{{", "}}}}", "\\", "`", "<?php", "```", "#", "<!--", "<script>", "é😀\n\n\t"];
    for l in r.all() {
        for s in inputs {
            let _ = highlight_ids(&r, &l.id, s);
            let _ = format_text(&r, &l.id, s, 4, false);
            let _ = format_text(&r, &l.id, s, 2, true);
        }
    }
}
