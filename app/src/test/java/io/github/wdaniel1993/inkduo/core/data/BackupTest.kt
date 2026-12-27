package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Backup of the gallery: the file round-trips with titles and ink, refuses foreign text, and importing twice adds no duplicates. */
class BackupTest {

    private fun picture(id: Long, title: String, game: String = "squiggle", drawing: Long = id): GalleryPicture = GalleryPicture(
        id = id,
        game = game,
        title = title,
        createdAt = 1_766_700_000_000L + drawing,
        width = 800f,
        height = 600f,
        layers = listOf(
            DrawnStroke(
                InkStyle.SOLID,
                Stroke(listOf(InkPoint(10f, 20f, 1f), InkPoint(30f, 40f, 0.5f), InkPoint(50f, 60f, 0.25f))),
            ),
        ),
    )

    @Test
    fun aBackupRoundTripsEveryPictureWithItsTitleAndInk() {
        val pictures = listOf(picture(1L, "Cat in a Teacup"), picture(2L, "Folded Wizard", "foldedMonster"))
        val text = Backup.encode(pictures)
        val back = Backup.decode(text)
        assertNotNull("the backup decodes", back)
        assertEquals("both pictures", 2, back!!.size)
        assertEquals(pictures, back)
        assertEquals("Cat in a Teacup", back[0].title)
        assertEquals("Folded Wizard", back[1].title)
        assertEquals("ink survives", pictures[0].layers, back[0].layers)
    }

    @Test
    fun foreignOrCorruptTextIsNotABackup() {
        assertNull(Backup.decode(""))
        assertNull(Backup.decode("not json at all"))
        assertNull(Backup.decode("{\"hello\":1}"))
        // A plain gallery file is not the wrapped backup format.
        assertNull(Backup.decode(encodeGallery(listOf(picture(1L, "Cat"))).stringify()))
        // Right wrapper, wrong version inside: refused, not half-imported.
        assertNull(
            Backup.decode(
                "{\"app\":\"inkduo\",\"kind\":\"pictures\",\"gallery\":{\"version\":99,\"pictures\":[]}}",
            ),
        )
        // Right wrapper, a picture with a bad canvas size: refused as a whole.
        assertNull(
            Backup.decode(
                "{\"app\":\"inkduo\",\"kind\":\"pictures\",\"gallery\":{\"version\":1,\"pictures\":[{\"id\":1,\"game\":\"squiggle\",\"title\":\"x\",\"createdAt\":1,\"width\":0,\"height\":10,\"layers\":[]}]}}",
            ),
        )
    }

    @Test
    fun importingTheSameBackupTwiceAddsNoDuplicates() {
        val backup = Backup.decode(Backup.encode(listOf(picture(1L, "Cat"), picture(2L, "Dog"))))!!
        val first = Backup.merge(emptyList(), backup)
        assertEquals("a fresh gallery takes both", 2, first.second)
        assertEquals(2, first.first.size)
        val second = Backup.merge(first.first, backup)
        assertEquals("importing the same file again adds nothing", 0, second.second)
        assertEquals("and duplicates nothing", 2, second.first.size)
    }

    @Test
    fun anImportedPictureJoinsAnExistingGalleryAndAnIdClashKeepsBoth() {
        val existing = listOf(picture(1L, "Cat"), picture(5L, "Owl House"))
        // Same id 1 but a different drawing (another device's picture) and a new picture with id 9.
        val incoming = listOf(picture(1L, "A Different Cat", drawing = 2L), picture(9L, "New One"))
        val (merged, added) = Backup.merge(existing, incoming)
        assertEquals("both incoming pictures are added", 2, added)
        assertEquals("existing two plus incoming two", 4, merged.size)
        assertEquals("the clashing id gets a fresh id", 4, merged.map { it.id }.distinct().size)
        val clash = merged.first { it.title == "A Different Cat" }
        assertTrue("a new id, larger than every taken one", clash.id > 9L)
        assertEquals("the existing Cat is untouched", "Cat", merged.first { it.id == 1L }.title)
    }

