package io.github.zahakj.tandem

/** [p] as Shizuku hands it over: that it still runs is said with another exception than Java's own, so isAlive and waitFor with a time throw. */
class ShizukuLike(val p: Process) : Process() {
    @Volatile var destroyed = false
    override fun getOutputStream() = p.outputStream
    override fun getInputStream() = p.inputStream
    override fun getErrorStream() = p.errorStream
    override fun waitFor() = p.waitFor()
    override fun exitValue() = try { p.exitValue() } catch (e: IllegalThreadStateException) { throw IllegalArgumentException("process hasn't exited") }
    override fun destroy() { if (p.isAlive) destroyed = true; p.destroy() }
    override fun isAlive(): Boolean = try { exitValue(); false } catch (e: IllegalThreadStateException) { true }
}
