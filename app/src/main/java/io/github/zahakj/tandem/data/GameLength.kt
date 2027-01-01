package io.github.zahakj.tandem.data

/**
 * How long a game takes, or how long is left of it, as a choice ("what can I finish this weekend?"): the steps of
 * search's Length and Time left filters and of a smart folder's rule. A choice is a string, like [SmartRule]'s others:
 * a step's name, [UNKNOWN], or "under:5" for hours typed. The times themselves are [HowFar]'s. Pure: no Android.
 */
object GameLength {
    const val EVENING = "evening"
    const val WEEKEND = "weekend"
    const val WEEKS = "weeks"
    const val LONG = "long"
    /** No time is known. */
    const val UNKNOWN = "unknown"
    private const val UNDER = "under:"

    /** Up to how many hours each step goes; [LONG] is all above the last. */
    val HOURS = mapOf(EVENING to 3, WEEKEND to 10, WEEKS to 30)
    val STEPS = listOf(EVENING, WEEKEND, WEEKS, LONG, UNKNOWN)

    fun under(hours: Int) = "$UNDER$hours"

    /** The most hours [choice] lets in; null for the others. */
    fun hours(choice: String): Int? = HOURS[choice] ?: choice.takeIf { it.startsWith(UNDER) }?.removePrefix(UNDER)?.toIntOrNull()?.takeIf { it > 0 }

    /** False for "" and for a choice of a newer version: neither filters. */
    fun set(choice: String): Boolean = choice == LONG || choice == UNKNOWN || hours(choice) != null

    /**
     * Whether a game of [seconds] (null: unknown) is one of [choice]. By whole hours, rounded as the words beside the game
     * are ([HowFar.about]): "About 3 hours" is never missing from "Up to 3 hours".
     */
    fun fits(choice: String, seconds: Long?): Boolean = when (choice) {
        UNKNOWN -> seconds == null
        LONG -> seconds != null && !within(seconds, HOURS.getValue(WEEKS))
        else -> seconds != null && hours(choice)?.let { within(seconds, it) } == true
    }

    private fun within(seconds: Long, hours: Int) = seconds < hours * 3600L + 1800

    /** For sorting by progress, the highest first: the game nearest its end, then the finished ones, then those nothing is known of. */
    fun nearness(progress: Float?): Float = if (progress == null) -1f else if (progress >= 1f) 0f else 1f + progress

    private val SHORT = setOf(
        "short", "court", "courte", "courts", "courtes", "corto", "corta", "cortos", "cortas", "curto", "curta", "curtos", "curtas",
        "短い", "短", "قصيرة", "قصير",
    )
    private val LONGS = setOf(
        "long", "longue", "longs", "longues", "largo", "larga", "largos", "largas", "longo", "longa", "longos", "longas",
        "長い", "长", "طويلة", "طويل",
    )
    private const val BEFORE = "under|less than|up to|within|moins de|jusqu a|menos de|hasta|ate|اقل من|حتى|少于|不到|不超过"
    private const val UNITS = "hours|hour|hrs|hr|h|heures|heure|horas|hora|時間|小时|小時|ساعات|ساعة|س"
    private const val AFTER = "以内|以下|未満|之内|or less|ou moins|o menos|ou menos"
    private val HOURS_TYPED = Regex("(?:(?:$BEFORE) ?)?([0-9٠-٩]{1,3}) ?(?:$UNITS)(?: ?(?:$AFTER))?")

    /**
     * What somebody who types [text] (as search prepares it: small letters, no accents or signs) asks for: "short",
     * "under 5 hours", "5h", in any of Tandem's languages. Only when that is all they typed; null for anything else.
     */
    fun typed(text: String): String? = when {
        text in SHORT -> EVENING
        text in LONGS -> LONG
        else -> HOURS_TYPED.matchEntire(text)?.groupValues?.get(1)?.map { it.digitToInt() }?.joinToString("")?.toIntOrNull()?.takeIf { it > 0 }?.let(::under)
    }
}
