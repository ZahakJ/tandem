package io.github.zahakj.tandem

/**
 * The handheld's own Back button (KEYCODE_BACK: a Retroid's, a keyboard's, Android's navigation bar) while Tandem has
 * the keys: it does what B does, on every page and whichever screen has the focus. MainActivity turns it into the Back
 * command, so the pages that take B before Android's Back handlers (the Studio, Achievements, a color, a picture's frame)
 * take it too, and it goes back on the press, as B does.
 *
 * Except where holding it may still move an app to the other screen (ControllerHomeService.onBack: Tandem isn't the app
 * in front, its library is only borrowed by the bottom screen): there it waits for the release, which a hold never
 * lets through. Pure, tested in BackKeyTest.
 */
class BackKey {
    /** What one event of the button does. */
    enum class Act {
        /** Goes on as B's own press or release. */
        AsB,
        /** Goes back now, as a whole press of B. */
        Tap,
        /** Used up. */
        None,
    }

    /** The down time of the press being followed, and whether it goes back on its release. */
    private var press = -1L
    private var onRelease = false

    /** One event: [front] says whether Tandem is the app in front, so a hold means nothing. */
    fun event(down: Boolean, repeat: Int, canceled: Boolean, downTime: Long, front: Boolean): Act {
        if (down) {
            if (repeat > 0) return if (press == downTime && !onRelease) Act.AsB else Act.None
            press = downTime
            onRelease = !front
            return if (onRelease) Act.None else Act.AsB
        }
        // A release whose press went elsewhere (what it closed was another window) isn't a press here.
        if (press != downTime) return Act.None
        press = -1L
        return if (!onRelease) Act.AsB else if (canceled) Act.None else Act.Tap
    }
}
