package io.github.zahakj.tandem

import android.content.Intent

/**
 * One command from ES-DE's es_systems.xml, turned into the way Tandem starts an emulator. ES-DE describes an Android
 * intent with variables (its INSTALL.md, "es_find_rules.xml and es_systems.xml on Android"); each becomes the same thing
 * in a [LaunchSpec], and the game's own values become [LaunchIntents]' templates. A command with anything in it that
 * isn't understood gives no emulator at all, and says what it was.
 */
object EsDeCommands {
    /** Why a command gives no emulator. */
    enum class Why {
        /** No find rule says which app it means. */
        NoRule,
        /** It uses something Tandem doesn't know. */
        Unknown,
        /** The app has no such activity in this version. */
        NoScreen,
        /** The app keeps the activity to itself. */
        Closed,
        /** It starts Android apps, which are Tandem's Android games. */
        AndroidApp,
        /** It can't be read as a command. */
        Unclear,
    }

    /** A command read: how the emulator [emulator] names is started, its app still to be found. */
    class Parsed(val emulator: String, val spec: LaunchSpec)

    class Bad(val why: Why, val what: String = "", val emulator: String? = null) : Exception(what)

    private val PAIR = Regex("""%([A-Z]+)%=(.*)""", RegexOption.DOT_MATCHES_ALL)
    private val EXTRA = Regex("""%(EXTRA|EXTRAARRAY|EXTRABOOL|EXTRAINTEGER)_([^%]+)%=(.*)""", RegexOption.DOT_MATCHES_ALL)
    private val EMULATOR = Regex("""%EMULATOR_([^%]+)%""")
    private val VARIABLE = Regex("""%([A-Z][A-Z0-9_]*)%""")
    private val INJECTED = Regex("""%BASENAME%\.([A-Za-z0-9_]{1,16})""")
    /** Text that Tandem would take for a value of the game's. */
    private val OURS = Regex("""\{(?:file|tags|inject)\.|\{(?:storage|roms|package)\}""")
    private val FLAGS = mapOf(
        "%ACTIVITY_CLEAR_TASK%" to Intent.FLAG_ACTIVITY_CLEAR_TASK,
        "%ACTIVITY_CLEAR_TOP%" to Intent.FLAG_ACTIVITY_CLEAR_TOP,
        "%ACTIVITY_NO_HISTORY%" to Intent.FLAG_ACTIVITY_NO_HISTORY,
    )

    /**
     * [text] as a launch. [roms] is ES-DE's ROMs folder, for the rare command that names it. Throws [Bad] for one that
     * can't be followed to the letter.
     */
    fun parse(text: String, roms: String = "{roms}"): Parsed {
        val named = EMULATOR.find(text)?.groupValues?.get(1)
        try {
            return read(words(text), roms)
        } catch (b: Bad) {
            throw if (b.emulator == null && named != null) Bad(b.why, b.what, named) else b
        }
    }

    private fun read(words: List<String>, roms: String): Parsed {
        var emulator: String? = null
        var action: String? = null
        var data: String? = null
        var type: String? = null
        var flags = 0
        val categories = ArrayList<String>()
        val extras = LinkedHashMap<String, Extra>()
        for (w in words) {
            val flag = FLAGS[w]
            if (flag != null) { flags = flags or flag; continue }
            EMULATOR.matchEntire(w)?.let {
                if (emulator != null) throw Bad(Why.Unclear)
                emulator = it.groupValues[1]
            } ?: EXTRA.matchEntire(w)?.let { m ->
                val (kind, key, value) = m.destructured
                extras[key] = when (kind) {
                    "EXTRABOOL" -> Extra("bool", listOf(when (value.trim().lowercase()) { "true", "1" -> "true"; "false", "0" -> "false"; else -> throw Bad(Why.Unknown, value) }))
                    "EXTRAINTEGER" -> Extra("int", listOf(value(value, roms).also { v -> if ('{' !in v && v.trim().toIntOrNull() == null) throw Bad(Why.Unknown, value) }))
                    "EXTRAARRAY" -> Extra("strings", items(value).map { slashes(value(it, roms)) })
                    else -> Extra("string", listOf(slashes(value(value, roms))))
                }
            } ?: PAIR.matchEntire(w)?.let { m ->
                val (kind, value) = m.destructured
                when (kind) {
                    "ACTION" -> action = plain(value)
                    "CATEGORY" -> categories += plain(value)
                    "MIMETYPE" -> type = plain(value)
                    "DATA" -> {
                        if (data != null) throw Bad(Why.Unclear)
                        // A link the emulator is let into, whichever of its two kinds the command asks for.
                        data = if (value == "%ROMPROVIDER%") "{file.uri}" else if (value == "%ROM%" || value == "%ROMRAW%") "{file.fileuri}" else value(value, roms)
                    }
                    "ANDROIDAPP" -> throw Bad(Why.AndroidApp)
                    else -> throw Bad(Why.Unknown, "%$kind%")
                }
            } ?: throw Bad(Why.Unknown, VARIABLE.find(w)?.value ?: w.take(40))
        }
        val name = emulator ?: throw Bad(Why.Unclear)
        // RetroArch's cores may be named by their file alone; its folder is the same place by either of its names.
        extras["LIBRETRO"]?.let { e ->
            val v = e.values.single().replace(USER_DATA, "/data/data/")
            extras["LIBRETRO"] = Extra("string", listOf(if ('/' in v) v else "/data/data/{package}/cores/$v"))
        }
        val hand = data == "{file.uri}"
        return Parsed(name, LaunchSpec(
            name = name, component = "", action = action, game = if (hand) "data" else "none", extras = extras, data = data.takeIf { !hand },
            type = type, categories = categories, flags = flags, origin = EsDeEmulators.ORIGIN,
        ))
    }

