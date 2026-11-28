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

private fun isUsableAppCheckToken(token: String, expireTimeMillis: Long, nowMillis: Long): Boolean =
  token.isNotBlank() && expireTimeMillis > nowMillis

fun configureAppCheck(context: Context, intent: Intent?) {
  try {
    val appContext = context.applicationContext ?: context
    val firebaseApp =
      if (FirebaseApp.getApps(appContext).isEmpty()) {
        FirebaseApp.initializeApp(appContext) ?: FirebaseApp.getInstance()
      } else {
        FirebaseApp.getInstance()
      }

    val appCheck = FirebaseAppCheck.getInstance(firebaseApp)
    var shouldForceExchange = false

    synchronized(AppCheckStateHolder.lock) {
      if (BuildConfig.DEBUG) {
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
        var tokenUpdated = false
        if (!debugToken.isNullOrEmpty()) {
          val persistenceKey = firebaseApp.persistenceKey
          val prefs =
            appContext.getSharedPreferences(
              "$DEBUG_STORE_PREFIX$persistenceKey",
              Context.MODE_PRIVATE,
            )
          val previousToken = prefs.getString(DEBUG_SECRET_KEY, null)
          if (previousToken != debugToken) {
            // CRITICAL: synchronous commit() ensures DebugAppCheckProvider reads the exact token.
            prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()
            tokenUpdated = true
            Log.d(TAG, "App Check debug secret persisted synchronously.")
          }
        } else if (!AppCheckStateHolder.providerInstalled) {
          Log.w(TAG, "No FIREBASE_APPCHECK_DEBUG_TOKEN found in launch Intent extra.")
        }

        val wasAlreadyInstalled = AppCheckStateHolder.providerInstalled
        if (!wasAlreadyInstalled || tokenUpdated) {
          appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
          appCheck.setTokenAutoRefreshEnabled(true)
          AppCheckStateHolder.providerInstalled = true
          shouldForceExchange = wasAlreadyInstalled && tokenUpdated
          Log.d(TAG, "DebugAppCheckProviderFactory installed with auto-refresh enabled.")
        }
      } else if (!AppCheckStateHolder.providerInstalled) {
        val resId =
          appContext.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", appContext.packageName)
        if (resId != 0) {
          val siteKey = appContext.getString(resId).trim()
          if (siteKey.isNotBlank()) {
            appCheck.installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
            appCheck.setTokenAutoRefreshEnabled(true)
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
          val valid = isUsableAppCheckToken(token.token, expiresAt, now)
          AppCheckStateHolder._status.value =
            AppCheckStateHolder._status.value.copy(
              isConfigured = AppCheckStateHolder.providerInstalled,
              isAutoRefreshEnabled = true,
              hasValidToken = valid,
              expiresAtMillis = expiresAt,
              lastRefreshedAtMillis = now,
              lastError = if (valid) null else "App Check token is invalid or expired.",
            )
          if (valid) {
            Log.d(TAG, "App Check token refreshed (expiresAt=$expiresAt).")
          } else {
            Log.w(TAG, "App Check listener received unusable/expired token (expiresAt=$expiresAt).")
          }
        }
        AppCheckStateHolder.listenerRegistered = true
      }

      AppCheckStateHolder._status.value =
        AppCheckStateHolder._status.value.copy(
          isConfigured = AppCheckStateHolder.providerInstalled,
          isAutoRefreshEnabled = true,
        )
    }

    if (shouldForceExchange) {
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
 * Ensures a valid, non-expired Firebase App Check token is available. Rejects dummy/0-expiry
 * tokens returned by the SDK when backend attestation fails, forcing one refresh if needed.
 */
suspend fun ensureFreshAppCheckToken(
  forceRefresh: Boolean = false,
  minValidityMillis: Long = DEFAULT_MIN_VALIDITY_MILLIS,
): Result<String> {
  return try {
    val appCheck = FirebaseAppCheck.getInstance()
    val now = System.currentTimeMillis()
    val currentResult = appCheck.getAppCheckToken(forceRefresh).await()
    val currentUsable = isUsableAppCheckToken(currentResult.token, currentResult.expireTimeMillis, now)
    val needsRotation =
      !forceRefresh &&
        (!currentUsable || (currentResult.expireTimeMillis - now <= minValidityMillis))
    val finalResult =
      if (needsRotation) {
        appCheck.getAppCheckToken(true).await()
      } else {
        currentResult
      }
    val syncedAt = System.currentTimeMillis()
    val finalValid = isUsableAppCheckToken(finalResult.token, finalResult.expireTimeMillis, syncedAt)
    AppCheckStateHolder._status.value =
      AppCheckStateHolder._status.value.copy(
        isConfigured = AppCheckStateHolder.providerInstalled,
        isAutoRefreshEnabled = true,
        hasValidToken = finalValid,
        expiresAtMillis = finalResult.expireTimeMillis,
        lastRefreshedAtMillis = syncedAt,
        lastError =
          if (finalValid) null else "Firebase App Check token could not be verified by backend.",
      )
    if (!finalValid) {
      val msg =
        "Firebase App Check token is invalid. Verify your build is registered and launched with valid App Check credentials."
      Log.w(TAG, "App Check token exchange produced an invalid/expired token (expiresAt=${finalResult.expireTimeMillis}).")
      Result.failure(IllegalStateException(msg))
    } else {
      Result.success(finalResult.token)
    }
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Log.w(TAG, "Unable to refresh App Check token: ${e.localizedMessage}")
    AppCheckStateHolder._status.value =
      AppCheckStateHolder._status.value.copy(
        hasValidToken = false,
        lastError = e.localizedMessage ?: "App Check token refresh failed",
      )
    Result.failure(e)
  }
}
