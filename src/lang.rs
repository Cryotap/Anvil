//! Language definitions: the built-in languages and plugin languages share one data shape,
//! so a plugin is just another (user supplied) definition.

use crate::json::Json;
use std::collections::HashSet;

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Fmt {
    Braces,
    Indent,
    Markup,
    Json,
    Basic,
    None,
}

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Mode {
    Code,
    Markup,
    Markdown,
    Php,
    Plain,
}

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Prop {
    None,
    Colon,
    Equals,
}

#[derive(Clone, Debug)]
pub struct Lang {
    pub id: String,
    pub name: String,
    pub exts: Vec<String>,
    pub files: Vec<String>,
    pub line_comments: Vec<String>,
    pub block: Option<(String, String)>,
    pub quotes: Vec<char>,
    pub multiline: Vec<char>,
    pub triple: bool,
    pub kw: HashSet<String>,
    pub ty: HashSet<String>,
    pub bi: HashSet<String>,
    pub nocase: bool,
    pub mode: Mode,
    pub fmt: Fmt,
    pub run: String,
    pub builtin: bool,
    pub dollar_vars: bool,
    pub directive: bool,
    pub at_meta: bool,
    pub lifetimes: bool,
    pub css: bool,
    pub prop: Prop,
    pub dash_idents: bool,
    pub pascal: bool,
}

fn words(s: &str) -> HashSet<String> {
    s.split_whitespace().map(|w| w.to_string()).collect()
}

impl Lang {
    fn new(id: &str, name: &str, exts: &str) -> Lang {
        Lang {
            id: id.into(),
            name: name.into(),
            exts: exts.split_whitespace().map(|s| s.to_string()).collect(),
            files: vec![],
            line_comments: vec![],
            block: None,
            quotes: vec!['"', '\''],
            multiline: vec![],
            triple: false,
            kw: HashSet::new(),
            ty: HashSet::new(),
            bi: HashSet::new(),
            nocase: false,
            mode: Mode::Code,
            fmt: Fmt::Braces,
            run: String::new(),
            builtin: true,
            dollar_vars: false,
            directive: false,
            at_meta: false,
            lifetimes: false,
            css: false,
            prop: Prop::None,
            dash_idents: false,
            pascal: true,
        }
    }
    fn kw(mut self, s: &str) -> Self {
        self.kw = words(s);
        self
    }
    fn ty(mut self, s: &str) -> Self {
        self.ty = words(s);
        self
    }
    fn bi(mut self, s: &str) -> Self {
        self.bi = words(s);
        self
    }
    fn lc(mut self, s: &str) -> Self {
        self.line_comments = s.split_whitespace().map(|s| s.to_string()).collect();
        self
    }
    fn bc(mut self, a: &str, b: &str) -> Self {
        self.block = Some((a.into(), b.into()));
        self
    }
    fn q(mut self, s: &str) -> Self {
        self.quotes = s.chars().collect();
        self
    }
    fn ml(mut self, s: &str) -> Self {
        self.multiline = s.chars().collect();
        self
    }
    fn fmt(mut self, f: Fmt) -> Self {
        self.fmt = f;
        self
    }
    fn run(mut self, s: &str) -> Self {
        self.run = s.into();
        self
    }
    fn mode(mut self, m: Mode) -> Self {
        self.mode = m;
        self
    }
    fn files(mut self, s: &str) -> Self {
        self.files = s.split_whitespace().map(|s| s.to_string()).collect();
        self
    }
    fn c_like(self) -> Self {
        self.lc("//").bc("/*", "*/")
    }
}

pub struct Registry {
    pub builtin: Vec<Lang>,
    pub plugins: Vec<Lang>,
}

impl Registry {
    pub fn new() -> Registry {
        Registry { builtin: builtins(), plugins: vec![] }
    }

    /// Plugins win over built-ins with the same id, so a plugin can improve a built-in language.
    pub fn get(&self, id: &str) -> Option<&Lang> {
        self.plugins.iter().rev().find(|l| l.id == id).or_else(|| self.builtin.iter().find(|l| l.id == id))
    }

    pub fn all(&self) -> Vec<&Lang> {
        let mut v: Vec<&Lang> = Vec::new();
        for l in &self.builtin {
            if let Some(p) = self.plugins.iter().rev().find(|p| p.id == l.id) {
                v.push(p);
            } else {
                v.push(l);
            }
        }
        for p in &self.plugins {
            if !self.builtin.iter().any(|b| b.id == p.id) && !v.iter().any(|x| x.id == p.id) {
                v.push(p);
            }
        }
        v
    }