    private val USER_DATA = Regex("""^/data/user/\d+/""")

    /** A value with no variables in it. */
    private fun plain(v: String): String {
        VARIABLE.find(v)?.let { throw Bad(Why.Unknown, it.value) }
        if (v.isBlank() || OURS.containsMatchIn(v)) throw Bad(Why.Unclear)
        return v.trim()
    }

    /** [v] with each variable as the template that fills it when a game starts. */
    private fun value(v: String, roms: String): String {
        if (OURS.containsMatchIn(v)) throw Bad(Why.Unclear)
        val out = StringBuilder()
        var i = 0
        while (i < v.length) {
            val m = VARIABLE.find(v, i) ?: break
            out.append(v, i, m.range.first)
            i = m.range.last + 1
            out.append(when (m.groupValues[1]) {
                "ROM", "ROMRAW" -> "{file.path}"
                "ROMRAWWIN" -> "{file.winpath}"
                "ROMSAF" -> "{file.uri}"
                "BASENAME" -> "{file.stem}"
                "FILENAME" -> "{file.name}"
                "GAMEDIR", "GAMEDIRRAW" -> "{file.dir}"
                "ROMPATH", "ROMPATHRAW" -> roms
                "ANDROIDPACKAGE" -> "{package}"
                "EXTERNALDATA" -> "{storage}"
                "INTERNALDATA" -> "/data/data"
                "INJECT" -> {
                    // What the game's file (or one named after it) says, to the end of the value.
                    val from = v.substring(i)
                    i = v.length
                    when {
                        from == "=%ROM%" || from == "=%ROMRAW%" -> "{inject.file}"
                        else -> INJECTED.matchEntire(from.removePrefix("="))?.takeIf { from.startsWith("=") }?.let { "{inject.stem.${it.groupValues[1]}}" }
                            ?: throw Bad(Why.Unknown, m.value)
                    }
                }
                else -> throw Bad(Why.Unknown, m.value)
            })
        }
        if (i < v.length) out.append(v, i, v.length)
        return out.toString()
    }

    /** Several slashes are one, except those written "\/". */
    private fun slashes(v: String): String = v.replace("\\/", "\u0001").replace(Regex("/{2,}"), "/").replace('\u0001', '/')

    /** A list's values: split at commas, but for those written "\,". */
    private fun items(v: String): List<String> = v.replace("\\\\,", "\u0002").replace("\\,", "\u0002").split(',').map { it.replace('\u0002', ',') }

    /** The command's words: split at spaces outside double quotes, which are dropped. */
    private fun words(s: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quoted = false
        var open = false
        for (c in s) when {
            c == '"' -> { quoted = !quoted; open = true }
            !quoted && c.isWhitespace() -> if (open) { out += cur.toString(); cur.clear(); open = false }
            else -> { cur.append(c); open = true }
        }
        if (quoted) throw Bad(Why.Unclear)
        if (open) out += cur.toString()
        return out
    }
}
