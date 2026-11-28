package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val DEFAULT_MIN_VALIDITY_MILLIS = 300_000L

data class AppCheckTokenStatus(
  val isConfigured: Boolean = false,
  val isAutoRefreshEnabled: Boolean = true,
  val hasValidToken: Boolean = false,
  val expiresAtMillis: Long = 0L,
  val lastRefreshedAtMillis: Long = 0L,
  val lastError: String? = null,
)

private object AppCheckStateHolder {
  val lock = Any()
  @Volatile var providerInstalled: Boolean = false
  @Volatile var listenerRegistered: Boolean = false
  val _status = MutableStateFlow(AppCheckTokenStatus())
}

val appCheckTokenStatus: StateFlow<AppCheckTokenStatus> = AppCheckStateHolder._status.asStateFlow()

fun configureAppCheck(context: Context, intent: Intent?) {
  try {
    val appContext = context.applicationContext ?: context
    if (FirebaseApp.getApps(appContext).isEmpty()) {
      FirebaseApp.initializeApp(appContext)
    }

    val appCheck = FirebaseAppCheck.getInstance()
    appCheck.setTokenAutoRefreshEnabled(true)

    var secretRotated = false
    synchronized(AppCheckStateHolder.lock) {
      if (BuildConfig.DEBUG) {
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
        if (!debugToken.isNullOrEmpty()) {
          val persistenceKey = FirebaseApp.getInstance().persistenceKey
          val prefs =
            appContext.getSharedPreferences(
              "$DEBUG_STORE_PREFIX$persistenceKey",
              Context.MODE_PRIVATE,
            )
          val previousToken = prefs.getString(DEBUG_SECRET_KEY, null)
          if (previousToken != debugToken) {
            prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()
            secretRotated = previousToken != null
            Log.d(TAG, "App Check debug secret configured successfully.")
          }
        } else if (!AppCheckStateHolder.providerInstalled) {
          Log.w(TAG, "No debug token found in Intent extra.")
        }

        if (!AppCheckStateHolder.providerInstalled) {
          appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
          AppCheckStateHolder.providerInstalled = true
          Log.d(TAG, "DebugAppCheckProviderFactory installed with auto-refresh enabled.")
        }
      } else if (!AppCheckStateHolder.providerInstalled) {
        val resId =
          appContext.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", appContext.packageName)
        if (resId != 0) {
          val siteKey = appContext.getString(resId)
          if (siteKey.isNotBlank()) {
            appCheck.installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
            AppCheckStateHolder.providerInstalled = true
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed with auto-refresh enabled.")
          } else {
            Log.e(TAG, "recaptcha_site_key resource string is blank.")
          }
        } else {
          Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        }
      }

      if (!AppCheckStateHolder.listenerRegistered) {
        appCheck.addAppCheckListener { token ->
          val now = System.currentTimeMillis()
          val expiresAt = token.expireTimeMillis
          AppCheckStateHolder._status.value =
            AppCheckStateHolder._status.value.copy(
              isConfigured = AppCheckStateHolder.providerInstalled,
              isAutoRefreshEnabled = true,
              hasValidToken = token.token.isNotBlank() && expiresAt > now,
              expiresAtMillis = expiresAt,
              lastRefreshedAtMillis = now,
              lastError = null,
            )
          Log.d(TAG, "App Check token updated (expiresAt=$expiresAt).")
        }
        AppCheckStateHolder.listenerRegistered = true
      }

      AppCheckStateHolder._status.value =
        AppCheckStateHolder._status.value.copy(
          isConfigured = AppCheckStateHolder.providerInstalled,
          isAutoRefreshEnabled = true,
        )
    }

    if (secretRotated) {
      // Immediately request a fresh App Check token when a new debug token arrives on onNewIntent
      appCheck.getAppCheckToken(true)
    }
  } catch (e: Exception) {
    Log.e(TAG, "Failed to initialize Firebase App Check", e)
    AppCheckStateHolder._status.value =
      AppCheckStateHolder._status.value.copy(
        lastError = e.localizedMessage ?: "App Check initialization failed",
      )
  }
}

/**
 * Ensures a fresh Firebase App Check token is available, forcing rotation when the current
 * token is missing, expired, or within [minValidityMillis] of expiration.
 */
suspend fun ensureFreshAppCheckToken(
  forceRefresh: Boolean = false,
  minValidityMillis: Long = DEFAULT_MIN_VALIDITY_MILLIS,
): Result<String> {
  return try {
    val appCheck = FirebaseAppCheck.getInstance()
    val now = System.currentTimeMillis()
    val currentResult = appCheck.getAppCheckToken(forceRefresh).await()
    val needsRotation =
      !forceRefresh &&
        (currentResult.token.isBlank() ||
          currentResult.expireTimeMillis - now <= minValidityMillis)
    val finalResult =
      if (needsRotation) {
        appCheck.getAppCheckToken(true).await()
      } else {
        currentResult
      }
    val syncedAt = System.currentTimeMillis()
    AppCheckStateHolder._status.value =
      AppCheckStateHolder._status.value.copy(
        isConfigured = true,
        isAutoRefreshEnabled = true,
        hasValidToken = finalResult.token.isNotBlank(),
        expiresAtMillis = finalResult.expireTimeMillis,
        lastRefreshedAtMillis = syncedAt,
        lastError = null,
      )
    Result.success(finalResult.token)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Log.w(TAG, "Unable to refresh App Check token: ${e.localizedMessage}")
    AppCheckStateHolder._status.value =
      AppCheckStateHolder._status.value.copy(
        lastError = e.localizedMessage ?: "App Check token refresh failed",
      )
    Result.failure(e)
  }
}
