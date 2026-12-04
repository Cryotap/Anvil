# Anvil

A code editor for Android with a built-in terminal, live website preview and GitHub sync.
Rust core + a thin Kotlin shell. No Android Studio, not a PWA, no third-party libraries in the APK.

## What it does
Bottom tabs: **Files · Editor · Terminal · Preview · Connections**. The gear (top right) opens Settings.

- **Dark mode is the default** (Settings > Theme switches to Light).
- **Editor** – line numbers, syntax colours, auto-indent, auto-closing brackets/quotes, undo/redo per file, find & replace, toggle comment, indent/outdent, go to line, a symbol bar above the keyboard, several files open as tabs, auto-save.
- **Reformat button** (top bar) – JSON is fully re-printed; C-style languages (JS, TS, Java, Kotlin, Rust, C, C++, C#, Go, PHP, CSS…) and HTML/XML are re-indented; Python and YAML get their indentation normalised. Every language also gets trailing spaces trimmed, blank lines collapsed and a final newline. It never reorders or rewrites your code; it is a tidy-up, not rustfmt/prettier.
- **Terminal** – the phone's own shell (`/system/bin/sh`) started in the open project. Programs like `python` or `node` only work if they exist on the device. It is a pipe, not a full PTY: line commands work, full-screen programs (vim, top) don't. `^C` restarts the shell.
- **Run** (▶) – `.html` opens the preview, `.js` runs in a hidden WebView with console output in the terminal, other languages run their run command in the terminal (for example `python3 file.py`) if the tool is installed.
- **Website preview** – when the project root has `index.html` (or `index.php`) the **Preview** tab appears. It serves the project over `http://127.0.0.1` (only on this device, random path token) so relative links, fetch and modules work. Edits are auto-saved and the preview reloads. **Split preview** (icon next to the language chip) shows editor and preview together. Browser `console.*` output goes to the terminal.
  - **PHP:** the phone can't run PHP. `index.php` is shown with its PHP code removed. To see real output, set **PHP server address** in Settings to a server you run yourself (for example `php -S` on a computer or in Termux) and the preview loads from there.
- **Languages (coding)** – Rust, Kotlin, Java, JavaScript, TypeScript, Python, C, C++, C#, Go, PHP, HTML, XML, CSS, SCSS/Less, JSON, Markdown, Shell, SQL, YAML, TOML/INI, Ruby, Swift, Lua, Dart, plain text.
- **Languages (interface)** – English, Español, Français, Deutsch, Português, Italiano, 日本語, 中文. Settings > Interface language (or follow the phone).
- **Plugins** – add more coding languages without rebuilding: Settings > Plugins > install a `.json` file (from a file or an https link). *Add example plugin to project* writes `anvil-plugin-example.json` showing every field. A plugin can also replace a built-in language's rules.
- **Connections** – paste a GitHub personal access token (stored encrypted with the Android Keystore), then connect each project to `owner/repo` (+ optional branch):
  - **Import (pull)**, **Push**, **Check changes**, **Disconnect**, and **Clone a repository as a new project**.
  - Uses the GitHub REST API (no git binary). Changes are planned with a three-way comparison against the last sync, so nothing is overwritten silently: files changed in both places are listed as conflicts and left alone.
  - Needs a token with the `repo` scope (classic) or *Contents: read and write* (fine-grained).
  - Limits: no merge tool (resolve conflicts by editing, then push), no branches UI beyond the branch name, repos with more than ~100k files are refused, file mode bits and symlinks/submodules are ignored.

Projects live in the app's private storage (`files/projects/<name>`); GitHub is the way in and out.

## Plugin format
```json
{ "plugin": "Elixir support", "languages": [ {
  "id": "elixir", "name": "Elixir", "extensions": ["ex", "exs"], "filenames": [],
  "lineComment": "#", "blockComment": ["", ""], "strings": ["\"", "'"], "multilineStrings": [], "tripleQuotes": false,
  "keywords": [], "types": [], "builtins": [], "caseInsensitive": false,
  "annotations": true, "dollarVariables": false, "pascalCaseTypes": true, "directives": "",
  "highlight": "code|markup|markdown|plain", "formatter": "basic|braces|indent|markup|json|none",
  "run": "elixir {file}" } ] }
```
A file with just one language object (no `languages` list) works too.

## Build without Android Studio
1. Push this folder to a GitHub repo.
2. The **Build APK** workflow runs on every push: it runs the Rust tests, builds the core with cargo-ndk, then builds `Anvil-apk` and `Anvil-aab` with Gradle.
3. For your own signing key add secrets KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD (without them the committed `android/anvil-release.jks` is used so builds install over each other).
4. Bump `appVersionCode` / `versionName` in `android/app/build.gradle.kts` on every update.

## Layout
- `src/` Rust core: `lang` (language definitions + plugins), `lex` (highlighter), `fmt` (Reformat), `json`, `sha1` (git blob ids), `sync` (three-way plans, path safety), `lib.rs` (JNI). `cargo test --lib` runs 23 tests.
- `android/app/src/main/java/com/anvil/ide/`: `MainActivity`, `CodeEditor`, `FileTreeView`, `TerminalView`, `PreviewView` + `PreviewServer`, `JsRunner`, `ConnectionsView` + `GitHub`, `SettingsView`, `Plugins`, `I18n`/`Extra` (strings), `Prefs`, `Projects`, `Theme`, `Ui`, `Native`.

## v0.2

- **Merge tool.** Connections has a Resolve conflicts button. For each file changed on both sides you can keep yours, use GitHub's, or run an automatic three-way merge. Overlaps get `<<<<<<<` / `=======` / `>>>>>>>` markers. In the editor, More has Next conflict and keep mine / theirs / both for the block at the cursor. Push refuses files that still contain markers.
- **Connect with GitHub (no token to paste).** Uses GitHub's device flow: the code is copied, you approve it on github.com, and the app signs in. This needs the Client ID of a GitHub OAuth App with Device Flow enabled (github.com/settings/developers). Either paste it once in the app, or add it as the repository secret `GH_CLIENT_ID` so it is built in. The Client ID is public, there is no secret in the app. Pasting a token still works.
- **Temporary PHP and Node servers:** not in this version yet.

## v0.3

- **Projects folder.** On Android 11+ Anvil asks for All files access and then keeps projects in `Documents/AnvilRepos`. Existing projects are moved there. Without the permission (or on Android 10) they stay in the app's private storage. The Projects menu shows which one is in use.
- **Import.** Projects menu: Import files (several at once, into the open project) and Import folder (as a new project or into the open project). `.git`, `node_modules` and similar folders are skipped.