    pub fn detect(&self, file: &str) -> String {
        let name = file.rsplit('/').next().unwrap_or(file);
        let lname = name.to_lowercase();
        let ext = if name.contains('.') { lname.rsplit('.').next().unwrap_or("").to_string() } else { String::new() };
        let all = self.all();
        if let Some(l) = all.iter().find(|l| l.files.iter().any(|f| f.to_lowercase() == lname)) {
            return l.id.clone();
        }
        if !ext.is_empty() {
            if let Some(l) = all.iter().find(|l| l.exts.iter().any(|e| *e == ext)) {
                return l.id.clone();
            }
        }
        "plaintext".into()
    }

    pub fn add_plugin(&mut self, json: &str) -> Result<usize, String> {
        let j = crate::json::parse(json).map_err(|e| e.text())?;
        let langs = from_plugin(&j)?;
        let n = langs.len();
        for l in langs {
            self.plugins.retain(|p| p.id != l.id);
            self.plugins.push(l);
        }
        Ok(n)
    }
}

fn str_list(j: Option<&Json>) -> Vec<String> {
    match j {
        Some(Json::Arr(a)) => a.iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect(),
        Some(Json::Str(s)) => s.split_whitespace().map(|s| s.to_string()).collect(),
        _ => vec![],
    }
}

/// Plugin file: either one language object, or {"plugin": "...", "languages": [ ... ]}.
pub fn from_plugin(j: &Json) -> Result<Vec<Lang>, String> {
    let list: Vec<&Json> = match j.get("languages") {
        Some(Json::Arr(a)) => a.iter().collect(),
        Some(_) => return Err("\"languages\" must be a list".into()),
        None => vec![j],
    };
    if list.is_empty() {
        return Err("The plugin has no languages".into());
    }
    if list.len() > 50 {
        return Err("Too many languages in one plugin".into());
    }
    let mut out = Vec::new();
    for o in list {
        if !matches!(o, Json::Obj(_)) {
            return Err("Each language must be an object".into());
        }
        let id = o.get("id").and_then(|x| x.as_str()).unwrap_or("").to_lowercase();
        if id.is_empty() || id.len() > 32 || !id.chars().all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_') {
            return Err("Each language needs an \"id\" of letters, digits, - or _ (max 32)".into());
        }
        let name = o.get("name").and_then(|x| x.as_str()).unwrap_or(&id).to_string();
        let exts: Vec<String> = str_list(o.get("extensions")).into_iter().map(|e| e.trim_start_matches('.').to_lowercase()).collect();
        let files = str_list(o.get("filenames"));
        if exts.is_empty() && files.is_empty() {
            return Err(format!("\"{}\" needs \"extensions\" or \"filenames\"", id));
        }
        let mut l = Lang::new(&id, &name, "");
        l.exts = exts;
        l.files = files;
        l.builtin = false;
        l.fmt = Fmt::Basic;
        l.pascal = false;
        l.line_comments = str_list(o.get("lineComment"));
        if let Some(Json::Arr(b)) = o.get("blockComment") {
            if b.len() == 2 {
                if let (Some(a), Some(c)) = (b[0].as_str(), b[1].as_str()) {
                    if !a.is_empty() && !c.is_empty() {
                        l.block = Some((a.into(), c.into()));
                    }
                }
            }
        }
        if o.get("strings").is_some() {
            l.quotes = str_list(o.get("strings")).iter().filter_map(|s| s.chars().next()).collect();
        }
        l.multiline = str_list(o.get("multilineStrings")).iter().filter_map(|s| s.chars().next()).collect();
        l.triple = o.get("tripleQuotes").and_then(|x| x.as_bool()).unwrap_or(false);
        l.kw = str_list(o.get("keywords")).into_iter().collect();
        l.ty = str_list(o.get("types")).into_iter().collect();
        l.bi = str_list(o.get("builtins")).into_iter().collect();
        l.nocase = o.get("caseInsensitive").and_then(|x| x.as_bool()).unwrap_or(false);
        if l.nocase {
            l.kw = l.kw.iter().map(|s| s.to_lowercase()).collect();
            l.ty = l.ty.iter().map(|s| s.to_lowercase()).collect();
            l.bi = l.bi.iter().map(|s| s.to_lowercase()).collect();
        }
        l.dollar_vars = o.get("dollarVariables").and_then(|x| x.as_bool()).unwrap_or(false);
        l.at_meta = o.get("annotations").and_then(|x| x.as_bool()).unwrap_or(false);
        l.pascal = o.get("pascalCaseTypes").and_then(|x| x.as_bool()).unwrap_or(false);
        if let Some(d) = o.get("directives").and_then(|x| x.as_str()) {
            l.directive = d == "#";
        }
        l.mode = match o.get("highlight").and_then(|x| x.as_str()).unwrap_or("code") {
            "markup" => Mode::Markup,
            "markdown" => Mode::Markdown,
            "plain" => Mode::Plain,
            _ => Mode::Code,
        };
        l.fmt = match o.get("formatter").and_then(|x| x.as_str()).unwrap_or("basic") {
            "braces" => Fmt::Braces,
            "indent" => Fmt::Indent,
            "markup" => Fmt::Markup,
            "json" => Fmt::Json,
            "none" => Fmt::None,
            "basic" => Fmt::Basic,
            other => return Err(format!("Unknown formatter \"{}\" (use braces, indent, markup, json, basic or none)", other)),
        };
        l.run = o.get("run").and_then(|x| x.as_str()).unwrap_or("").to_string();
        out.push(l);
    }
    Ok(out)
}

