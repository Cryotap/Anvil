package com.anvil.ide

/** What the big screens (Terminal, Preview, Connections) may ask of the main screen. */
interface IdeHost {
    val prefs: Prefs
    val projects: Projects
    /** Name of the open project, or null if none. */
    val currentProject: String?
    /** Writes every unsaved editor to disk. Call before reading project files (push, run, preview). */
    fun flushOpenFiles()
    /** Call after files changed on disk behind the editor's back (pull, clone): reloads the tree, tabs and preview. */
    fun onProjectFilesChanged()
    /** Switches to (and opens) a project that already exists on disk. */
    fun openProject(name: String)
    fun toast(msg: String)
    /** Opens a project file in the editor and switches to it. */
    fun openInEditor(rel: String)
    /** Switches to a bottom tab: "files", "editor", "terminal", "preview", "connections". */
    fun showTab(id: String)
    /** Prints a line into the terminal (used by Run). */
    fun terminalPrint(line: String)
}
