package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.games.bridge.VehicleKind
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BridgeStringsTest {

    private fun check(expected: Map<VehicleKind, List<String>>) {
        val app = RuntimeEnvironment.getApplication()
        for (kind in VehicleKind.values()) {
            val actual = listOf(
                app.getString(bonusOfferRes(kind)),
                app.getString(bonusOkRes(kind)),
                app.getString(bonusBrokeRes(kind)),
                app.getString(bonusGoalRes(kind)),
            )
            assertEquals("bonus strings for $kind", expected[kind], actual)
        }
    }

    @Test
    @Config(qualifiers = "en-rUS-w750dp-h1000dp-300dpi")
    fun englishBonusStringsCoverEveryVehicle() {
        check(
            mapOf(
                VehicleKind.ON_FOOT to listOf("Send Fox and Owl, too?", "Fox and Owl crossed too!", "Fox and Owl broke the bridge. Your bridge still counts.", "Bonus: Fox and Owl"),
                VehicleKind.BICYCLE to listOf("Send the bicycle, too?", "Bicycle crossed too!", "Bicycle broke the bridge. Your bridge still counts.", "Bonus: Bicycle"),
                VehicleKind.CART to listOf("Send the loaded cart, too?", "Loaded cart crossed too!", "Loaded cart broke the bridge. Your bridge still counts.", "Bonus: Loaded cart"),
                VehicleKind.BUS to listOf("Send the bus, too?", "Bus crossed too!", "Bus broke the bridge. Your bridge still counts.", "Bonus: Bus"),
                VehicleKind.ELEPHANT to listOf("Send the elephant, too?", "Elephant crossed too!", "Elephant broke the bridge. Your bridge still counts.", "Bonus: Elephant"),
            ),
        )
    }

    @Test
    @Config(qualifiers = "de-rDE-w750dp-h1000dp-300dpi")
    fun germanBonusStringsCoverEveryVehicleWithTheRightArticle() {
        check(
            mapOf(
                VehicleKind.ON_FOOT to listOf("Fuchs und Eule auch hinüberschicken?", "Fuchs und Eule sind auch drüben!", "Fuchs und Eule brechen die Brücke. Deine Brücke zählt trotzdem.", "Bonus: Fuchs und Eule"),
                VehicleKind.BICYCLE to listOf("Das Fahrrad auch hinüberschicken?", "Das Fahrrad ist auch drüben!", "Das Fahrrad bricht die Brücke. Deine Brücke zählt trotzdem.", "Bonus: das Fahrrad"),
                VehicleKind.CART to listOf("Den beladenen Karren auch hinüberschicken?", "Der beladene Karren ist auch drüben!", "Der beladene Karren bricht die Brücke. Deine Brücke zählt trotzdem.", "Bonus: der beladene Karren"),
                VehicleKind.BUS to listOf("Den Bus auch hinüberschicken?", "Der Bus ist auch drüben!", "Der Bus bricht die Brücke. Deine Brücke zählt trotzdem.", "Bonus: der Bus"),
                VehicleKind.ELEPHANT to listOf("Den Elefanten auch hinüberschicken?", "Der Elefant ist auch drüben!", "Der Elefant bricht die Brücke. Deine Brücke zählt trotzdem.", "Bonus: der Elefant"),
            ),
        )
    }
}
