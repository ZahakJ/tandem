package io.github.zahakj.tandem.data

/** Which language a scraped text comes in, from the user's choice down to English. */
object ScrapeLanguages {
    const val FALLBACK = "en"

    /**
     * The languages to try, best first: the one the user picked, else the device's (when [LANGUAGES] has it), then
     * English. Each appears once, so an English pick or device never asks for English twice.
     */
    fun chain(chosen: String, device: String): List<String> =
        listOfNotNull(chosen.takeIf { it.isNotBlank() }, device.takeIf { it in LANGUAGES }, FALLBACK).distinct()

    /** The text of the first language in [langs] that has one. A language outside the chain is never used. */
    fun <T> pick(items: List<T>, langs: List<String>, langOf: (T) -> String, textOf: (T) -> String?): String? =
        langs.firstNotNullOfOrNull { l -> items.firstOrNull { langOf(it) == l }?.let(textOf)?.trim()?.takeIf(String::isNotEmpty) }
}