    @Test
    fun aPictureRenamedAfterTheExportComesBackAsTheSamePictureAndKeepsTheTabletTitle() {
        val existing = listOf(picture(1L, "Cat"))
        // The same drawing exported before the rename: same drawing, other title, same id.
        val renamed = listOf(picture(1L, "Mein Kater"))
        val (merged, added) = Backup.merge(existing, renamed)
        assertEquals("no copy is added for a rename", 0, added)
        assertEquals("still one picture", 1, merged.size)
        assertEquals("the title on the tablet stays", "Cat", merged.single().title)
    }

    @Test
    fun aPictureWithAChangedIdIsTheSameDrawingAndImportingTwiceAddsNothing() {
        val existing = listOf(picture(1L, "Cat"))
        // Exported again from another install where the id changed: the drawing is the same.
        val otherId = listOf(picture(9L, "Cat", drawing = 1L))
        val first = Backup.merge(existing, otherId)
        assertEquals("a changed id is not a new picture", 0, first.second)
        assertEquals("and the tablet's id and title stay", 1L, first.first.single().id)
        assertEquals("Cat", first.first.single().title)
        val second = Backup.merge(first.first, otherId)
        assertEquals("importing it again adds nothing", 0, second.second)
        assertEquals(1, second.first.size)
    }

    @Test
    fun theExportRoundsPointsToTwoDecimalsAndMergeComparesWithTheSameRounding() {
        val detailed = picture(1L, "Cat").let { p ->
            p.copy(layers = listOf(DrawnStroke(InkStyle.SOLID, Stroke(listOf(InkPoint(12.345678f, 98.765432f, 0.123456f), InkPoint(50.5f, 60.25f, 1f))))))
        }
        val text = Backup.encode(listOf(detailed))
        val back = Backup.decode(text)!!.single()
        val pts = back.layers.single().stroke.points
        assertEquals("x rounded to 2 decimals", 12.35f, pts[0].x, 0.0001f)
        assertEquals("y rounded to 2 decimals", 98.77f, pts[0].y, 0.0001f)
        assertEquals("pressure rounded to 2 decimals", 0.12f, pts[0].pressure, 0.0001f)
        // The gallery keeps the unrounded original; the rounded export still is the same drawing.
        val (merged, added) = Backup.merge(listOf(detailed), listOf(Backup.rounded(detailed)))
        assertEquals("the rounded export is the same picture", 0, added)
        assertEquals("and the tablet's copy is untouched", detailed, merged.single())
    }

    @Test
    fun threeHundredDetailedPicturesExportAndImportTwiceThroughAStream() {
        val rnd = java.util.Random(7)
        val pictures = (1..300).map { id ->
            val strokes = (1..6).map { k ->
                val pts = (1..60).map { InkPoint(rnd.nextFloat() * 900f, rnd.nextFloat() * 1200f, 0.2f + rnd.nextFloat()) }
                DrawnStroke(InkStyle.SOLID, Stroke(pts))
            }
            GalleryPicture(
                id = id.toLong(), game = "squiggle", title = "Picture $id",
                createdAt = 1_766_700_000_000L + id, width = 800f, height = 1200f, layers = strokes,
            )
        }
        val sw = java.io.StringWriter()
        Backup.write(pictures, sw)
        val text = sw.toString()
        assertTrue("a sizeable stream (${text.length} chars)", text.length > 500_000)
        assertTrue("points are 2 decimals only", !text.contains("123.456789"))
        val imported = Backup.read(java.io.StringReader(text))
        assertNotNull("everything the app exported is importable", imported)
        assertEquals(300, imported!!.size)
        val first = Backup.merge(emptyList(), imported)
        assertEquals("the first import adds all 300", 300, first.second)
        val second = Backup.merge(first.first, imported)
        assertEquals("importing the same file again adds nothing", 0, second.second)
        assertEquals(300, second.first.size)
    }

