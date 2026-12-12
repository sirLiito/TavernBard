package com.example.musicswitcher

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.musicswitcher.ui.AppNav
import com.example.musicswitcher.ui.AppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start, so a rotation does not process the same login link twice.
        if (savedInstanceState == null) handleLoginRedirect(intent)
        setContent { AppTheme { AppNav() } }
    }

    // The activity is singleTask, so Spotify's redirect arrives here when the app is already running.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLoginRedirect(intent)
    }

    private fun handleLoginRedirect(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != Config.REDIRECT_SCHEME) return
        val auth = (application as MusicApp).spotifyAuth
        lifecycleScope.launch {
            val error = auth.handleRedirect(uri)
            Toast.makeText(this@MainActivity, error ?: "Spotify connected", Toast.LENGTH_SHORT).show()
        }
    }
}
