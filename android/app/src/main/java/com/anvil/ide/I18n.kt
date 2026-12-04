package com.anvil.ide

import java.util.Locale

/** Interface languages. English is the fallback for any missing key. */
object T {
    val LANGS = listOf(
        "en" to "English", "es" to "Español", "fr" to "Français", "de" to "Deutsch",
        "pt" to "Português", "it" to "Italiano", "ja" to "日本語", "zh" to "中文",
    )
    private val tables = HashMap<String, HashMap<String, String>>()
    private var code = "en"

    fun register(lang: String, map: Map<String, String>) {
        tables.getOrPut(lang) { HashMap() }.putAll(map)
    }

    /** [pref] is "auto" or a code from [LANGS]. */
    fun setLang(pref: String) {
        val c = if (pref == "auto") Locale.getDefault().language else pref
        code = if (LANGS.any { it.first == c }) c else "en"
    }

    fun s(key: String): String = tables[code]?.get(key) ?: tables["en"]?.get(key) ?: key

    fun f(key: String, vararg a: Any): String = try { String.format(s(key), *a) } catch (e: Exception) { s(key) }

    init { CoreStrings.install(); ExtraStrings.install() }
}

object CoreStrings {
    fun install() {
        T.register("en", mapOf(
            "ok" to "OK", "cancel" to "Cancel", "close" to "Close", "delete" to "Delete", "rename" to "Rename",
            "create" to "Create", "save" to "Save", "open" to "Open", "add" to "Add", "remove" to "Remove",
            "install" to "Install", "copy" to "Copy", "paste" to "Paste", "undo" to "Undo", "redo" to "Redo",
            "tab_files" to "Files", "tab_editor" to "Editor", "tab_terminal" to "Terminal", "tab_preview" to "Preview", "tab_git" to "Connections",
            "projects" to "Projects", "new_project" to "New project", "project_name" to "Project name",
            "no_project" to "No project open", "no_project_hint" to "Create a project to start coding.",
            "delete_project_q" to "Delete project \"%s\" and all of its files from this device?",
            "new_file" to "New file", "new_folder" to "New folder", "file_name" to "File name", "folder_name" to "Folder name",
            "delete_q" to "Delete \"%s\"?", "exists" to "That name is already used.", "bad_name" to "That name is not allowed.",
            "format" to "Reformat", "formatted" to "Reformatted", "format_failed" to "Can't reformat",
            "run" to "Run", "saved" to "Saved", "no_file_open" to "No file open", "no_file_hint" to "Pick a file in Files, or create one.",
            "binary_file" to "This looks like a binary file, so it can't be edited here.", "file_too_big" to "This file is too big to edit here.",
            "split" to "Split preview", "preview_none" to "Add an index.html or index.php to the project root to turn on the preview.",
            "preview_php_note" to "PHP isn't run on the phone. Showing the page without PHP code. Set a PHP server address in Settings (for example one you run with php -S) to see real output.",
            "reload" to "Reload", "settings" to "Settings", "theme" to "Theme", "theme_dark" to "Dark", "theme_light" to "Light",
            "language" to "Interface language", "language_auto" to "Follow phone", "font_size" to "Editor text size", "tab_width" to "Tab width",
            "use_tabs" to "Indent with tabs", "autosave" to "Auto-save and live preview", "word_wrap" to "Wrap long lines",
            "php_url" to "PHP server address", "php_url_hint" to "http://127.0.0.1:8000 (optional)",
            "plugins" to "Plugins (extra coding languages)",
            "plugins_help" to "A plugin is a small .json file that describes a language: file extensions, keywords, comments, strings, how to reformat it and how to run it.",
            "install_plugin_file" to "Install from file", "install_plugin_url" to "Install from link", "plugin_url_hint" to "https://…/language.json",
            "plugin_installed" to "Plugin installed", "plugin_removed" to "Plugin removed", "plugin_bad" to "Plugin problem: %s",
            "plugin_template" to "Add example plugin to project", "plugin_template_done" to "Added anvil-plugin-example.json to the project",
            "plugin_none" to "No plugins installed.", "languages_builtin" to "Built-in languages",
            "lang_for_file" to "Language: %s", "pick_language" to "Language of this file",
            "term_hint" to "Type a command", "term_clear" to "Clear", "term_started" to "Shell started in %s",
            "term_exit" to "[shell ended, press Enter to restart]", "term_note" to "This is the phone's own shell. Programs such as python or node only work if they are installed on the device.",
            "git_account" to "GitHub account", "git_token" to "Personal access token", "git_token_hint" to "ghp_… or github_pat_…",
            "git_token_help" to "Create a token at github.com/settings/tokens with the repo scope (classic) or Contents: read and write (fine-grained). It is stored encrypted on this device.",
            "git_verify" to "Save & verify", "git_signed_in" to "Signed in as %s", "git_signout" to "Sign out", "git_no_token" to "Add a GitHub token first.",
            "git_repo" to "Repository", "git_repo_hint" to "owner/name", "git_branch" to "Branch", "git_link" to "Connect this project",
            "git_unlink" to "Disconnect", "git_import" to "Import (pull)", "git_push" to "Push", "git_status" to "Check changes",
            "git_message" to "Commit message", "git_default_msg" to "Update from Anvil", "git_clone" to "Clone a repository as a new project",
            "git_pick_repo" to "Your repositories", "git_conflicts" to "These files changed in both places, nothing was overwritten:\n%s",
            "git_up_to_date" to "Everything is up to date.", "git_pushed" to "Pushed %d change(s) to %s.", "git_imported" to "Imported %d change(s) from %s.",
            "git_working" to "Working…", "git_linked_to" to "Connected to %s (%s)", "git_not_linked" to "This project isn't connected to a repository yet.",
            "git_need_project" to "Open a project first.", "git_error" to "GitHub said: %s", "git_changes" to "Local changes to push: %d. New on GitHub: %d. Conflicts: %d.",
            "git_empty_repo" to "That repository is empty, push will create the first commit.",
        ))
        T.register("es", mapOf(
            "ok" to "Aceptar", "cancel" to "Cancelar", "close" to "Cerrar", "delete" to "Eliminar", "rename" to "Renombrar",
            "create" to "Crear", "save" to "Guardar", "open" to "Abrir", "add" to "Añadir", "remove" to "Quitar",
            "install" to "Instalar", "copy" to "Copiar", "paste" to "Pegar", "undo" to "Deshacer", "redo" to "Rehacer",
            "tab_files" to "Archivos", "tab_editor" to "Editor", "tab_terminal" to "Terminal", "tab_preview" to "Vista previa", "tab_git" to "Conexiones",
            "projects" to "Proyectos", "new_project" to "Nuevo proyecto", "project_name" to "Nombre del proyecto",
            "no_project" to "Ningún proyecto abierto", "no_project_hint" to "Crea un proyecto para empezar a programar.",
            "delete_project_q" to "¿Eliminar el proyecto \"%s\" y todos sus archivos de este dispositivo?",
            "new_file" to "Nuevo archivo", "new_folder" to "Nueva carpeta", "file_name" to "Nombre del archivo", "folder_name" to "Nombre de la carpeta",
            "delete_q" to "¿Eliminar \"%s\"?", "exists" to "Ese nombre ya está en uso.", "bad_name" to "Ese nombre no está permitido.",
            "format" to "Reformatear", "formatted" to "Reformateado", "format_failed" to "No se puede reformatear",
            "run" to "Ejecutar", "saved" to "Guardado", "no_file_open" to "Ningún archivo abierto", "no_file_hint" to "Elige un archivo en Archivos o crea uno.",
            "split" to "Vista previa dividida", "reload" to "Recargar", "settings" to "Ajustes", "theme" to "Tema", "theme_dark" to "Oscuro", "theme_light" to "Claro",
            "language" to "Idioma de la interfaz", "language_auto" to "Seguir al teléfono", "font_size" to "Tamaño del texto", "tab_width" to "Ancho de tabulación",
            "use_tabs" to "Sangrar con tabulaciones", "autosave" to "Autoguardado y vista previa en vivo", "word_wrap" to "Ajustar líneas largas",
            "plugins" to "Plugins (más lenguajes)", "install_plugin_file" to "Instalar desde archivo", "install_plugin_url" to "Instalar desde enlace",
            "plugin_installed" to "Plugin instalado", "plugin_removed" to "Plugin eliminado", "plugin_none" to "No hay plugins instalados.", "languages_builtin" to "Lenguajes incluidos",
            "term_hint" to "Escribe un comando", "term_clear" to "Limpiar",
            "git_account" to "Cuenta de GitHub", "git_token" to "Token de acceso personal", "git_verify" to "Guardar y verificar", "git_signed_in" to "Sesión iniciada como %s",
            "git_signout" to "Cerrar sesión", "git_no_token" to "Primero añade un token de GitHub.", "git_repo" to "Repositorio", "git_branch" to "Rama", "git_link" to "Conectar este proyecto",
            "git_unlink" to "Desconectar", "git_import" to "Importar (pull)", "git_push" to "Enviar (push)", "git_status" to "Comprobar cambios", "git_message" to "Mensaje del commit",
            "git_default_msg" to "Actualización desde Anvil", "git_clone" to "Clonar un repositorio como proyecto nuevo", "git_up_to_date" to "Todo está al día.",
            "git_working" to "Trabajando…", "git_not_linked" to "Este proyecto aún no está conectado a un repositorio.", "git_need_project" to "Abre un proyecto primero.",
        ))
        T.register("fr", mapOf(
            "ok" to "OK", "cancel" to "Annuler", "close" to "Fermer", "delete" to "Supprimer", "rename" to "Renommer",
            "create" to "Créer", "save" to "Enregistrer", "open" to "Ouvrir", "add" to "Ajouter", "remove" to "Retirer",
            "install" to "Installer", "copy" to "Copier", "paste" to "Coller", "undo" to "Annuler", "redo" to "Rétablir",
            "tab_files" to "Fichiers", "tab_editor" to "Éditeur", "tab_terminal" to "Terminal", "tab_preview" to "Aperçu", "tab_git" to "Connexions",
            "projects" to "Projets", "new_project" to "Nouveau projet", "project_name" to "Nom du projet",
            "no_project" to "Aucun projet ouvert", "no_project_hint" to "Créez un projet pour commencer à coder.",
            "delete_project_q" to "Supprimer le projet « %s » et tous ses fichiers de cet appareil ?",
            "new_file" to "Nouveau fichier", "new_folder" to "Nouveau dossier", "file_name" to "Nom du fichier", "folder_name" to "Nom du dossier",
            "delete_q" to "Supprimer « %s » ?", "exists" to "Ce nom est déjà utilisé.", "bad_name" to "Ce nom n'est pas autorisé.",
            "format" to "Reformater", "formatted" to "Reformaté", "format_failed" to "Reformatage impossible",
            "run" to "Exécuter", "saved" to "Enregistré", "no_file_open" to "Aucun fichier ouvert", "no_file_hint" to "Choisissez un fichier dans Fichiers ou créez-en un.",
            "split" to "Aperçu partagé", "reload" to "Recharger", "settings" to "Réglages", "theme" to "Thème", "theme_dark" to "Sombre", "theme_light" to "Clair",
            "language" to "Langue de l'interface", "language_auto" to "Suivre le téléphone", "font_size" to "Taille du texte", "tab_width" to "Largeur de tabulation",
            "use_tabs" to "Indenter avec des tabulations", "autosave" to "Enregistrement auto et aperçu en direct", "word_wrap" to "Couper les longues lignes",
            "plugins" to "Plugins (autres langages)", "install_plugin_file" to "Installer depuis un fichier", "install_plugin_url" to "Installer depuis un lien",
            "plugin_installed" to "Plugin installé", "plugin_removed" to "Plugin retiré", "plugin_none" to "Aucun plugin installé.", "languages_builtin" to "Langages intégrés",
            "term_hint" to "Saisissez une commande", "term_clear" to "Effacer",
            "git_account" to "Compte GitHub", "git_token" to "Jeton d'accès personnel", "git_verify" to "Enregistrer et vérifier", "git_signed_in" to "Connecté en tant que %s",
            "git_signout" to "Se déconnecter", "git_no_token" to "Ajoutez d'abord un jeton GitHub.", "git_repo" to "Dépôt", "git_branch" to "Branche", "git_link" to "Connecter ce projet",
            "git_unlink" to "Déconnecter", "git_import" to "Importer (pull)", "git_push" to "Envoyer (push)", "git_status" to "Vérifier les changements", "git_message" to "Message de commit",
            "git_default_msg" to "Mise à jour depuis Anvil", "git_clone" to "Cloner un dépôt en nouveau projet", "git_up_to_date" to "Tout est à jour.",
            "git_working" to "En cours…", "git_not_linked" to "Ce projet n'est pas encore connecté à un dépôt.", "git_need_project" to "Ouvrez d'abord un projet.",
        ))
        T.register("de", mapOf(
            "ok" to "OK", "cancel" to "Abbrechen", "close" to "Schließen", "delete" to "Löschen", "rename" to "Umbenennen",
            "create" to "Erstellen", "save" to "Speichern", "open" to "Öffnen", "add" to "Hinzufügen", "remove" to "Entfernen",
            "install" to "Installieren", "copy" to "Kopieren", "paste" to "Einfügen", "undo" to "Rückgängig", "redo" to "Wiederholen",
            "tab_files" to "Dateien", "tab_editor" to "Editor", "tab_terminal" to "Terminal", "tab_preview" to "Vorschau", "tab_git" to "Verbindungen",
            "projects" to "Projekte", "new_project" to "Neues Projekt", "project_name" to "Projektname",
            "no_project" to "Kein Projekt geöffnet", "no_project_hint" to "Erstelle ein Projekt, um mit dem Programmieren zu beginnen.",
            "delete_project_q" to "Projekt „%s“ und alle Dateien von diesem Gerät löschen?",
            "new_file" to "Neue Datei", "new_folder" to "Neuer Ordner", "file_name" to "Dateiname", "folder_name" to "Ordnername",
            "delete_q" to "„%s“ löschen?", "exists" to "Dieser Name wird bereits verwendet.", "bad_name" to "Dieser Name ist nicht erlaubt.",
            "format" to "Neu formatieren", "formatted" to "Neu formatiert", "format_failed" to "Formatieren nicht möglich",
            "run" to "Ausführen", "saved" to "Gespeichert", "no_file_open" to "Keine Datei geöffnet", "no_file_hint" to "Wähle eine Datei unter Dateien oder erstelle eine.",
            "split" to "Geteilte Vorschau", "reload" to "Neu laden", "settings" to "Einstellungen", "theme" to "Design", "theme_dark" to "Dunkel", "theme_light" to "Hell",
            "language" to "Sprache der Oberfläche", "language_auto" to "Wie Telefon", "font_size" to "Textgröße", "tab_width" to "Tab-Breite",
            "use_tabs" to "Mit Tabs einrücken", "autosave" to "Autospeichern und Live-Vorschau", "word_wrap" to "Lange Zeilen umbrechen",
            "plugins" to "Plugins (weitere Sprachen)", "install_plugin_file" to "Aus Datei installieren", "install_plugin_url" to "Über Link installieren",
            "plugin_installed" to "Plugin installiert", "plugin_removed" to "Plugin entfernt", "plugin_none" to "Keine Plugins installiert.", "languages_builtin" to "Eingebaute Sprachen",
            "term_hint" to "Befehl eingeben", "term_clear" to "Leeren",
            "git_account" to "GitHub-Konto", "git_token" to "Persönliches Zugriffstoken", "git_verify" to "Speichern und prüfen", "git_signed_in" to "Angemeldet als %s",
            "git_signout" to "Abmelden", "git_no_token" to "Füge zuerst ein GitHub-Token hinzu.", "git_repo" to "Repository", "git_branch" to "Branch", "git_link" to "Projekt verbinden",
            "git_unlink" to "Trennen", "git_import" to "Importieren (Pull)", "git_push" to "Senden (Push)", "git_status" to "Änderungen prüfen", "git_message" to "Commit-Nachricht",
            "git_default_msg" to "Update aus Anvil", "git_clone" to "Repository als neues Projekt klonen", "git_up_to_date" to "Alles aktuell.",
            "git_working" to "Arbeite…", "git_not_linked" to "Dieses Projekt ist noch nicht mit einem Repository verbunden.", "git_need_project" to "Öffne zuerst ein Projekt.",
        ))
        T.register("pt", mapOf(
            "ok" to "OK", "cancel" to "Cancelar", "close" to "Fechar", "delete" to "Excluir", "rename" to "Renomear",
            "create" to "Criar", "save" to "Salvar", "open" to "Abrir", "add" to "Adicionar", "remove" to "Remover",
            "install" to "Instalar", "copy" to "Copiar", "paste" to "Colar", "undo" to "Desfazer", "redo" to "Refazer",
            "tab_files" to "Arquivos", "tab_editor" to "Editor", "tab_terminal" to "Terminal", "tab_preview" to "Pré-visualização", "tab_git" to "Conexões",
            "projects" to "Projetos", "new_project" to "Novo projeto", "project_name" to "Nome do projeto",
            "no_project" to "Nenhum projeto aberto", "no_project_hint" to "Crie um projeto para começar a programar.",
            "delete_project_q" to "Excluir o projeto \"%s\" e todos os arquivos dele deste aparelho?",
            "new_file" to "Novo arquivo", "new_folder" to "Nova pasta", "file_name" to "Nome do arquivo", "folder_name" to "Nome da pasta",
            "delete_q" to "Excluir \"%s\"?", "exists" to "Esse nome já está em uso.", "bad_name" to "Esse nome não é permitido.",
            "format" to "Reformatar", "formatted" to "Reformatado", "format_failed" to "Não foi possível reformatar",
            "run" to "Executar", "saved" to "Salvo", "no_file_open" to "Nenhum arquivo aberto", "no_file_hint" to "Escolha um arquivo em Arquivos ou crie um.",
            "split" to "Pré-visualização dividida", "reload" to "Recarregar", "settings" to "Configurações", "theme" to "Tema", "theme_dark" to "Escuro", "theme_light" to "Claro",
            "language" to "Idioma da interface", "language_auto" to "Seguir o telefone", "font_size" to "Tamanho do texto", "tab_width" to "Largura da tabulação",
            "use_tabs" to "Indentar com tabulações", "autosave" to "Salvar automático e prévia ao vivo", "word_wrap" to "Quebrar linhas longas",
            "plugins" to "Plugins (mais linguagens)", "install_plugin_file" to "Instalar de arquivo", "install_plugin_url" to "Instalar de link",
            "plugin_installed" to "Plugin instalado", "plugin_removed" to "Plugin removido", "plugin_none" to "Nenhum plugin instalado.", "languages_builtin" to "Linguagens incluídas",
            "term_hint" to "Digite um comando", "term_clear" to "Limpar",
            "git_account" to "Conta do GitHub", "git_token" to "Token de acesso pessoal", "git_verify" to "Salvar e verificar", "git_signed_in" to "Conectado como %s",
            "git_signout" to "Sair", "git_no_token" to "Adicione um token do GitHub primeiro.", "git_repo" to "Repositório", "git_branch" to "Branch", "git_link" to "Conectar este projeto",
            "git_unlink" to "Desconectar", "git_import" to "Importar (pull)", "git_push" to "Enviar (push)", "git_status" to "Verificar alterações", "git_message" to "Mensagem do commit",
            "git_default_msg" to "Atualização do Anvil", "git_clone" to "Clonar um repositório como novo projeto", "git_up_to_date" to "Tudo atualizado.",
            "git_working" to "Trabalhando…", "git_not_linked" to "Este projeto ainda não está conectado a um repositório.", "git_need_project" to "Abra um projeto primeiro.",
        ))
        T.register("it", mapOf(
            "ok" to "OK", "cancel" to "Annulla", "close" to "Chiudi", "delete" to "Elimina", "rename" to "Rinomina",
            "create" to "Crea", "save" to "Salva", "open" to "Apri", "add" to "Aggiungi", "remove" to "Rimuovi",
            "install" to "Installa", "copy" to "Copia", "paste" to "Incolla", "undo" to "Annulla", "redo" to "Ripeti",
            "tab_files" to "File", "tab_editor" to "Editor", "tab_terminal" to "Terminale", "tab_preview" to "Anteprima", "tab_git" to "Connessioni",
            "projects" to "Progetti", "new_project" to "Nuovo progetto", "project_name" to "Nome del progetto",
            "no_project" to "Nessun progetto aperto", "no_project_hint" to "Crea un progetto per iniziare a programmare.",
            "delete_project_q" to "Eliminare il progetto \"%s\" e tutti i suoi file da questo dispositivo?",
            "new_file" to "Nuovo file", "new_folder" to "Nuova cartella", "file_name" to "Nome del file", "folder_name" to "Nome della cartella",
            "delete_q" to "Eliminare \"%s\"?", "exists" to "Nome già in uso.", "bad_name" to "Nome non consentito.",
            "format" to "Riformatta", "formatted" to "Riformattato", "format_failed" to "Impossibile riformattare",
            "run" to "Esegui", "saved" to "Salvato", "no_file_open" to "Nessun file aperto", "no_file_hint" to "Scegli un file in File o creane uno.",
            "split" to "Anteprima divisa", "reload" to "Ricarica", "settings" to "Impostazioni", "theme" to "Tema", "theme_dark" to "Scuro", "theme_light" to "Chiaro",
            "language" to "Lingua dell'interfaccia", "language_auto" to "Segui il telefono", "font_size" to "Dimensione del testo", "tab_width" to "Larghezza tabulazione",
            "use_tabs" to "Indenta con tabulazioni", "autosave" to "Salvataggio automatico e anteprima live", "word_wrap" to "A capo automatico",
            "plugins" to "Plugin (altri linguaggi)", "install_plugin_file" to "Installa da file", "install_plugin_url" to "Installa da link",
            "plugin_installed" to "Plugin installato", "plugin_removed" to "Plugin rimosso", "plugin_none" to "Nessun plugin installato.", "languages_builtin" to "Linguaggi inclusi",
            "term_hint" to "Scrivi un comando", "term_clear" to "Pulisci",
            "git_account" to "Account GitHub", "git_token" to "Token di accesso personale", "git_verify" to "Salva e verifica", "git_signed_in" to "Accesso come %s",
            "git_signout" to "Esci", "git_no_token" to "Aggiungi prima un token GitHub.", "git_repo" to "Repository", "git_branch" to "Branch", "git_link" to "Collega questo progetto",
            "git_unlink" to "Scollega", "git_import" to "Importa (pull)", "git_push" to "Invia (push)", "git_status" to "Controlla modifiche", "git_message" to "Messaggio di commit",
            "git_default_msg" to "Aggiornamento da Anvil", "git_clone" to "Clona un repository come nuovo progetto", "git_up_to_date" to "Tutto aggiornato.",
            "git_working" to "In corso…", "git_not_linked" to "Questo progetto non è ancora collegato a un repository.", "git_need_project" to "Apri prima un progetto.",
        ))
        T.register("ja", mapOf(
            "ok" to "OK", "cancel" to "キャンセル", "close" to "閉じる", "delete" to "削除", "rename" to "名前を変更",
            "create" to "作成", "save" to "保存", "open" to "開く", "add" to "追加", "remove" to "削除",
            "install" to "インストール", "copy" to "コピー", "paste" to "貼り付け", "undo" to "元に戻す", "redo" to "やり直し",
            "tab_files" to "ファイル", "tab_editor" to "エディタ", "tab_terminal" to "ターミナル", "tab_preview" to "プレビュー", "tab_git" to "接続",
            "projects" to "プロジェクト", "new_project" to "新規プロジェクト", "project_name" to "プロジェクト名",
            "no_project" to "プロジェクトが開かれていません", "no_project_hint" to "プロジェクトを作成してコーディングを始めましょう。",
            "delete_project_q" to "プロジェクト「%s」とそのファイルをこの端末から削除しますか？",
            "new_file" to "新規ファイル", "new_folder" to "新規フォルダ", "file_name" to "ファイル名", "folder_name" to "フォルダ名",
            "delete_q" to "「%s」を削除しますか？", "exists" to "その名前は既に使われています。", "bad_name" to "その名前は使えません。",
            "format" to "整形", "formatted" to "整形しました", "format_failed" to "整形できません",
            "run" to "実行", "saved" to "保存しました", "no_file_open" to "ファイルが開かれていません", "no_file_hint" to "ファイルタブでファイルを選ぶか、新規作成してください。",
            "split" to "分割プレビュー", "reload" to "再読み込み", "settings" to "設定", "theme" to "テーマ", "theme_dark" to "ダーク", "theme_light" to "ライト",
            "language" to "表示言語", "language_auto" to "端末に合わせる", "font_size" to "文字サイズ", "tab_width" to "タブ幅",
            "use_tabs" to "タブでインデント", "autosave" to "自動保存とライブプレビュー", "word_wrap" to "長い行を折り返す",
            "plugins" to "プラグイン（追加の言語）", "install_plugin_file" to "ファイルからインストール", "install_plugin_url" to "リンクからインストール",
            "plugin_installed" to "プラグインをインストールしました", "plugin_removed" to "プラグインを削除しました", "plugin_none" to "プラグインはありません。", "languages_builtin" to "内蔵の言語",
            "term_hint" to "コマンドを入力", "term_clear" to "クリア",
            "git_account" to "GitHubアカウント", "git_token" to "パーソナルアクセストークン", "git_verify" to "保存して確認", "git_signed_in" to "%s としてサインイン中",
            "git_signout" to "サインアウト", "git_no_token" to "先にGitHubトークンを追加してください。", "git_repo" to "リポジトリ", "git_branch" to "ブランチ", "git_link" to "このプロジェクトを接続",
            "git_unlink" to "接続解除", "git_import" to "インポート（pull）", "git_push" to "プッシュ", "git_status" to "変更を確認", "git_message" to "コミットメッセージ",
            "git_default_msg" to "Anvilからの更新", "git_clone" to "リポジトリを新規プロジェクトとしてクローン", "git_up_to_date" to "すべて最新です。",
            "git_working" to "処理中…", "git_not_linked" to "このプロジェクトはまだリポジトリに接続されていません。", "git_need_project" to "先にプロジェクトを開いてください。",
        ))
        T.register("zh", mapOf(
            "ok" to "确定", "cancel" to "取消", "close" to "关闭", "delete" to "删除", "rename" to "重命名",
            "create" to "创建", "save" to "保存", "open" to "打开", "add" to "添加", "remove" to "移除",
            "install" to "安装", "copy" to "复制", "paste" to "粘贴", "undo" to "撤销", "redo" to "重做",
            "tab_files" to "文件", "tab_editor" to "编辑器", "tab_terminal" to "终端", "tab_preview" to "预览", "tab_git" to "连接",
            "projects" to "项目", "new_project" to "新建项目", "project_name" to "项目名称",
            "no_project" to "没有打开的项目", "no_project_hint" to "创建一个项目开始编码。",
            "delete_project_q" to "从此设备删除项目“%s”及其所有文件？",
            "new_file" to "新建文件", "new_folder" to "新建文件夹", "file_name" to "文件名", "folder_name" to "文件夹名",
            "delete_q" to "删除“%s”？", "exists" to "该名称已被使用。", "bad_name" to "不允许使用该名称。",
            "format" to "格式化", "formatted" to "已格式化", "format_failed" to "无法格式化",
            "run" to "运行", "saved" to "已保存", "no_file_open" to "没有打开的文件", "no_file_hint" to "在“文件”中选择文件，或新建一个。",
            "split" to "分屏预览", "reload" to "重新加载", "settings" to "设置", "theme" to "主题", "theme_dark" to "深色", "theme_light" to "浅色",
            "language" to "界面语言", "language_auto" to "跟随手机", "font_size" to "编辑器字号", "tab_width" to "制表符宽度",
            "use_tabs" to "使用制表符缩进", "autosave" to "自动保存和实时预览", "word_wrap" to "自动换行",
            "plugins" to "插件（更多编程语言）", "install_plugin_file" to "从文件安装", "install_plugin_url" to "从链接安装",
            "plugin_installed" to "插件已安装", "plugin_removed" to "插件已移除", "plugin_none" to "尚未安装插件。", "languages_builtin" to "内置语言",
            "term_hint" to "输入命令", "term_clear" to "清屏",
            "git_account" to "GitHub 账号", "git_token" to "个人访问令牌", "git_verify" to "保存并验证", "git_signed_in" to "已登录为 %s",
            "git_signout" to "退出登录", "git_no_token" to "请先添加 GitHub 令牌。", "git_repo" to "仓库", "git_branch" to "分支", "git_link" to "连接此项目",
            "git_unlink" to "断开连接", "git_import" to "导入（pull）", "git_push" to "推送", "git_status" to "检查更改", "git_message" to "提交信息",
            "git_default_msg" to "来自 Anvil 的更新", "git_clone" to "将仓库克隆为新项目", "git_up_to_date" to "已是最新。",
            "git_working" to "处理中…", "git_not_linked" to "此项目尚未连接到仓库。", "git_need_project" to "请先打开一个项目。",
        ))
    }
}
