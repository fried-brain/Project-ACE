package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.example.ace.core.authStateFlow
import com.example.ace.core.configureAppCheck
import com.example.ace.scheduler.AceScheduler
import com.example.ace.ui.screens.AceAppShell
import com.example.ace.ui.screens.AuthScreen
import com.example.ui.theme.ProjectAceTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        AceScheduler.ensureNotificationChannel(this)
        enableEdgeToEdge()

        setContent {
            ProjectAceTheme {
                val user by Firebase.auth.authStateFlow()
                    .collectAsState(initial = Firebase.auth.currentUser)

                var notifPrompted by remember { mutableStateOf(false) }
                val notifLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                LaunchedEffect(user?.uid) {
                    if (user != null && !notifPrompted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifPrompted = true
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                val currentUser = user
                if (currentUser == null) {
                    AuthScreen(onAuthenticated = {})
                } else {
                    key(currentUser.uid) {
                        AceAppShell(currentUserId = currentUser.uid)
                    }
                }
            }
        }
    }
}
