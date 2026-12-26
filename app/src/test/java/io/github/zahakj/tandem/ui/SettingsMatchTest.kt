package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** How settings hits are matched and ranked ([matchHits]), as the settings search and the home search's finds use it. */
class SettingsMatchTest {
    private fun hit(key: String, label: String, words: String = "", help: String = "") =
        Hit(key, label, "Library & art › Games & systems", "", Color.White, null, help, label, words, help) {}

    private val rescan = hit(
        "rescan", "Rescan games", words = "Games & systems Library & art",
        help = "Manuals and guides go in ROMs/manuals/<system>/ named like the game (Pokemon Red.pdf for Pokemon Red.gb).",
    )
    private val sort = hit("sort", "Sort by", words = "order")

    @Test
    fun helpTextFindsInSettingsSearch() {
        assertEquals(listOf("rescan"), matchHits(listOf(rescan, sort), normalize("poke"), 5).map { it.key })
    }

    @Test
    fun homeFindsSkipAWordOnlyInTheHelp() {
        // The home search lists these above the games: "poke" must not put Rescan games over every Pokémon game.
        assertEquals(emptyList<String>(), matchHits(listOf(rescan, sort), normalize("poke"), 3, help = false).map { it.key })
    }

    @Test
    fun eitherSpellingFinds() {
        val accent = hit("accent", "Accent color"); val center = hit("logo", "Gray logo in the center")
        for (q in listOf("color", "colour", "colou", "accent colour")) assertEquals(q, listOf("accent"), matchHits(listOf(accent, center), normalize(q), 5).map { it.key })
        for (q in listOf("grey", "gray", "centre")) assertEquals(q, listOf("logo"), matchHits(listOf(accent, center), normalize(q), 5).map { it.key })
    }

    @Test
    fun homeFindsStillMatchLabelsAndSynonyms() {
        assertEquals(listOf("rescan"), matchHits(listOf(rescan, sort), normalize("resc"), 3, help = false).map { it.key })
        assertEquals(listOf("sort"), matchHits(listOf(rescan, sort), normalize("order"), 3, help = false).map { it.key })
    }

    /** Icon art and Icon size took over rows that people know by their old names, in the language they use. */
    @Test
    fun oldNamesFindTheRowsThatTookOver() {
        val art = mapOf(
            "" to listOf("Icons from", "Icon style", "Art set", "Real art", "Fetch system art"),
            "-ar" to listOf("مصدر الأيقونات", "شكل الأيقونات", "مجموعة الصور", "صور حقيقية", "جلب صور المنصّات"),
            "-es" to listOf("Íconos desde", "Estilo de íconos", "Set de arte", "Arte real", "Descargar arte de sistemas"),
            "-fr" to listOf("Icônes de", "Style des icônes", "Collection de visuels", "Vrais visuels", "Récupérer les visuels des systèmes"),
            "-ja" to listOf("アイコンの出どころ", "アイコンの描き方", "アートセット", "本物のアート", "機種アートを取得"),
            "-pt-rBR" to listOf("Ícones de", "Estilo de ícone", "Conjunto de arte", "Arte real", "Buscar arte dos sistemas"),
            "-zh-rCN" to listOf("图标来源", "图标画风", "美术套组", "真实图片", "刮削平台图片"),
        )
        val rows = mapOf(
            "" to "Rows of icons", "-ar" to "صفوف الأيقونات", "-es" to "Filas de íconos", "-fr" to "Rangées d’icônes",
            "-ja" to "アイコンの段数", "-pt-rBR" to "Linhas de ícones", "-zh-rCN" to "图标行数",
        )
        for ((lang, names) in art) {
            val iconArt = listOf(hit("art", string(lang, "look_icon_art"), words = string(lang, "look_icon_art_words")))
            for (n in names) assertEquals("$n ($lang)", listOf("art"), matchHits(iconArt, normalize(n), 5).map { it.key })
            val size = listOf(hit("size", string(lang, "look_grid_icon_size"), words = string(lang, "look_grid_icon_size_words")))
            assertEquals(lang, listOf("size"), matchHits(size, normalize(rows.getValue(lang)), 5).map { it.key })
        }
    }

