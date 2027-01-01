package io.github.wdaniel1993.inkduo.app

import android.content.Context
import io.github.wdaniel1993.inkduo.R

/**
 * The game rules return their refusal reasons as English text (pure Kotlin, no Android there).
 * The screens show them in the device language through these strings; an unknown reason falls
 * through unchanged, and so does every language without a translation (English fallback).
 */
object Messages {

    private val byText: Map<String, Int> = mapOf(
        "That cell is taken" to R.string.msg_cell_taken,
        "The game is over" to R.string.msg_game_over,
        "Draw your mark inside one cell" to R.string.msg_mark_in_cell,
        "That board is finished" to R.string.msg_board_finished,
        "Play in the framed board" to R.string.msg_play_framed_board,
        "Draw a line between two dots" to R.string.msg_line_between_dots,
        "Start the line on a dot" to R.string.msg_start_on_dot,
        "End the line on a dot" to R.string.msg_end_on_dot,
        "Join two neighbouring dots" to R.string.msg_neighbour_dots,
        "That line is already drawn" to R.string.msg_line_already_drawn,
        "Draw from the ball to a neighbouring point" to R.string.msg_soccer_from_ball,
        "Start the line at the ball" to R.string.msg_soccer_start_on_ball,
        "End the line on a point" to R.string.msg_soccer_end_on_point,
        "Draw to a neighbouring point" to R.string.msg_soccer_to_neighbour,
        "Move to one of the 8 neighbouring points" to R.string.msg_soccer_eight_neighbours,
        "You cannot move along the border" to R.string.msg_soccer_no_border,
        "That line is already used" to R.string.msg_soccer_line_used,
        "Draw from your car to a dot" to R.string.msg_racetrack_from_car,
        "Start the line at your car" to R.string.msg_racetrack_start_at_car,
        "End the line on a dot" to R.string.msg_racetrack_end_on_dot,
        "Draw to one of the marked dots" to R.string.msg_racetrack_marked_dot,
        "Draw one closed loop" to R.string.msg_racetrack_closed_loop,
        "The track is too short" to R.string.msg_racetrack_too_short,
        "The track leaves the page" to R.string.msg_racetrack_off_page,
        "The track crosses itself" to R.string.msg_racetrack_crosses,
        "Two parts of the track are too close" to R.string.msg_racetrack_too_close,
        "Draw a line from one dot to another" to R.string.msg_sim_line_dots,
        "Join two different dots" to R.string.msg_sim_two_dots,
        "It is not time for a new squiggle" to R.string.msg_squiggle_not_time,
        "One line only — Undo or Done" to R.string.msg_squiggle_one_line,
        "Go a bit wilder" to R.string.msg_squiggle_wilder,
        "Draw one squiggle first" to R.string.msg_squiggle_first,
        "No part is being drawn" to R.string.msg_monster_no_part,
        "Stay inside your part of the page" to R.string.msg_monster_stay_zone,
        "That dot is full" to R.string.msg_sprouts_dot_full,
        "A loop needs two free ends" to R.string.msg_sprouts_loop_ends,
        "The line crosses or touches a line" to R.string.msg_sprouts_cross_line,
        "The line crosses or touches a dot" to R.string.msg_sprouts_cross_dot,
        "The line crosses itself" to R.string.msg_sprouts_cross_self,
        "Too close to another line" to R.string.msg_sprouts_close_line,
        "Too close to a dot" to R.string.msg_sprouts_close_dot,
        "The line is too close to itself" to R.string.msg_sprouts_close_self,
        "The line is too short" to R.string.msg_sprouts_too_short,
        "Draw a line or a cross" to R.string.msg_sinkfleet_empty,
        "Draw inside the sea" to R.string.msg_sinkfleet_inside,
        "Draw a straight line along a row or a column" to R.string.msg_sinkfleet_straight,
        "A ship is 2, 3 or 4 cells long" to R.string.msg_sinkfleet_ship_length,
        "No ship of that size left" to R.string.msg_sinkfleet_no_ship,
        "Ships may not touch, not even at the corners" to R.string.msg_sinkfleet_touch,
        "Draw a cross in one cell" to R.string.msg_sinkfleet_one_cell,
        "That cell was already shot" to R.string.msg_sinkfleet_already_shot,
        "Tap Done first" to R.string.msg_sinkfleet_done_first,
    )

    fun localize(context: Context, message: String): String =
        byText[message]?.let { context.getString(it) } ?: message
}
