package com.example.musicswitcher.spotify

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

sealed interface PlayResult {
    data object Ok : PlayResult
    /** The music started, but Spotify refused the shuffle change, so shuffle may be wrong. */
    data class OkShuffleFailed(val detail: String) : PlayResult
    data object NotLoggedIn : PlayResult
    data object NoDevice : PlayResult
    data object PremiumRequired : PlayResult
    data class Error(val message: String) : PlayResult
}

/** Turns a pasted Spotify link or URI into a context URI like "spotify:playlist:ID". */
object SpotifyLinks {
    private val uri = Regex("""spotify:(playlist|album|artist):([A-Za-z0-9]+)""")
    private val web = Regex("""open\.spotify\.com/(?:intl-[a-z]+/)?(playlist|album|artist)/([A-Za-z0-9]+)""")

    fun toContextUri(input: String): String? {
        val match = uri.find(input) ?: web.find(input) ?: return null
        return "spotify:${match.groupValues[1]}:${match.groupValues[2]}"
    }
}

/** Starts playback of a playlist/album/artist on the user's Spotify account (requires Premium). */
class SpotifyPlayer(private val auth: SpotifyAuth) {
    private val http = OkHttpClient()

    private data class Reply(val code: Int, val body: String)
    private data class Attempt(val shuffle: Reply, val play: Reply)

    private val _nowPlaying = MutableStateFlow<String?>(null)

    /** Context URI of the last playlist this app started successfully. Kept in memory only. */
    val nowPlaying: StateFlow<String?> = _nowPlaying.asStateFlow()

    suspend fun play(contextUri: String, shuffle: Boolean): PlayResult = withContext(Dispatchers.IO) {
        try {
            var token = auth.accessToken() ?: return@withContext PlayResult.NotLoggedIn
            var attempt = start(token, contextUri, shuffle, null)
            if (attempt.play.code == 401) { // token rejected: refresh once and retry
                token = auth.accessToken(forceRefresh = true) ?: return@withContext PlayResult.NotLoggedIn
                attempt = start(token, contextUri, shuffle, null)
            }
            if (attempt.play.code == 404) { // no active device: try the first device Spotify knows about
                val device = firstDeviceId(token)
                if (device != null) attempt = start(token, contextUri, shuffle, device)
            }
            val code = attempt.play.code
            val result = when {
                code in 200..299 ->
                    if (attempt.shuffle.code in 200..299) PlayResult.Ok
                    else PlayResult.OkShuffleFailed("${attempt.shuffle.code} ${errorMessage(attempt.shuffle.body)}".trim())
                code == 401 -> PlayResult.NotLoggedIn
                code == 403 && attempt.play.body.contains("PREMIUM_REQUIRED") -> PlayResult.PremiumRequired
                code == 404 -> PlayResult.NoDevice
                code == 429 -> PlayResult.Error("Spotify says too many requests. Wait a moment and try again.")
                else -> PlayResult.Error("Spotify error $code ${errorMessage(attempt.play.body)}".trim())
            }
            // Only remember successful starts.
            if (result is PlayResult.Ok || result is PlayResult.OkShuffleFailed) _nowPlaying.value = contextUri
            result
        } catch (e: IOException) {
            PlayResult.Error("No connection to Spotify")
        }
    }

    /**
     * Sets shuffle on or off, then starts the playlist. Shuffle is a global player setting in Spotify,
     * so it is always set explicitly; otherwise an option without shuffle would inherit the previous one's.
     * The calls run one after the other, because Spotify does not guarantee the order of simultaneous calls.
     */
    private fun start(token: String, contextUri: String, shuffle: Boolean, deviceId: String?): Attempt {
        val shuffleReply = put(token, "shuffle", mapOf("state" to shuffle.toString()), deviceId, null)
        // Bad token or no device: there is no point in trying to play.
        if (shuffleReply.code == 401 || shuffleReply.code == 404) return Attempt(shuffleReply, shuffleReply)

        Thread.sleep(250) // give Spotify a moment to apply the shuffle change

        val body = JSONObject().put("context_uri", contextUri)
        // Without shuffle, always begin with the first track. Spotify only accepts an offset for
        // playlists and albums, and with shuffle on we let Spotify choose where to start.
        val supportsOffset = contextUri.startsWith("spotify:playlist:") || contextUri.startsWith("spotify:album:")
        if (!shuffle && supportsOffset) body.put("offset", JSONObject().put("position", 0))

        return Attempt(shuffleReply, put(token, "play", emptyMap(), deviceId, body.toString()))
    }

    private fun put(token: String, action: String, params: Map<String, String>, deviceId: String?, json: String?): Reply {
        val url = "https://api.spotify.com/v1/me/player/$action".toHttpUrl().newBuilder().apply {
            params.forEach { (key, value) -> addQueryParameter(key, value) }
            if (deviceId != null) addQueryParameter("device_id", deviceId)
        }.build()
        val request = Request.Builder().url(url)
            .header("Authorization", "Bearer $token")
            .put((json ?: "").toRequestBody("application/json".toMediaType()))
            .build()
        return http.newCall(request).execute().use { Reply(it.code, it.body?.string().orEmpty()) }
    }

    /** Spotify's error text, e.g. "Player command failed: Restriction violated". */
    private fun errorMessage(body: String): String =
        runCatching { JSONObject(body).getJSONObject("error").getString("message") }.getOrDefault("")

    private fun firstDeviceId(token: String): String? {
        val request = Request.Builder().url("https://api.spotify.com/v1/me/player/devices")
            .header("Authorization", "Bearer $token").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val devices = JSONObject(response.body?.string().orEmpty()).optJSONArray("devices") ?: return null
            for (i in 0 until devices.length()) {
                val d = devices.getJSONObject(i)
                if (!d.optBoolean("is_restricted") && !d.isNull("id")) return d.getString("id")
            }
            return null
        }
    }
}