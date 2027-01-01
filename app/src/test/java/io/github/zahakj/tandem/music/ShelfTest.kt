package io.github.zahakj.tandem.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShelfTest {
    private fun t(path: String, title: String? = null, artist: String? = null, album: String? = null, by: String? = null, track: Int = 0, disc: Int = 0, ms: Long = 1000) =
        Tune(path.substringBeforeLast('/'), path.substringAfterLast('/'), 1, 1, Tags(title, artist, album, by, track, disc, 0, ms))

    @Test fun anAlbumIsInOrder() {
        val s = Shelf(listOf(
            t("/m/x/b.mp3", "Two", "Ann", "Hills", "Ann", 2), t("/m/x/a.mp3", "Ten", "Ann", "Hills", "Ann", 10),
            t("/m/x/c.mp3", "One", "Ann", "Hills", "Ann", 1), t("/m/y/d.mp3", "Second disc", "Ann", "Hills", "Ann", 1, 2),
        ))
        assertEquals(listOf("One", "Two", "Ten", "Second disc"), s.records.single().tunes.map { it.title })
    }

    @Test fun discFoldersAreOneAlbum() {
        val s = Shelf(listOf(t("/m/Sea/CD 2/01.mp3", album = "Sea"), t("/m/Sea/CD 1/02.mp3", album = "Sea"), t("/m/Sea/CD 1/01.mp3", album = "Sea")))
        assertEquals(listOf("/m/Sea/CD 1/01.mp3", "/m/Sea/CD 1/02.mp3", "/m/Sea/CD 2/01.mp3"), s.records.single().tunes.map { it.path })
    }

    @Test fun manyArtistsStayTogetherAndTwoOfANameStayApart() {
        val s = Shelf(listOf(
            t("/m/mix/1.mp3", artist = "Ann", album = "Hits"), t("/m/mix/2.mp3", artist = "Bo", album = "Hits"), t("/m/cy/1.mp3", artist = "Cy", album = "Hits"),
        ))
        assertEquals(listOf("" to 2, "Cy" to 1), s.records.map { it.artist to it.tunes.size }.sortedBy { it.first })
    }

    @Test fun withoutTagsTheFolderIsTheAlbum() {
        val r = Shelf(listOf(t("/m/Rainy days/10 Snow.ogg"), t("/m/Rainy days/2 Rain.ogg"))).records.single()
        assertEquals("Rainy days", r.title)
        assertEquals(listOf("2 Rain", "10 Snow"), r.tunes.map { it.title })
    }

    @Test fun aSongThatSaysNothingBelongsToTheOnlyAlbumBesideIt() {
        val bare = t("/m/Hills/6.wav")
        val s = Shelf(listOf(t("/m/Hills/1.mp3", "One", "Ann", "Hills", "Ann", 1), t("/m/Hills/2.mp3", "Two", "Ann", "Hills", "Ann", 2), bare))
        assertEquals(listOf("One", "Two", "6"), s.records.single().tunes.map { it.title })
        assertEquals("Hills", s.recordOf(bare)?.title)
        val two = Shelf(listOf(t("/m/all/1.mp3", album = "Hills"), t("/m/all/2.mp3", album = "Moss"), t("/m/all/6.wav")))
        assertEquals("two albums there: it stays by itself", 3, two.records.size)
    }

    @Test fun aMovedSongIsFoundAgain() {
        val was = t("/m/old/a.mp3", "Dew", "Ann", "Hills", ms = 61_000)
        val now = t("/m/new/b.mp3", "Dew", "Ann", "Hills", ms = 61_000)
        assertEquals(now.path, Shelf(listOf(now, t("/m/new/c.mp3", "Dew", "Bo", "Hills", ms = 61_000))).find(TuneRef.of(was))?.path)
        assertNull("two that fit: neither", Shelf(listOf(now, t("/m/copy/b.mp3", "Dew", "Ann", "Hills", ms = 61_000))).find(TuneRef.of(was)))
    }

    @Test fun articlesDontCountForTheOrder() {
        assertEquals(listOf("Hills", "The Lamp", "Moss"), Shelf(listOf("Moss", "The Lamp", "Hills").map { t("/m/$it/1.mp3", album = it) }).records.map { it.title })
    }

    @Test fun numbersAreReadAsNumbers() {
        assertEquals(listOf("Volume 1", "Volume 2", "Volume 10"), Shelf(listOf("Volume 10", "Volume 2", "Volume 1").map { t("/m/$it/1.mp3", album = it) }).records.map { it.title })
    }

    @Test fun aDiscIsToldAsTheRegexToldIt() {
        val was = Regex("""(?:cd|disc|disk)[ _.-]*\d{1,2}""", RegexOption.IGNORE_CASE)
        for (n in listOf("CD 1", "cd1", "Disc-02", "DISK _. 12", "disc", "cd", "", "CD 123", "CD 1a", "My CD 1", "disco 1", "CD1 2", "cd 1 ", "Discs 1", "cd.-7"))
            assertEquals(n, was.matches(n), Shelf.isDisc(n))
    }

    @Test fun namesHaveOneOrderWhateverTheirDigits() {
        val three = "\u0663 a"; val some = listOf(three, "99 b", "abba", "3 c", "\uFF13 d", "10", "2")
        for (a in some) for (b in some) for (c in some)
            if (Names.compare(a, b) < 0 && Names.compare(b, c) < 0) org.junit.Assert.assertTrue("$a < $b < $c", Names.compare(a, c) < 0)
        assertEquals(listOf("2", "10"), listOf("10", "2").sortedWith(Names))
    }
}
