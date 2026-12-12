package com.example.musicswitcher

object Config {
    /** From developer.spotify.com/dashboard. Not a secret: the PKCE login flow needs no client secret. */
    const val SPOTIFY_CLIENT_ID = "57049d03af42431ca2831c6585ea01e7"

    /** Must match the Redirect URI in the Spotify dashboard and the <data> tag in AndroidManifest.xml. */
    const val REDIRECT_SCHEME = "musicswitcher"
    const val REDIRECT_HOST = "callback"
    const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST"
}
