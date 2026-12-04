package com.anvil.ide

object ExtraStrings {
    fun install() {
        T.register("en", mapOf(
            "find" to "Find and replace", "find_hint" to "Find", "replace_hint" to "Replace with", "find_next" to "Next", "replace_all" to "Replace all",
            "not_found" to "Not found", "replaced" to "Replaced %d", "comment" to "Toggle comment", "indent" to "Indent", "outdent" to "Outdent",
            "goto_line" to "Go to line", "line_hint" to "Line number", "more" to "More", "no_run" to "No run command for this language. A plugin can add one.",
            "no_changes" to "Already formatted", "rename_project" to "Rename project", "delete_project" to "Delete project", "template_empty" to "Empty project",
            "template_web" to "Website starter (HTML, CSS, JS)", "choose_template" to "Start from", "no_comment" to "This language has no line comment.",
            "web_on" to "Website detected: Preview is on",
            "import_files" to "Import files…", "import_folder" to "Import folder…", "storage_location" to "Project storage", "allow" to "Allow",
            "storage_ask" to "Anvil can keep your projects in Documents/AnvilRepos on internal storage, so other apps and file managers can see them. This needs the All files access permission. Without it, projects stay in the app's private storage.",
            "storage_in" to "Projects are stored in %s", "storage_old" to "This Android version can't give access to Documents. Projects stay in the app's private storage.",
            "importing" to "Importing…", "import_failed" to "Import failed", "imported_n" to "Imported %d file(s), skipped %d",
            "import_where" to "Import \"%s\"", "import_new_project" to "As a new project", "import_into" to "Into %s",
            "git_connect" to "Connect with GitHub", "git_client_help" to "One-time setup: paste the Client ID of a GitHub OAuth App with Device Flow enabled (github.com/settings/developers). It is public, not a secret. After that, Connect is one tap.",
            "git_client_id" to "OAuth Client ID", "git_token_instead" to "Or paste a token instead:", "git_oauth_step" to "The code is copied. Open GitHub, enter it and approve. This closes by itself.",
            "git_open_github" to "Open GitHub", "git_resolve" to "Resolve conflicts", "git_no_conflicts" to "No conflicts.",
            "git_remote_deleted" to "Deleted on GitHub but changed here.", "git_local_deleted" to "Deleted here but changed on GitHub.",
            "git_merge_info" to "Both sides changed this file. Automatic merge found %d overlapping section(s).", "git_binary_conflict" to "Both sides changed this file and it can't be merged as text.",
            "git_resolved" to "Resolved", "git_marked" to "Conflict markers added. Fix them, then push.", "git_merged_clean" to "Merged cleanly. Review and push.",
            "git_keep_mine" to "Keep mine", "git_use_theirs" to "Use GitHub's", "git_merge_mark" to "Merge",
            "git_markers" to "Unresolved conflict markers in:\n%s",
            "next_conflict" to "Next conflict", "keep_mine_block" to "Conflict: keep mine", "keep_theirs_block" to "Conflict: keep theirs", "keep_both_block" to "Conflict: keep both",
        ))
        T.register("es", mapOf("find" to "Buscar y reemplazar", "find_hint" to "Buscar", "replace_hint" to "Reemplazar con", "find_next" to "Siguiente", "replace_all" to "Reemplazar todo",
            "not_found" to "No encontrado", "comment" to "Alternar comentario", "indent" to "Sangrar", "outdent" to "Quitar sangría", "goto_line" to "Ir a la línea", "more" to "Más",
            "no_changes" to "Ya está formateado", "rename_project" to "Renombrar proyecto", "delete_project" to "Eliminar proyecto", "template_empty" to "Proyecto vacío", "template_web" to "Plantilla web (HTML, CSS, JS)", "choose_template" to "Empezar desde"))
        T.register("fr", mapOf("find" to "Rechercher et remplacer", "find_hint" to "Rechercher", "replace_hint" to "Remplacer par", "find_next" to "Suivant", "replace_all" to "Tout remplacer",
            "not_found" to "Introuvable", "comment" to "Commenter / décommenter", "indent" to "Indenter", "outdent" to "Désindenter", "goto_line" to "Aller à la ligne", "more" to "Plus",
            "no_changes" to "Déjà formaté", "rename_project" to "Renommer le projet", "delete_project" to "Supprimer le projet", "template_empty" to "Projet vide", "template_web" to "Modèle de site (HTML, CSS, JS)", "choose_template" to "Commencer avec"))
        T.register("de", mapOf("find" to "Suchen und ersetzen", "find_hint" to "Suchen", "replace_hint" to "Ersetzen durch", "find_next" to "Weiter", "replace_all" to "Alle ersetzen",
            "not_found" to "Nicht gefunden", "comment" to "Kommentar umschalten", "indent" to "Einrücken", "outdent" to "Ausrücken", "goto_line" to "Gehe zu Zeile", "more" to "Mehr",
            "no_changes" to "Bereits formatiert", "rename_project" to "Projekt umbenennen", "delete_project" to "Projekt löschen", "template_empty" to "Leeres Projekt", "template_web" to "Website-Vorlage (HTML, CSS, JS)", "choose_template" to "Starten mit"))
        T.register("pt", mapOf("find" to "Localizar e substituir", "find_hint" to "Localizar", "replace_hint" to "Substituir por", "find_next" to "Próximo", "replace_all" to "Substituir tudo",
            "not_found" to "Não encontrado", "comment" to "Alternar comentário", "indent" to "Indentar", "outdent" to "Remover indentação", "goto_line" to "Ir para a linha", "more" to "Mais",
            "no_changes" to "Já formatado", "rename_project" to "Renomear projeto", "delete_project" to "Excluir projeto", "template_empty" to "Projeto vazio", "template_web" to "Modelo de site (HTML, CSS, JS)", "choose_template" to "Começar com"))
        T.register("it", mapOf("find" to "Trova e sostituisci", "find_hint" to "Trova", "replace_hint" to "Sostituisci con", "find_next" to "Avanti", "replace_all" to "Sostituisci tutto",
            "not_found" to "Non trovato", "comment" to "Commenta / decommenta", "indent" to "Indenta", "outdent" to "Riduci rientro", "goto_line" to "Vai alla riga", "more" to "Altro",
            "no_changes" to "Già formattato", "rename_project" to "Rinomina progetto", "delete_project" to "Elimina progetto", "template_empty" to "Progetto vuoto", "template_web" to "Modello sito web (HTML, CSS, JS)", "choose_template" to "Inizia da"))
        T.register("ja", mapOf("find" to "検索と置換", "find_hint" to "検索", "replace_hint" to "置換後", "find_next" to "次へ", "replace_all" to "すべて置換",
            "not_found" to "見つかりません", "comment" to "コメント切り替え", "indent" to "インデント", "outdent" to "インデント解除", "goto_line" to "行へ移動", "more" to "その他",
            "no_changes" to "整形済みです", "rename_project" to "プロジェクト名を変更", "delete_project" to "プロジェクトを削除", "template_empty" to "空のプロジェクト", "template_web" to "Webサイトのひな形 (HTML, CSS, JS)", "choose_template" to "開始方法"))
        T.register("zh", mapOf("find" to "查找和替换", "find_hint" to "查找", "replace_hint" to "替换为", "find_next" to "下一个", "replace_all" to "全部替换",
            "not_found" to "未找到", "comment" to "切换注释", "indent" to "增加缩进", "outdent" to "减少缩进", "goto_line" to "跳到行", "more" to "更多",
            "no_changes" to "已经是格式化的", "rename_project" to "重命名项目", "delete_project" to "删除项目", "template_empty" to "空项目", "template_web" to "网站模板 (HTML, CSS, JS)", "choose_template" to "从以下开始"))
    }

    const val INDEX_HTML = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>My website</title>
<link rel="stylesheet" href="style.css">
</head>
<body>
<h1>Hello from Anvil</h1>
<p>Edit this file and watch the preview update.</p>
<button id="btn">Click me</button>
<script src="script.js"></script>
</body>
</html>
"""
    const val STYLE_CSS = """body {
    font-family: system-ui, sans-serif;
    margin: 0;
    padding: 2rem;
    background: #101820;
    color: #f2f2f2;
}

h1 {
    color: #ff8a3d;
}

button {
    padding: 0.6rem 1.2rem;
    border: 0;
    border-radius: 8px;
    background: #ff8a3d;
    color: #101820;
    font-size: 1rem;
}
"""
    const val SCRIPT_JS = """document.getElementById('btn').addEventListener('click', () => {
    console.log('Button clicked');
    document.querySelector('p').textContent = 'You clicked the button!';
});
"""
}
