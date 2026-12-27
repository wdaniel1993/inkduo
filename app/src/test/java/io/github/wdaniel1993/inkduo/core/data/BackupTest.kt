package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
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
}
