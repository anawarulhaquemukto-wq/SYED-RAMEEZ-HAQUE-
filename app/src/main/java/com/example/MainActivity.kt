package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppThemeMode
import com.example.core.ThemePreferencesRepository
import com.example.core.attemptAutoSignIn
import com.example.core.configureAppCheck
import com.example.core.ensureFreshFirebaseTokens
import com.example.core.idTokenFlow
import com.example.ui.StudyPulseMain
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.StudyPulseTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
    configureAppCheck(this, intent)

    enableEdgeToEdge()
    setContent {
      val themeRepo = remember(applicationContext) { ThemePreferencesRepository(applicationContext) }
      val themeMode by themeRepo.themeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.SYSTEM)
      val isDark = themeMode.isDarkTheme(isSystemInDarkTheme())
      val themeScope = rememberCoroutineScope()

      LaunchedEffect(isDark) {
        val barStyle =
          SystemBarStyle.auto(
            lightScrim = android.graphics.Color.TRANSPARENT,
            darkScrim = android.graphics.Color.TRANSPARENT,
          ) { isDark }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
      }

      StudyPulseTheme(darkTheme = isDark) {
        StudyPulseRoot(
          themeMode = themeMode,
          isDarkTheme = isDark,
          onToggleTheme = {
            val nextMode = if (isDark) AppThemeMode.LIGHT else AppThemeMode.DARK
            themeScope.launch { themeRepo.setThemeMode(nextMode) }
          },
          onSelectThemeMode = { mode ->
            themeScope.launch { themeRepo.setThemeMode(mode) }
          },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    configureAppCheck(this, intent)
  }
}

@Composable
fun StudyPulseRoot(
  themeMode: AppThemeMode,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onSelectThemeMode: (AppThemeMode) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val auth = remember { Firebase.auth }
  val currentUser by auth.idTokenFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

  LaunchedEffect(Unit) {
    if (auth.currentUser == null) {
      attemptAutoSignIn(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = {},
        onUnauthenticated = {},
        scope = scope,
      )
    }
  }

  LaunchedEffect(currentUser?.uid) {
    if (currentUser != null) {
      ensureFreshFirebaseTokens(forceRefresh = false)
    }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(
      isDarkTheme = isDarkTheme,
      onToggleTheme = onToggleTheme,
      onAuthSuccess = {},
    )
  } else {
    val uid = user.uid
    val defaultName = user.displayName?.takeIf { it.isNotBlank() } ?: "Scholar"
    key(uid) {
      StudyPulseMain(
        currentUserId = uid,
        defaultDisplayName = defaultName,
        themeMode = themeMode,
        isDarkTheme = isDarkTheme,
        onToggleTheme = onToggleTheme,
        onSelectThemeMode = onSelectThemeMode,
      )
    }
  }
}
