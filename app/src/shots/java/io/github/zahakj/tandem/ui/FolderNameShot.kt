package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.test.onNodeWithText

/** The folder's own name stands in its header, whole, in every view and however deep it lies. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class FolderNameShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private fun names(tag: String, lang: String, top: Int, font: Float, name: String, above: List<String>, alone: Boolean = false) {
        val stage = FolderStage(rule, "folder-names")
        val bad = ArrayList<String>()
        stage.open("grid", lang, top, name, font, above, alone)
        for (v in io.github.zahakj.tandem.data.FolderViews.ALL.map { it.first }) {
            rule.runOnUiThread { io.github.zahakj.tandem.data.IconGridStore.setFolderView(stage.id, v) }
            stage.settle(2500)
            stage.look("$tag-$v")
            val n = rule.onAllNodes(androidx.compose.ui.test.hasTestTag(FOLDER_NAME_TAG)).fetchSemanticsNodes()
            val whole = n.singleOrNull()?.let { s ->
                val said = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
                s.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(said)
                val t = said.single(); t.layoutInput.text.text.endsWith(name) && !t.isLineEllipsized(t.lineCount - 1) && t.multiParagraph.maxIntrinsicWidth <= s.size.width + 1
            }
            if (whole != true) bad += "$v: $whole"
        }
        stage.close()
        assertTrue("$tag, the name is whole in every view: $bad", bad.isEmpty())
    }

    private val deep = listOf("Everything there is", "Handhelds of old")
    @Test fun everyView() = names("two", "en", 960, 1f, "Favourites of mine", emptyList())
    @Test fun deepAndNarrow() = names("narrow", "en", 620, 1.3f, "Favourites of mine", deep)
    @Test fun deepOneScreen() = names("one", "en", 620, 1f, "Favourites of mine", deep, alone = true)
    @Test fun deepArabic() = names("narrow-ar", "ar", 620, 1.3f, "ألعابي المفضلة", listOf("كل ما هو موجود هنا", "الأجهزة المحمولة"))
}
