package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R

/** The start screen: pick a game, or open the gallery. Fully offline, no account. */
class MenuActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val title = Ui.textView(this, 28f).apply { text = getString(R.string.app_name) }
        column.addView(title)

        for (game in all) {
            val button = Ui.button(this, getString(game.title)) {
                startActivity(Intent(this, RulesActivity::class.java).putExtra(RulesActivity.EXTRA_GAME, game.id))
            }
            column.addView(button, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                setMargins(Ui.dp(this@MenuActivity, 14), Ui.dp(this@MenuActivity, 6), Ui.dp(this@MenuActivity, 14), Ui.dp(this@MenuActivity, 6))
            })
        }

        val gallery = Ui.button(this, getString(R.string.gallery_title)) {
            startActivity(Intent(this, GalleryActivity::class.java))
        }
        column.addView(gallery, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(Ui.dp(this@MenuActivity, 14), Ui.dp(this@MenuActivity, 18), Ui.dp(this@MenuActivity, 14), Ui.dp(this@MenuActivity, 6))
        })

        val foot = Ui.textView(this, 13f).apply {
            text = getString(R.string.menu_footer)
            setPadding(Ui.dp(this@MenuActivity, 14), Ui.dp(this@MenuActivity, 16), Ui.dp(this@MenuActivity, 14), Ui.dp(this@MenuActivity, 8))
        }
        column.addView(foot)

        val scroll = ScrollView(this).apply { addView(column, MATCH_PARENT, WRAP_CONTENT) }
        setContentView(scroll)
        insetScreen(scroll)
    }

    /** One entry per game: title, rules text and the activity that plays it. */
    data class GameInfo(val id: String, val title: Int, val rules: Int, val activity: Class<*>)

    companion object {
        val all = listOf(
            GameInfo("squiggle", R.string.title_squiggle, R.string.rules_squiggle, SquiggleActivity::class.java),
            GameInfo("ticTacToe", R.string.title_tictactoe, R.string.rules_tictactoe, TicTacToeActivity::class.java),
            GameInfo("foldedMonster", R.string.title_monster, R.string.rules_monster, MonsterActivity::class.java),
            GameInfo("dotsAndBoxes", R.string.title_dotsandboxes, R.string.rules_dotsandboxes, DotsAndBoxesActivity::class.java),
            GameInfo("paperSoccer", R.string.title_papersoccer, R.string.rules_papersoccer, PaperSoccerActivity::class.java),
        )

        fun find(id: String): GameInfo = all.first { it.id == id }
    }
}
