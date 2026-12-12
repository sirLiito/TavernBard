package com.example.musicswitcher.spotify

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.core.content.edit
import com.example.musicswitcher.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Spotify login using the Authorization Code flow with PKCE (no client secret needed).
 *
 * 1. startLogin() opens Spotify's login page in the browser.
 * 2. Spotify redirects to musicswitcher://callback?code=..., which opens MainActivity.
 * 3. handleRedirect() swaps the code for an access token and a refresh token.
 * 4. accessToken() hands out a valid token, refreshing it when it is about to expire.
 *
 * Tokens are kept in the app's private SharedPreferences, which is fine for a personal app.
 */
class SpotifyAuth(private val context: Context) {
    private val prefs = context.getSharedPreferences("spotify_auth", Context.MODE_PRIVATE)
    private val http = OkHttpClient()

    private val _loggedIn = MutableStateFlow(prefs.getString("refresh", null) != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    fun startLogin() {
        val verifier = randomString()
        val state = randomString()
        prefs.edit {
            putString("verifier", verifier)
            putString("state", state)
        }
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        val uri = Uri.Builder()
            .scheme("https").authority("accounts.spotify.com").path("authorize")
            .appendQueryParameter("client_id", Config.SPOTIFY_CLIENT_ID)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", Config.REDIRECT_URI)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("state", state)
            .appendQueryParameter("scope", "user-modify-playback-state user-read-playback-state")
            .build()
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Finishes the login. Returns an error message, or null on success. */
    suspend fun handleRedirect(uri: Uri): String? {
        uri.getQueryParameter("error")?.let { return "Spotify login failed: $it" }
        val code = uri.getQueryParameter("code") ?: return "Spotify login failed: no code received"
        if (uri.getQueryParameter("state") != prefs.getString("state", null)) return "Spotify login failed: state mismatch"
        val verifier = prefs.getString("verifier", null) ?: return "Login session expired, please try again"
        return tokenRequest(
            FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", Config.REDIRECT_URI)
                .add("client_id", Config.SPOTIFY_CLIENT_ID)
                .add("code_verifier", verifier)
                .build()
        )
    }

    fun logout() {
        prefs.edit { clear() }
        _loggedIn.value = false
    }

    /** A valid access token (refreshed if needed), or null if not logged in / refresh failed. */
    suspend fun accessToken(forceRefresh: Boolean = false): String? {
        val access = prefs.getString("access", null)
        val expires = prefs.getLong("expires", 0)
        if (!forceRefresh && access != null && System.currentTimeMillis() < expires - 60_000) return access
        val refresh = prefs.getString("refresh", null) ?: return null
        val error = tokenRequest(
            FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refresh)
                .add("client_id", Config.SPOTIFY_CLIENT_ID)
                .build()
        )
        return if (error == null) prefs.getString("access", null) else null
    }

    /** Talks to Spotify's token endpoint. Returns an error message, or null on success. */
    private suspend fun tokenRequest(form: RequestBody): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("https://accounts.spotify.com/api/token").post(form).build()
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    // The refresh token was revoked or expired: force a fresh login.
                    if (response.code == 400 && text.contains("invalid_grant")) logout()
                    return@withContext "Spotify login failed (${response.code})"
                }
                val json = JSONObject(text)
                prefs.edit {
                    putString("access", json.getString("access_token"))
                    putLong("expires", System.currentTimeMillis() + json.getLong("expires_in") * 1000)
                    if (json.has("refresh_token")) putString("refresh", json.getString("refresh_token"))
                }
                _loggedIn.value = true
                null
            }
        } catch (e: Exception) {
            "No connection to Spotify: ${e.localizedMessage}"
        }
    }

    private fun randomString(): String = b64(ByteArray(64).also { SecureRandom().nextBytes(it) })
    private fun b64(bytes: ByteArray) =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}
