package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.Calendar
import java.util.TimeZone

// ---------------------------------------------------------------------------------------------------------------
// IGDB (through Twitch)
// ---------------------------------------------------------------------------------------------------------------

/** What IGDB knows about a game. Picture fields are IGDB image ids. */
data class IgdbGame(
    val name: String,
    val summary: String?,
    val year: Int?,
    val genres: List<String>,
    val developer: String?,
    val publisher: String?,
    val rating: Float?,
    val players: String?,
    val cover: String?,
    val artworks: List<String>,
    val screenshots: List<String>,
    /** Its number at IGDB, by which its times are asked; 0 for none. */
    val id: Int = 0,
) {
    companion object {
        /**
         * The cover's size: "1080p" fits it in 1920 x 1080, so a tall cover comes about 810 x 1080, enough for the
         * 1024 px Tandem keeps (720p gave 540 x 720). Artworks and screenshots use 1080p too: 1920 wide, a screen's width.
         */
        const val COVER = "1080p"

        fun image(id: String, size: String) = "https://images.igdb.com/igdb/image/upload/t_$size/$id.jpg"
    }
}

/**
 * IGDB's API v4 with the user's own Twitch application (client id + secret, client-credentials sign-in). The access
 * token lives in memory only, for the run. IGDB allows 4 requests a second; the caller paces requests.
 */
class Igdb(private val clientId: String, private val secret: String) {
    companion object {
        /** The most IGDB gives in one answer. */
        const val MOST = 500

        internal fun timesBody(ids: List<Int>) = "fields game_id,hastily,normally,completely; where game_id = (${ids.joinToString(",")}); limit $MOST;"

        /** Its times by game: the story alone, with some extras, and everything, in seconds. */
        internal fun timesIn(a: JSONArray): Map<Int, TimeToBeat> = a.objects().mapNotNull { o ->
            val t = TimeToBeat(o.optInt("hastily").coerceAtLeast(0), o.optInt("normally").coerceAtLeast(0), o.optInt("completely").coerceAtLeast(0), ScrapeSource.Igdb.name)
            if (t.any && o.optInt("game_id") > 0) o.optInt("game_id") to t else null
        }.toMap()
    }

    @Volatile private var token: String? = null

    /** Gets an app access token from Twitch. Throws [SourceDown] when the id or secret is wrong. */
    fun signIn(): String {
        val body = "client_id=${Net.enc(clientId)}&client_secret=${Net.enc(secret)}&grant_type=client_credentials"
        return try {
            val o = JSONObject(Net.post("https://id.twitch.tv/oauth2/token", body, contentType = "application/x-www-form-urlencoded"))
            (o.optString("access_token").takeIf { it.isNotBlank() } ?: throw SourceDown(Tx.s(R.string.scrape_down_twitch_pass))).also { token = it }
        } catch (e: HttpError) {
            if (e.code in 400..403) throw SourceDown(Tx.s(R.string.scrape_down_twitch_keys)) else throw e
        } catch (e: JSONException) {
            throw IOException("Twitch sent something unexpected")
        }
    }

    private fun query(endpoint: String, body: String): JSONArray {
        var retried = false
        while (true) {
            val t = token ?: signIn()
            try {
                val headers = mapOf("Client-ID" to clientId, "Authorization" to "Bearer $t", "Accept" to "application/json")
                return JSONArray(Net.post("https://api.igdb.com/v4/$endpoint", body, headers, contentType = "text/plain"))
            } catch (e: HttpError) {
                when {
                    e.code == 401 && !retried -> { token = null; retried = true }
                    e.code == 429 && !retried -> { Thread.sleep(1200); retried = true }
                    e.code == 401 || e.code == 403 -> throw SourceDown(Tx.s(R.string.scrape_down_igdb_refused))
                    else -> throw e
                }
            } catch (e: JSONException) {
                throw IOException("IGDB sent something unexpected")
            }
        }
    }

    /** Each of IGDB's [platforms]' logo image id (only the platform ids are sent). */
    fun platformLogos(platforms: Collection<Int>): Map<Int, String> {
        if (platforms.isEmpty()) return emptyMap()
        val body = "fields id,platform_logo.image_id; where id = (${platforms.distinct().sorted().joinToString(",")}); limit 500;"
        return SystemArt.igdbLogos(query("platforms", body).toString())
    }