    /** Written "Wi-Fi", typed "wifi": one word, at every letter on the way. */
    @Test
    fun wifiIsOneWord() {
        val row = listOf(hit("wifi", "Wi-Fi"), hit("help", "Your PC", help = "It has to be on the same Wi-Fi."), sort)
        for (q in listOf("wif", "wifi", "wi-f", "wi-fi", "Wi-Fi", "WiFi")) assertEquals(q, listOf("wifi", "help"), matchHits(row, normalize(q), 5).map { it.key })
    }

    /** Battery, by what people call it in each language. */
    @Test
    fun batteryIsFoundByItsWords() {
        val names = mapOf(
            "" to listOf("battery", "percentage", "charge"), "-ar" to listOf("بطارية", "نسبة مئوية", "شحن"), "-es" to listOf("batería", "porcentaje", "carga"),
            "-fr" to listOf("batterie", "pourcentage", "charge"), "-ja" to listOf("バッテリー", "パーセント", "充電"),
            "-pt-rBR" to listOf("bateria", "porcentagem", "carga"), "-zh-rCN" to listOf("电池", "百分比", "充电"),
        )
        for ((lang, words) in names) {
            val row = listOf(hit("battery", "–", words = string(lang, "settings_words_battery", "strings_settings.xml")))
            for (n in words) assertEquals("$n ($lang)", listOf("battery"), matchHits(row, normalize(n), 5).map { it.key })
        }
    }

    /** The middle button's rows and Auto-rotate, by the names they had before. */
    @Test
    fun renamedRowsAreFoundByTheirOldNames() {
        val old = mapOf(
            "" to listOf("Open Monitor with", "Middle button", "Your button opens", "Outside Tandem", "Auto-rotate off"),
            "-ar" to listOf("طريقة فتح المراقب", "الزر الأوسط", "زرّك يفتح", "خارج Tandem", "إيقاف التدوير التلقائي"),
            "-es" to listOf("Abrir Monitor con", "Botón central", "Tu botón abre", "Fuera de Tandem", "Rotación automática apagada"),
            "-fr" to listOf("Ouvrir le moniteur avec", "Bouton central", "Ton bouton ouvre", "Hors de Tandem", "Rotation auto désactivée"),
            "-ja" to listOf("モニターを開くボタン", "中央ボタン", "ボタンで開くもの", "Tandem以外でも使う", "自動回転オフ"),
            "-pt-rBR" to listOf("Abrir Monitor com", "Botão do meio", "O seu botão abre", "Fora do Tandem", "Rotação automática desligada"),
            "-zh-rCN" to listOf("打开监控的按键", "中间键", "你的按键打开", "在 Tandem 之外", "关闭自动旋转"),
        )
        val rows = listOf("monitor_button", "monitor_panel", "monitor_opens_first", "monitor_middle_away", "look_screens_rotation")
        val words = listOf("monitor_button_words", "monitor_middle_words", "monitor_opens_words", "monitor_middle_away_words", "look_screens_rotation_words")
        for ((lang, names) in old) names.forEachIndexed { i, n ->
            val file = if (i < 4) "strings_monitor.xml" else "strings_look.xml"
            val row = listOf(hit(rows[i], string(lang, rows[i], file), words = string(lang, words[i], file)))
            assertEquals("$n ($lang)", listOf(rows[i]), matchHits(row, normalize(n), 5).map { it.key })
        }
    }

    private fun string(lang: String, name: String, file: String = "strings_look.xml"): String {
        val res = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }
        return Regex("<string name=\"$name\">(.*?)</string>").find(File(res, "values$lang/$file").readText())!!.groupValues[1]
    }

    @Test
    fun labelBeatsSynonymBeatsHelp() {
        val inLabel = hit("a", "Game folders")
        val inWords = hit("b", "Rescan", words = "games")
        val inHelp = hit("c", "Sort by", help = "games")
        assertEquals(listOf("a", "b", "c"), matchHits(listOf(inHelp, inWords, inLabel), "game", 5).map { it.key })
    }
}
