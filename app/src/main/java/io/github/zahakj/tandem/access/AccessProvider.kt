package io.github.zahakj.tandem.access

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Binder
import android.os.Bundle

/**
 * Where Tandem's helper hands itself over ([Helper]). Only the shell, root and Tandem itself can call it (the manifest's
 * permission), and a helper is taken only with the token made for its own start ([Handheld]).
 */
class AccessProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val by = Binder.getCallingUid()
        val ctx = context ?: return null
        return when (method) {
            Wire.HERE, Wire.FAILED -> {
                val token = extras?.getString(Wire.X_TOKEN)
                val took = if (method == Wire.HERE) Handheld.take(by, token, extras?.getBinder(Wire.X_BINDER)) else { Handheld.failed(token, extras?.getString(Wire.X_WHY)); false }
                Wire.bundle { putInt("ok", if (took) 1 else 0) }
            }
            // Tandem's other process (the Monitor's) asks for the helper this one has.
            Wire.GET -> if (by == android.os.Process.myUid()) Wire.bundle { Handheld.give(ctx, root = arg == Wire.ROOT)?.let { putBinder(Wire.X_BINDER, it) } } else null
            else -> null
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object { const val AUTHORITY = ".access" }
}