    private val named = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** IGDB's id for the platform called [name] ("Nintendo Switch 2"), asked once; null when it has none. */
    fun platformNamed(name: String): Int? = named[name] ?: runCatching {
        query("platforms", "fields id; where name = \"${name.replace("\"", "")}\"; limit 1;").objects().firstOrNull()?.optInt("id")?.takeIf { it > 0 }
    }.getOrNull()?.also { named[name] = it }

    /** The IGDB platforms to search [game] on: a Switch 2 game's own first, then its system's. */
    fun platformsFor(game: io.github.zahakj.tandem.Game): List<Int> =
        listOfNotNull(
            platformNamed("Nintendo Switch 2").takeIf {
                game.platform.id == io.github.zahakj.tandem.GameFinder.SWITCH2 || io.github.zahakj.tandem.NupFiles.isSwitch2(game)
            },
            ScrapeSystems.igdb(game.systemIds),
        ).distinct()

    /** [search] on [game]'s platforms by the first of [names] that is sure ([byNames]). */
    fun find(names: List<String>, game: Game): IgdbGame? =
        platformsFor(game).let { p -> byNames(names, { search(it, p) }) { n, g -> Match.similarity(g.name.orEmpty(), n) } }

    /** The same, a [hack] by its own names first. */
    internal fun find(names: List<String>, game: Game, hack: HackName?): IgdbGame? {
        val p = platformsFor(game)
        return if (hack == null) find(names, game) else hack.seek({ it.name }, { search(it, p) }) { find(names, game) }
    }

    /** The closest game to [title] on IGDB [platforms] (or any platform when empty), if it's close enough. */
    fun search(title: String, platforms: List<Int>): IgdbGame? {
        val clean = Library.cleanTitle(title).replace("\"", "").replace("\\", "").trim()
        if (clean.isEmpty()) return null
        val q = buildString {
            append("search \"").append(clean).append("\"; ")
            append("fields name,summary,first_release_date,total_rating,genres.name,")
            append("involved_companies.company.name,involved_companies.developer,involved_companies.publisher,")
            append("cover.image_id,artworks.image_id,screenshots.image_id,multiplayer_modes.offlinemax,game_modes.name; ")
            if (platforms.isNotEmpty()) append("where platforms = (${platforms.joinToString(",")}); ")
            append("limit 10;")
        }
        val hits = query("games", q).objects()
        // Equal names: the one listed first at IGDB, whatever order the answer came in.
        val best = hits.minWithOrNull(compareBy({ -Match.similarity(it.optString("name"), clean) }, { it.optInt("id", Int.MAX_VALUE) })) ?: return null
        if (Match.similarity(best.optString("name"), clean) < 0.75f) return null
        return parse(best)
    }

    /** How long the games [ids] take, those IGDB knows it of: one request for all of them (it answers for up to [MOST]). */
    fun times(ids: Collection<Int>): Map<Int, TimeToBeat> =
        ids.filter { it > 0 }.distinct().sorted().chunked(MOST).fold(emptyMap()) { all, some -> all + timesIn(query("game_time_to_beats", timesBody(some))) }

    private fun parse(j: JSONObject): IgdbGame {
        val companies = j.optJSONArray("involved_companies").objects()
        fun company(role: String) = companies.firstOrNull { it.optBoolean(role) }?.optJSONObject("company")?.optString("name")?.takeIf { it.isNotBlank() }
        val year = j.optLong("first_release_date", 0L).takeIf { it > 0 }?.let { s ->
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = s * 1000 }.get(Calendar.YEAR)
        }
        val maxOffline = j.optJSONArray("multiplayer_modes").objects().maxOfOrNull { it.optInt("offlinemax", 0) } ?: 0
        val modes = j.optJSONArray("game_modes").objects().map { it.optString("name") }
        val players = when {
            maxOffline > 1 -> "1-$maxOffline"
            modes == listOf("Single player") -> "1"
            else -> null
        }
        return IgdbGame(
            name = j.optString("name"),
            summary = j.optString("summary").takeIf { it.isNotBlank() },
            year = year,
            genres = j.optJSONArray("genres").objects().mapNotNull { it.optString("name").takeIf(String::isNotBlank) }.take(3),
            developer = company("developer"),
            publisher = company("publisher"),
            rating = j.optDouble("total_rating", -1.0).takeIf { it >= 0 }?.let { (it / 100.0).toFloat().coerceIn(0f, 1f) },
            players = players,
            cover = j.optJSONObject("cover")?.optString("image_id")?.takeIf { it.isNotBlank() },
            artworks = j.optJSONArray("artworks").objects().mapNotNull { it.optString("image_id").takeIf(String::isNotBlank) },
            screenshots = j.optJSONArray("screenshots").objects().mapNotNull { it.optString("image_id").takeIf(String::isNotBlank) },
            id = j.optInt("id"),
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------
// HowLongToBeat
// ---------------------------------------------------------------------------------------------------------------

data class HltbGame(val name: String, val time: TimeToBeat)

/**
 * HowLongToBeat has no official API. This uses the same search its website uses: ask for a short-lived search
 * token, then post the search with it. The site changes this now and then; when the usual address stops working
 * Tandem looks for the new one in the site's own scripts once, and otherwise gives up quietly for the run
 * ([SourceDown]) instead of failing the scrape.
 */
class Hltb {
    private val base = "https://howlongtobeat.com"
    @Volatile private var token: String? = null
    @Volatile private var initPath = "/api/search/site/init"
    @Volatile private var searchPath = "/api/search/site"
    private var discovered = false
    private val headers = mapOf("Referer" to "$base/", "Origin" to base, "Accept" to "application/json")

    private fun init(): String {
        val o = JSONObject(Net.text("$base$initPath?t=${System.currentTimeMillis()}", headers))
        return (o.optString("token").takeIf { it.isNotBlank() } ?: throw IOException("no token")).also { token = it }
    }

    /** Finds the search addresses in the site's scripts, for when they move. */
    private fun discover(): Boolean {
        if (discovered) return false
        discovered = true
        return runCatching {
            val html = Net.text("$base/", headers)
            val chunks = LinkedHashSet<String>().also { all -> Regex("""/_next/static/chunks/[A-Za-z0-9_\-./]+\.js""").eachIn(html) { all += it.group() } }.take(20)
            for (c in chunks) {
                val js = runCatching { Net.text(base + c, headers) }.getOrNull() ?: continue
                val m = Regex("""fetch\(`(/api/[A-Za-z0-9_/]+)/init\?t=""").find(js) ?: continue
                initPath = m.groupValues[1] + "/init"
                searchPath = m.groupValues[1]
                return@runCatching true
            }
            false
        }.getOrDefault(false)
    }

    private fun body(title: String): String = JSONObject().apply {
        put("searchType", "games")
        put("searchTerms", JSONArray(title.split(' ').filter { it.isNotBlank() }))
        put("searchPage", 1)
        put("size", 20)
        put("searchOptions", JSONObject().apply {
            put("games", JSONObject().apply {
                put("userId", 0); put("platform", ""); put("sortCategory", "popular"); put("rangeCategory", "main")
                put("rangeTime", JSONObject().apply { put("min", JSONObject.NULL); put("max", JSONObject.NULL) })
                put("gameplay", JSONObject().apply { put("perspective", ""); put("flow", ""); put("genre", ""); put("difficulty", "") })
                put("rangeYear", JSONObject().apply { put("min", ""); put("max", "") })
                put("modifier", "")
            })
            put("users", JSONObject().apply { put("sortCategory", "postcount") })
            put("lists", JSONObject().apply { put("sortCategory", "follows") })
            put("filter", ""); put("sort", 0); put("randomizer", 0)
        })
        put("useCache", true)
    }.toString()

    fun search(title: String): HltbGame? {
        val clean = Library.cleanTitle(title).replace(Regex("[^\\p{L}\\p{N}' ]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return null
        var attempt = 0
        while (true) {
            attempt++
            try {
                // Kept here: another game's answer may take it away meanwhile.
                val t = token ?: init()
                val res = JSONObject(Net.post(base + searchPath, body(clean), headers + ("x-auth-token" to t)))
                return pick(res.optJSONArray("data").objects(), clean)
            } catch (e: HttpError) {
                token = null
                when {
                    e.code == 429 -> throw SourceDown(Tx.s(R.string.scrape_down_hltb_slow))
                    attempt < 2 && e.code == 403 -> Unit
                    attempt < 3 && e.code == 404 && discover() -> Unit
                    else -> throw SourceDown(Tx.s(R.string.scrape_down_hltb_changed))
                }
            } catch (e: JSONException) {
                token = null
                if (attempt >= 2 || !discover()) throw SourceDown(Tx.s(R.string.scrape_down_hltb_changed))
            } catch (e: IOException) {
                if (attempt >= 2) throw e
                token = null
            }
        }
    }

    private fun pick(items: List<JSONObject>, title: String): HltbGame? {
        val best = items.maxByOrNull { o ->
            Match.similarity(o.optString("game_name"), title) + (if (o.optString("game_type") == "game") 0.05f else 0f) +
                (if (Match.key(o.optString("game_name")) == Match.key(title)) 0.1f else 0f)
        } ?: return null
        if (Match.similarity(best.optString("game_name"), title) < 0.75f) return null
        val t = TimeToBeat(best.optInt("comp_main"), best.optInt("comp_plus"), best.optInt("comp_100"))
        return if (t.any) HltbGame(best.optString("game_name"), t) else null
    }
}
