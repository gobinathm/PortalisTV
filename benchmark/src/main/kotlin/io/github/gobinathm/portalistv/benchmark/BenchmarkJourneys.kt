package io.github.gobinathm.portalistv.benchmark

import android.os.SystemClock
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

internal const val TARGET_PACKAGE_BASE = "io.github.gobinathm.portalistv"
internal const val TARGET_PACKAGE = "$TARGET_PACKAGE_BASE.benchmark"

/** The mock portal's cards in Home's Live TV and On Demand rows; no name is in both. */
internal val LIVE_ROW = setOf("All channels", "Test streams", "Movies", "Filler")
internal val ON_DEMAND_ROW = setOf("Browse On Demand", "My list", "Films", "Series", "Filler movies")

/** The steps the benchmarks and the Baseline Profile take through the app, with remote keys only. */
internal class BenchmarkJourneys(private val scope: MacrobenchmarkScope, private val portalUrl: String) {
    private val device get() = scope.device

    /** Scrolls the open list the way a remote does, one press at a time. */
    fun scroll() {
        repeat(SCROLL_PRESSES) { press { pressDPadDown() } }
        device.waitForIdle()
    }

    /**
     * Seeds the mock portal profile, opens Home, picks [card] (the first card of the row listing
     * [rowCards]) and moves into the list it opens.
     */
    fun open(card: String, rowCards: Set<String>, waitFor: String) {
        // Without a startup mode the app isn't restarted between iterations, and would reopen
        // where the last one left it; start each from Home.
        scope.killProcess()
        device.executeShellCommand(
            "am broadcast -n $TARGET_PACKAGE/$TARGET_PACKAGE_BASE.benchmark.SeedProfileReceiver --es url $portalUrl",
        )
        // The only profile opens at start, with focus on the first card of its first row.
        scope.startActivityAndWait()
        check(device.wait(Until.hasObject(By.text("Live TV")), TIMEOUT_MS)) { "Home didn't load: ${screenText()}" }
        // Home places its first focus once its rows have loaded; pressing before that moves it away.
        check(device.wait(Until.hasObject(By.focused(true)), TIMEOUT_MS)) { "Nothing took focus on Home" }
        device.waitForIdle()
        check(device.wait(Until.hasObject(By.text("On demand")), TIMEOUT_MS)) { "On Demand didn't load" }
        device.waitForIdle()
        // Remote keys only: a touch would put the TV in touch mode, where the first key press is lost.
        var moves = 0
        while (!focusedHas(card)) {
            check(moves++ < MAX_ROW_MOVES) { "Couldn't reach \"$card\" on Home: ${screenText()}" }
            // To the card's row, which focus may enter at any card, then left to its start. On Demand
            // loads last but sits above Live TV, so focus can start on either side of it.
            when {
                // The On Demand card opened is the last of its row, the Live TV one the first.
                rowCards.any(::focusedHas) ->
                    press { if (rowCards == ON_DEMAND_ROW) pressDPadRight() else pressDPadLeft() }
                LIVE_ROW.any(::focusedHas) && rowCards == ON_DEMAND_ROW -> press { pressDPadUp() }
                else -> press { pressDPadDown() }
            }
            settle()
        }
        press { pressDPadCenter() }
        // Home shows some of the same names.
        check(device.wait(Until.gone(By.text("Live TV")), TIMEOUT_MS)) { "\"$card\" didn't open: ${screenText()}" }
        check(device.wait(Until.hasObject(By.textStartsWith(waitFor)), TIMEOUT_MS)) { "\"$waitFor\" didn't load" }
        settle()
        // From the category rail into the list.
        press { pressDPadRight() }
        settle()
    }

    /**
     * From where [open] left focus to the Guide button, and into the guide. On a slow TV the move
     * into the list can land before the list takes focus, leaving focus on [railEntry]; from
     * there it is Right, from the list Up.
     */
    fun openGuide(railEntry: String) {
        var moves = 0
        while (!focusedHas(GUIDE_BUTTON)) {
            check(moves++ < MAX_ROW_MOVES) { "Couldn't reach the Guide button: ${screenText()}" }
            val onRail = focusedHas(railEntry)
            press { if (onRail) pressDPadRight() else pressDPadUp() }
            settle()
        }
        press { pressDPadCenter() }
        check(device.wait(Until.hasObject(By.textEndsWith("· $GUIDE_BUTTON")), TIMEOUT_MS)) { "The guide didn't open" }
        // The guide focuses its first channel once the channels are in.
        check(device.wait(Until.hasObject(By.focused(true)), TIMEOUT_MS)) { "Nothing took focus in the guide" }
        device.waitForIdle()
    }

    /** From the row [open] left focus on, to the grid of all its posters behind See all. */
    fun openGrid(waitFor: String) {
        var moves = 0
        while (!focusedHas(SEE_ALL)) {
            check(moves++ < MAX_TITLE_MOVES) { "Couldn't reach See all: ${screenText()}" }
            press { pressDPadRight() }
            settle()
        }
        press { pressDPadCenter() }
        check(device.wait(Until.gone(By.text(SEE_ALL)), TIMEOUT_MS)) { "The grid didn't open: ${screenText()}" }
        check(device.wait(Until.hasObject(By.textStartsWith(waitFor)), TIMEOUT_MS)) { "\"$waitFor\" didn't load" }
        settle()
        // From the category rail into the grid.
        press { pressDPadRight() }
        settle()
    }

    /** Waits until focus is where the last press put it: rows that load can still move it. */
    private fun settle() {
        device.waitForIdle()
        SystemClock.sleep(SETTLE_MS)
    }

    /** What the screen shows, for failure messages. */
    private fun screenText(): String =
        device.currentPackageName + ": " +
            device.findObjects(By.textContains("")).mapNotNull { it.text }.joinToString(" | ")

    /** Whether the focused element (a card) shows [text]; the text sits in a child of the focused node. */
    private fun focusedHas(text: String): Boolean {
        val focused = device.findObject(By.focused(true)) ?: return false
        // Focus can move on between finding the node and reading it; callers ask again.
        return try {
            focused.text == text || focused.hasObject(By.text(text))
        } catch (_: StaleObjectException) {
            false
        }
    }

    /**
     * Presses a key only while the app under test is on screen. A benchmark drives a real TV;
     * keys sent to the launcher would open other apps.
     */
    private fun press(key: UiDevice.() -> Boolean) {
        checkInApp()
        device.key()
    }

    private fun checkInApp() = check(device.currentPackageName == TARGET_PACKAGE) {
        "Stopped: ${device.currentPackageName} is on screen, not the app under test"
    }

    private companion object {
        const val SCROLL_PRESSES = 80
        const val TIMEOUT_MS = 20_000L
        const val MAX_ROW_MOVES = 20
        const val SETTLE_MS = 500L
        const val GUIDE_BUTTON = "Guide"

        /** The card after a row's last title on the On Demand page, and more presses than reach it. */
        const val SEE_ALL = "See all"
        const val MAX_TITLE_MOVES = 30
    }
}
