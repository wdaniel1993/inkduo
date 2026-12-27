package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R

/** "Show all rules again": every game's rule card in one list, opened from Settings. */
class RulesListActivity : InkActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@RulesListActivity, Design.MARGIN_DP), Design.dp(this@RulesListActivity, Design.MARGIN_DP),
                Design.dp(this@RulesListActivity, Design.MARGIN_DP), Design.dp(this@RulesListActivity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(this, getString(R.string.title_rules_list), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = Design.dp(this@RulesListActivity, Design.GAP_DP / 2) },
        )
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        scroll.addView(content, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        for (game in MenuActivity.all) {
            content.addView(ruleRow(game), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = Design.dp(this@RulesListActivity, Design.GAP_DP / 2)
            })
        }
        content.addView(android.view.View(this), LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, Design.GAP_DP)))

        setContentView(column)
        insetScreen(column)
    }

    private fun ruleRow(game: MenuActivity.GameInfo): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Design.rounded(this@RulesListActivity)
            setPadding(
                Design.dp(this@RulesListActivity, 28), Design.dp(this@RulesListActivity, 10),
                Design.dp(this@RulesListActivity, 28), Design.dp(this@RulesListActivity, 10),
            )
            isClickable = true
            tag = TAG_PREFIX + game.id
            setOnClickListener {
                startActivity(
                    Intent(this@RulesListActivity, RulesActivity::class.java)
                        .putExtra(RulesActivity.EXTRA_GAME, game.id)
                        .putExtra(RulesActivity.EXTRA_RETURN, true),
                )
            }
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(Design.text(this, 31f, 600).apply { text = getString(game.title) })
        titles.addView(
            Design.text(this, 21f, 500).apply {
                text = getString(if (game.group == MenuActivity.Group.DUEL) R.string.tag_duel else R.string.tag_together)
            },
        )
        row.addView(titles, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(Design.text(this, 31f, 600).apply { text = "›" })
        return row
    }

    companion object {
        const val TAG_PREFIX = "ruleRow"
    }
}
