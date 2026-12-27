package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonTest {

    @Test
    fun aTreeSurvivesStringifyAndParse() {
        val tree = obj(
            "name" to Json.Str("Title \"with\" escapes\nand \\ slashes"),
            "count" to Json.Num(42.0),
            "tiny" to Json.Num(0.25),
            "flag" to Json.Bool(true),
            "none" to Json.Null,
            "list" to arr(listOf(Json.Num(1.0), Json.Num(2.0), Json.Str("x"))),
        )
        val text = tree.stringify()
        assertEquals(tree, parseJson(text))
    }

    @Test
    fun integerNumbersPrintWithoutAFractionAndFloatsStayShort() {
        assertEquals("{\"a\":7,\"b\":0.25}", obj("a" to Json.Num(7.0), "b" to Json.Num(0.25)).stringify())
    }

    @Test
    fun aGalleryPictureSurvivesTheCodec() {
        val stroke = Stroke(listOf(InkPoint(1f, 2f, 0.5f), InkPoint(3.5f, 4f, 0.75f)))
        val picture = GalleryPicture(
            id = 1766000000000L,
            game = "squiggle",
            title = "cat",
            createdAt = 1766000000000L,
            width = 800f,
            height = 1200f,
            layers = listOf(DrawnStroke(InkStyle.HEAVY, stroke), DrawnStroke(InkStyle.SOLID, stroke)),
        )
        val decoded = decodeGallery(parseJson(encodeGallery(listOf(picture)).stringify()))
        assertEquals(listOf(picture), decoded)
        assertEquals(stroke.points, decoded[0].layers[0].stroke.points)
    }

    @Test
    fun aSessionSurvivesTheCodecAndCarriesItsVersion() {
        val session = Session(
            game = "ticTacToe",
            state = obj("turn" to Json.Num(1.0)),
            ink = listOf(DrawnStroke(InkStyle.DASHED, Stroke(listOf(InkPoint(5f, 6f, 1f))))),
        )
        val text = session.toJson().stringify()
        assertTrue(text.contains("\"version\":2"))
        val decoded = parseJson(text).toSession()
        assertEquals(session, decoded)
    }

    @Test
    fun anAreaAndAStrokeRoundTripAsHelpers() {
        val area = Area(1f, 2f, 3.5f, 4.25f)
        assertEquals(area, area.toJson().let { (it as Json.Obj).toArea() })
        val stroke = Stroke(listOf(InkPoint(10.5f, 20.25f, 0.5f), InkPoint(30f, 40f, 1f)))
        val decoded = stroke.toJson().also { assertNotNull(it) }.toStroke()
        assertEquals(stroke.points, decoded.points)
    }

    @Test
    fun aFloatDerivedDoubleRoundTripsExactly() {
        val value = 0.1f.toDouble()
        assertEquals(Json.Num(value), parseJson(Json.Num(value).stringify()))
    }

    @Test
    fun escapesAndControlCharactersSurvive() {
        val tree = obj("s" to Json.Str("line\nbreak\ttab \"quote\" slash \\ \u0001"))
        assertEquals(tree, parseJson(tree.stringify()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun aTruncatedDocumentIsRefused() {
        parseJson("{\"a\":")
    }

    @Test(expected = IllegalArgumentException::class)
    fun aTruncatedEscapeIsRefused() {
        parseJson("\"abc\\")
    }

    @Test(expected = IllegalArgumentException::class)
    fun aNumberOutOfRangeIsRefused() {
        parseJson("[1e999]")
    }

    @Test
    fun theGalleryKeepsItsOwnVersionSoOldGalleriesStillLoad() {
        val text = encodeGallery(emptyList()).stringify()
        assertTrue(text.contains("\"version\":1"))
        assertEquals(emptyList<GalleryPicture>(), decodeGallery(parseJson(text)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun aVersionOneSessionIsRefused() {
        // Version 1 predates the inset boards, so its saved board area no longer fits.
        parseJson("{\"version\":1,\"game\":\"dotsAndBoxes\",\"state\":{},\"ink\":[]}").toSession()
    }

    @Test(expected = IllegalArgumentException::class)
    fun aForeignGalleryVersionIsRefused() {
        decodeGallery(parseJson("{\"version\":99,\"pictures\":[]}"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun aForeignSessionVersionIsRefused() {
        parseJson("{\"version\":99,\"game\":\"x\",\"state\":{},\"ink\":[]}").toSession()
    }

    @Test(expected = IllegalArgumentException::class)
    fun aPictureWithAZeroCanvasIsRefused() {
        val json = encodeGallery(listOf(GalleryPicture(1L, "squiggle", "x", 1L, 0f, 10f, emptyList())))
        decodeGallery(parseJson(json.stringify()))
    }

    @Test
    fun aSessionCarriesItsUndoStepsAndAnOldSessionHasNone() {
        val state = obj("size" to Json.Num(6.0))
        val before = obj("size" to Json.Num(5.0))
        val ink = List(3) { io.github.wdaniel1993.inkduo.core.game.DrawnStroke(io.github.wdaniel1993.inkduo.core.game.InkStyle.SOLID, io.github.wdaniel1993.inkduo.core.TestInk.line(0f, 0f, 1f, 1f)) }
        val session = Session("dotsAndBoxes-6", state, ink, listOf(UndoSnapshot(before, 3)))
        val decoded = parseJson(session.toJson().stringify()).toSession()
        assertEquals(1, decoded.undo.size)
        assertEquals(before, decoded.undo[0].state)
        assertEquals(3, decoded.undo[0].ink)
        // A session saved before undo was stored has no "undo" and decodes with none.
        val old = parseJson("{\"version\":2,\"game\":\"x\",\"state\":{},\"ink\":[]}").toSession()
        assertTrue(old.undo.isEmpty())
    }
}