fn builtins() -> Vec<Lang> {
    let mut v = Vec::new();

    v.push(Lang::new("rust", "Rust", "rs").c_like().q("\"'").run("rustc {file} -o /data/local/tmp/a.out && /data/local/tmp/a.out")
        .kw("as async await break const continue crate dyn else enum extern fn for if impl in let loop match mod move mut pub ref return self Self static struct super trait type unsafe use where while union")
        .ty("i8 i16 i32 i64 i128 isize u8 u16 u32 u64 u128 usize f32 f64 bool char str String Vec Option Result Box Rc Arc")
        .bi("true false None Some Ok Err"));
    v.last_mut().unwrap().lifetimes = true;
    v.last_mut().unwrap().at_meta = false;

    v.push(Lang::new("kotlin", "Kotlin", "kt kts").c_like().run("kotlinc {file} -include-runtime -d /tmp/out.jar && java -jar /tmp/out.jar")
        .kw("abstract annotation as break by catch class companion const constructor continue crossinline data do else enum external final finally for fun get if import in infix init inline inner interface internal is lateinit noinline object open operator out override package private protected public reified return sealed set super suspend tailrec this throw try typealias val var vararg when where while")
        .ty("Int Long Short Byte Float Double Boolean Char String Unit Any Nothing Array List Map Set")
        .bi("true false null"));
    v.last_mut().unwrap().triple = true;
    v.last_mut().unwrap().at_meta = true;

    v.push(Lang::new("java", "Java", "java").c_like().run("java {file}")
        .kw("abstract assert break case catch class const continue default do else enum extends final finally for goto if implements import instanceof interface native new package private protected public return static strictfp super switch synchronized this throw throws transient try var volatile while record sealed permits yield")
        .ty("int long short byte float double boolean char void String Object Integer List Map Set")
        .bi("true false null"));
    v.last_mut().unwrap().triple = true;
    v.last_mut().unwrap().at_meta = true;

    v.push(Lang::new("javascript", "JavaScript", "js mjs cjs jsx").c_like().q("\"'`").ml("`").run("node {file}")
        .kw("async await break case catch class const continue debugger default delete do else export extends finally for from function get if import in instanceof let new of return set static super switch this throw try typeof var void while with yield")
        .ty("Array Object String Number Boolean Map Set Promise Date RegExp Error Symbol JSON Math")
        .bi("true false null undefined NaN Infinity console window document require module exports"));

    v.push(Lang::new("typescript", "TypeScript", "ts tsx mts cts").c_like().q("\"'`").ml("`").run("npx ts-node {file}")
        .kw("abstract any as async await break case catch class const continue declare default delete do else enum export extends finally for from function get if implements import in infer instanceof interface is keyof let namespace new of override private protected public readonly return set static super switch this throw try type typeof var void while yield")
        .ty("string number boolean never unknown object symbol bigint Array Record Partial Readonly Promise Map Set")
        .bi("true false null undefined NaN Infinity console window document require module exports"));
    v.last_mut().unwrap().at_meta = true;

    v.push(Lang::new("python", "Python", "py pyw pyi").lc("#").fmt(Fmt::Indent).run("python3 {file}")
        .kw("and as assert async await break class continue def del elif else except finally for from global if import in is lambda nonlocal not or pass raise return try while with yield match case")
        .ty("int float str bool list dict set tuple bytes object type")
        .bi("True False None self cls print len range"));
    v.last_mut().unwrap().triple = true;
    v.last_mut().unwrap().at_meta = true;

    v.push(Lang::new("c", "C", "c h").c_like().run("cc {file} -o /data/local/tmp/a.out && /data/local/tmp/a.out")
        .kw("auto break case const continue default do else enum extern for goto if inline register restrict return sizeof static struct switch typedef union volatile while")
        .ty("int long short char float double void signed unsigned size_t bool FILE uint8_t uint16_t uint32_t uint64_t int8_t int16_t int32_t int64_t")
        .bi("NULL true false EOF stdin stdout stderr"));
    v.last_mut().unwrap().directive = true;

    v.push(Lang::new("cpp", "C++", "cpp cc cxx hpp hh hxx").c_like().run("c++ {file} -o /data/local/tmp/a.out && /data/local/tmp/a.out")
        .kw("alignas alignof and auto break case catch class const constexpr continue decltype default delete do else enum explicit export extern for friend goto if inline mutable namespace new noexcept not operator or override private protected public register return sizeof static static_assert struct switch template this throw try typedef typename union using virtual volatile while final")
        .ty("int long short char float double void signed unsigned bool size_t string vector map set unique_ptr shared_ptr wchar_t")
        .bi("nullptr NULL true false std cout cin endl"));
    v.last_mut().unwrap().directive = true;

    v.push(Lang::new("csharp", "C#", "cs").c_like().run("dotnet run")
        .kw("abstract as async await base break case catch checked class const continue default delegate do else enum event explicit extern finally fixed for foreach goto if implicit in interface internal is lock namespace new operator out override params private protected public readonly ref return sealed sizeof stackalloc static struct switch this throw try typeof unchecked unsafe using var virtual volatile while record init required yield get set")
        .ty("int long short byte sbyte uint ulong ushort float double decimal bool char string object void dynamic List Dictionary Task")
        .bi("true false null"));
    v.last_mut().unwrap().directive = true;

    v.push(Lang::new("go", "Go", "go").c_like().q("\"'`").ml("`").run("go run {file}")
        .kw("break case chan const continue default defer else fallthrough for func go goto if import interface map package range return select struct switch type var")
        .ty("int int8 int16 int32 int64 uint uint8 uint16 uint32 uint64 uintptr float32 float64 complex64 complex128 bool byte rune string error any")
        .bi("true false nil iota make new len cap append copy delete panic recover print println"));

    v.push(Lang::new("php", "PHP", "php phtml php5").lc("// #").bc("/*", "*/").mode(Mode::Php).run("php {file}")
        .kw("abstract and as break callable case catch class clone const continue declare default do echo else elseif empty enddeclare endfor endforeach endif endswitch endwhile extends final finally fn for foreach function global goto if implements include include_once instanceof insteadof interface isset list match namespace new or print private protected public readonly require require_once return static switch throw trait try unset use var while xor yield")
        .ty("int float string bool array object mixed void never iterable callable self parent static")
        .bi("true false null TRUE FALSE NULL __FILE__ __DIR__ __LINE__ __CLASS__ __FUNCTION__ __METHOD__"));
    v.last_mut().unwrap().dollar_vars = true;

    v.push(Lang::new("html", "HTML", "html htm xhtml").mode(Mode::Markup).fmt(Fmt::Markup).run(""));
    v.last_mut().unwrap().block = Some(("<!--".into(), "-->".into()));
    v.push(Lang::new("xml", "XML", "xml svg xsd xsl xslt plist rss atom xaml csproj").mode(Mode::Markup).fmt(Fmt::Markup));
    v.last_mut().unwrap().block = Some(("<!--".into(), "-->".into()));

    v.push(Lang::new("css", "CSS", "css").bc("/*", "*/").q("\"'")
        .kw("important")
        .bi("inherit initial unset none auto solid dashed dotted block inline flex grid absolute relative fixed sticky hidden visible bold normal center left right top bottom transparent"));
    v.last_mut().unwrap().css = true;
    v.last_mut().unwrap().at_meta = true;
    v.last_mut().unwrap().dash_idents = true;
    v.last_mut().unwrap().prop = Prop::Colon;
    v.last_mut().unwrap().pascal = false;

    v.push(Lang::new("scss", "SCSS / Sass", "scss sass less").c_like().q("\"'")
        .kw("important mixin include extend function return if else each for while use forward")
        .bi("inherit initial unset none auto solid dashed dotted block inline flex grid absolute relative fixed sticky hidden visible bold normal center left right top bottom transparent"));
    let s = v.last_mut().unwrap();
    s.css = true;
    s.at_meta = true;
    s.dash_idents = true;
    s.prop = Prop::Colon;
    s.pascal = false;

    v.push(Lang::new("json", "JSON", "json jsonc json5 webmanifest geojson map").q("\"").fmt(Fmt::Json)
        .bi("true false null"));
    v.last_mut().unwrap().prop = Prop::Colon;
    v.last_mut().unwrap().pascal = false;

    v.push(Lang::new("markdown", "Markdown", "md markdown mdx").mode(Mode::Markdown).fmt(Fmt::Basic));
    v.push(Lang::new("shell", "Shell", "sh bash zsh ksh").lc("#").fmt(Fmt::Basic).run("sh {file}").files(".bashrc .profile .zshrc")
        .kw("if then else elif fi for while until do done case esac in function select time return break continue exit export local readonly declare unset source alias")
        .bi("true false echo cd ls cat grep sed awk printf read test set shift eval exec trap"));
    v.last_mut().unwrap().dollar_vars = true;
    v.last_mut().unwrap().pascal = false;

    v.push(Lang::new("sql", "SQL", "sql").lc("--").bc("/*", "*/").q("\"'`").fmt(Fmt::Basic)
        .kw("select from where and or not in is null like between join inner left right outer full cross on group by order having limit offset insert into values update set delete create table alter drop index view primary key foreign references unique default constraint distinct as union all case when then else end exists with returning begin commit rollback")
        .ty("int integer bigint smallint decimal numeric float real double varchar char text date time timestamp boolean blob serial")
        .bi("true false count sum avg min max coalesce now"));
    v.last_mut().unwrap().nocase = true;
    v.last_mut().unwrap().pascal = false;

    v.push(Lang::new("yaml", "YAML", "yml yaml").lc("#").q("\"'").fmt(Fmt::Indent).bi("true false null yes no on off True False"));
    v.last_mut().unwrap().prop = Prop::Colon;
    v.last_mut().unwrap().dash_idents = true;
    v.last_mut().unwrap().pascal = false;

    v.push(Lang::new("toml", "TOML", "toml ini cfg conf properties env").lc("#").q("\"'").fmt(Fmt::Basic).bi("true false"));
    v.last_mut().unwrap().prop = Prop::Equals;
    v.last_mut().unwrap().dash_idents = true;
    v.last_mut().unwrap().pascal = false;

    v.push(Lang::new("ruby", "Ruby", "rb rake gemspec ru").lc("#").q("\"'`").fmt(Fmt::Basic).run("ruby {file}").files("Rakefile Gemfile")
        .kw("alias and begin break case class def defined? do else elsif end ensure for if in module next not or redo rescue retry return self super then undef unless until when while yield require require_relative attr_accessor attr_reader attr_writer puts")
        .bi("true false nil"));
    v.last_mut().unwrap().pascal = true;

    v.push(Lang::new("swift", "Swift", "swift").c_like().run("swift {file}")
        .kw("associatedtype class deinit enum extension fileprivate func import init inout internal let open operator private protocol public rethrows static struct subscript typealias var break case continue default defer do else fallthrough for guard if in repeat return switch where while as catch false is nil super self throw throws try async await actor some any")
        .ty("Int Int8 Int16 Int32 Int64 UInt Float Double Bool String Character Array Dictionary Set Optional Any AnyObject Void")
        .bi("true false nil"));
    v.last_mut().unwrap().triple = true;
    v.last_mut().unwrap().at_meta = true;

    v.push(Lang::new("lua", "Lua", "lua").lc("--").bc("--[[", "]]").fmt(Fmt::Basic).run("lua {file}")
        .kw("and break do else elseif end for function goto if in local not or repeat return then until while")
        .bi("true false nil self print pairs ipairs require table string math"));
    v.last_mut().unwrap().pascal = false;

    v.push(Lang::new("dart", "Dart", "dart").c_like().run("dart {file}")
        .kw("abstract as assert async await break case catch class const continue covariant default deferred do dynamic else enum export extends extension external factory final finally for get hide if implements import in interface is late library mixin new on operator part required rethrow return set show static super switch sync this throw try typedef var void while with yield")
        .ty("int double num bool String List Map Set Future Stream Object")
        .bi("true false null"));
    v.last_mut().unwrap().at_meta = true;

    v.push(Lang::new("plaintext", "Plain text", "txt text log").mode(Mode::Plain).fmt(Fmt::Basic));
    v
}
