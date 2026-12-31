package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** The saved race: the three ready tracks by name, a drawn one by its points, and bad saves refused. */
class RacetrackCodecTest {
    private val tablet = Area(48f, 220f, 944f, 1180f)

    private fun ellipse(): Track {
        val centre = (0 until 48).map { i ->
            val a = Math.toRadians(360.0 * i / 48)
            Pt((10f + 6f * cos(a)).toFloat(), (13f + 8f * sin(a)).toFloat())
        }
        return Track(centre, centre.first())
    }

    @Test
    fun theReadyTracksAreSavedByName() {
        assertEquals(listOf("oval", "circuit", "kidney"), RacetrackTracks.names)
        for (name in RacetrackTracks.names) {
            assertEquals("the name is the saved text", name, encodeTrack(RacetrackTracks.named(name)!!))
            assertEquals(RacetrackTracks.named(name), decodeTrack(name))
        }
        assertNull("a drawn loop has no name", RacetrackTracks.nameOf(ellipse()))
        assertNull(RacetrackTracks.named("round"))
    }

    @Test
    fun aRaceRoundTripKeepsTheCarsSpeedCrossingsAndFlags() {
        var s = Racetrack.start(tablet, RacetrackTracks.oval)
        s = Racetrack.play(s, Racetrack.moves(s, 0).first())!!
        s = Racetrack.play(s, Racetrack.moves(s, 1).first())!!
        val back = RacetrackCodec.decode(RacetrackCodec.encode(s))
        assertEquals("the whole race comes back", s, back)
        assertEquals(s.track, back.track)
    }

    @Test
    fun aDrawnTrackComesBackPointForPoint() {
        val track = ellipse()
        val text = encodeTrack(track)
        assertTrue("a drawn track carries its points: $text", text.startsWith("drawn:"))
        val back = decodeTrack(text)
        assertEquals("the centreline is exact", track.centre, back.centre)
        assertEquals("the start is exact", track.start, back.start)
    }

    @Test
    fun aRaceOnADrawnTrackIsSavedWithIt() {
        val s = Racetrack.start(tablet, ellipse())
        val back = RacetrackCodec.decode(RacetrackCodec.encode(s))
        assertEquals(s.track.centre, back.track.centre)
    }

    @Test
    fun theGameStartsOnTheNamedTrack() {
        assertEquals(RacetrackTracks.kidney, RacetrackGame.start(GameOptions(tablet, mapOf("track" to "kidney"))).track)
        assertEquals("no track named: the oval", RacetrackTracks.oval, RacetrackGame.start(GameOptions(tablet)).track)
    }

    @Test
    fun aSnapshotWithABadTurnIsRefused() {
        val s = Racetrack.start(tablet, RacetrackTracks.oval)
        val fields = (RacetrackCodec.encode(s) as Json.Obj).fields.toMutableMap()
        fields["turn"] = Json.Num(2.0)
        assertThrows(IllegalArgumentException::class.java) { RacetrackCodec.decode(Json.Obj(fields)) }
    }

    @Test
    fun aCarOffTheTrackIsRefused() {
        val s = Racetrack.start(tablet, RacetrackTracks.oval)
        val fields = (RacetrackCodec.encode(s) as Json.Obj).fields.toMutableMap()
        fields["fox"] = io.github.wdaniel1993.inkduo.core.data.obj(
            "x" to Json.Num(0.0), "y" to Json.Num(0.0), "dx" to Json.Num(0.0), "dy" to Json.Num(0.0),
        )
        assertThrows(IllegalArgumentException::class.java) { RacetrackCodec.decode(Json.Obj(fields)) }
    }

    @Test
    fun anUnknownOrBrokenTrackTextIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { decodeTrack("round") }
        assertThrows(IllegalArgumentException::class.java) { decodeTrack("drawn:1,1|2,2;3,3") }
        assertThrows(IllegalArgumentException::class.java) { decodeTrack("drawn:1,1|2,2;3,3;4,4") }
        assertNotNull("a real track still decodes", decodeTrack(encodeTrack(ellipse())))
    }
}
