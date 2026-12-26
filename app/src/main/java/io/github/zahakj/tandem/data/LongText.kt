package io.github.zahakj.tandem.data

import java.util.regex.Matcher

/**
 * Every match of this pattern in [text], in order, for text of any length. Kotlin's findAll makes a new matcher for
 * each match, and Android copies the whole text into each: thousands of matches in megabytes take minutes. This is one
 * matcher going through. Read what is needed of it in [found]; it moves on afterwards.
 */
inline fun Regex.eachIn(text: CharSequence, found: (Matcher) -> Unit) {
    val m = toPattern().matcher(text)
    while (m.find()) found(m)
}
