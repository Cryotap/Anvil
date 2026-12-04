package com.anvil.ide

/** JNI bridge to the Rust core (libanvil.so). */
object Native {
    init { System.loadLibrary("anvil") }

    // ---- languages -------------------------------------------------------------------------
    /** One language per line: id TAB name TAB extensions(comma) TAB builtin(1/0) TAB runTemplate TAB formatter. */
    @JvmStatic external fun languages(): String
    /** Language id for a file name ("plaintext" when unknown). */
    @JvmStatic external fun detectLanguage(fileName: String): String
    /** Flat triples start,end,kind (UTF-16 offsets, sorted, non overlapping). Kinds: see Theme.syn. */
    @JvmStatic external fun highlight(lang: String, text: String): IntArray
    /** First char '0' = ok and the rest is the formatted text; '1' = error and the rest is the message. */
    @JvmStatic external fun format(lang: String, text: String, tabWidth: Int, useTabs: Boolean): String
    /** Line comment token of the language ("" if none), used by Toggle comment. */
    @JvmStatic external fun commentToken(lang: String): String
    /** Run template such as "python3 {file}" ("" when the language is not runnable from a shell). */
    @JvmStatic external fun runTemplate(lang: String): String
    /** Registers a plugin (JSON). Returns "" when fine, otherwise the problem in plain words. */
    @JvmStatic external fun pluginRegister(json: String): String
    @JvmStatic external fun pluginsClear()

    // ---- GitHub sync helpers -----------------------------------------------------------------
    /** Git blob SHA-1 of file contents (same value GitHub reports for the file). */
    @JvmStatic external fun blobSha(data: ByteArray): String
    /**
     * Three-way plans. Each tree is lines of "path TAB sha". Result lines are "op TAB path"
     * where op is add, mod, del or conflict.
     * planPush: what must be sent to GitHub. planPull: what must change on this device.
     */
    @JvmStatic external fun planPush(base: String, local: String, remote: String): String
    @JvmStatic external fun planPull(base: String, local: String, remote: String): String
    /** Cleaned relative path using '/', or "" if it is unsafe (absolute, contains .., empty). */
    @JvmStatic external fun safePath(path: String): String
    /** True for paths that are never synced (.git, node_modules, build output, ...). */
    @JvmStatic external fun isIgnored(path: String): Boolean
    /** Three-way merge: "<number of conflicts>\n<merged text with markers>", or "-1" if too large. */
    @JvmStatic external fun merge3(base: String, ours: String, theirs: String): String
    @JvmStatic external fun version(): String
}
