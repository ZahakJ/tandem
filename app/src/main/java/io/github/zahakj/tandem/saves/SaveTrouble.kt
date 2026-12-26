package io.github.zahakj.tandem.saves

/**
 * Where the errors that are dealt with on the way are told, so that none passes unseen: [tell] writes it down
 * ([SaveLink] sets it; in tests nobody listens). Never the error's own words: they can hold a file's name.
 */
internal object SaveTrouble {
    @Volatile var tell: (String) -> Unit = {}

    fun saw(what: String, e: Throwable) = tell("$what: ${name(e)}")

    /** What it was, and where in Tandem. */
    fun name(e: Throwable): String {
        val all = generateSequence(e) { it.cause }.take(4).toList()
        val at = all.last().stackTrace.firstOrNull { "zahakj" in it.className }?.let { " at ${it.fileName}:${it.lineNumber}" }.orEmpty()
        return all.joinToString(" < ") { it.javaClass.simpleName } + at
    }
}