    @Test
    fun anOversizedFileIsReportedAsTooBigNotAsNotABackup() {
        val rnd = java.util.Random(5)
        val big = Backup.encode((1..5).map { id ->
            picture(id.toLong(), "P$id").copy(layers = listOf(DrawnStroke(InkStyle.SOLID, Stroke((1..200).map { InkPoint(rnd.nextFloat() * 900f, rnd.nextFloat() * 1200f, 1f) }))))
        })
        val tooBig = runCatching { Backup.read(java.io.StringReader(big), maxChars = 1000) }.exceptionOrNull()
        assertTrue("too big throws TooBigException", tooBig is Backup.TooBigException)
    }

    @Test
    fun theExportWritesCleanDecimalTextSoAPointTakesAboutTwentyCharacters() {
        val p = picture(1L, "Cat").let { pic ->
            pic.copy(layers = listOf(DrawnStroke(InkStyle.SOLID, Stroke(listOf(InkPoint(512.3456f, 1024.2749f, 0.98765f), InkPoint(1.004f, 0.5f, 1f))))))
        }
        val text = Backup.encode(listOf(p))
        assertTrue("clean decimals, no float noise: ${text.take(320)}", text.contains("512.35") && text.contains("1024.27"))
        assertFalse("never 512.3400268554688", text.contains("512.34002") || text.contains("E-") || text.contains("E4"))
        // The per-point budget is measured on a real export of detailed pictures.
        val rnd = java.util.Random(3)
        val detailed = (1..20).map { id ->
            picture(id.toLong(), "P$id").copy(layers = listOf(DrawnStroke(InkStyle.SOLID, Stroke((1..2000).map { InkPoint(rnd.nextFloat() * 900f, rnd.nextFloat() * 1200f, 0.2f + rnd.nextFloat() * 0.8f) }))))
        }
        val big = Backup.encode(detailed)
        val perPoint = big.length.toDouble() / (20.0 * 2000.0)
        assertTrue("a point takes at most 25 characters on average (was $perPoint)", perPoint <= 25.0)
    }

    @Test
    fun threeHundredPicturesOfEightThousandPointsEachExportUnderTheLimitAndImportTwice() {
        val rnd = java.util.Random(11)
        val pictures = (1..300).map { id ->
            val pts = (1..8000).map { InkPoint(rnd.nextFloat() * 900f, rnd.nextFloat() * 1200f, 0.2f + rnd.nextFloat() * 0.8f) }
            GalleryPicture(
                id = id.toLong(), game = "squiggle", title = "Big $id", createdAt = 1_766_700_000_000L + id,
                width = 900f, height = 1200f, layers = listOf(DrawnStroke(InkStyle.SOLID, Stroke(pts))),
            )
        }
        val file = java.io.File.createTempFile("inkduo-big-backup", ".json")
        try {
            file.bufferedWriter(Charsets.UTF_8).use { w -> Backup.write(pictures, w) }
            val chars = file.length()
            assertTrue("the file fits under the 64 MB read cap ($chars chars)", chars < Backup.MAX_CHARS)
            val perPoint = chars.toDouble() / (300.0 * 8000.0)
            assertTrue("at most 25 characters per point on average (was $perPoint)", perPoint <= 25.0)
            val imported = file.bufferedReader(Charsets.UTF_8).use { Backup.read(it) }
            assertNotNull("the big export is importable", imported)
            assertEquals(300, imported!!.size)
            assertEquals("all 8000 points survive", 8000, imported[0].layers[0].stroke.points.size)
            val first = Backup.merge(emptyList(), imported)
            assertEquals("first import takes all 300", 300, first.second)
            val second = Backup.merge(first.first, imported)
            assertEquals("second import adds nothing", 0, second.second)
            assertEquals(300, second.first.size)
        } finally {
            file.delete()
        }
    }
}
