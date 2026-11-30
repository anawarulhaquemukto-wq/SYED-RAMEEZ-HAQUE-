package com.example.core

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"
private const val TOKEN_MIN_VALIDITY_MILLIS = 300_000L

data class FirebaseTokenSnapshot(
  val isSignedIn: Boolean = false,
  val uid: String? = null,
  val authTokenExpirationMillis: Long = 0L,
  val appCheckExpiresAtMillis: Long = 0L,
  val lastSyncedAtMillis: Long = 0L,
  val signInProvider: String? = null,
)

private val _firebaseTokenSnapshot = MutableStateFlow(FirebaseTokenSnapshot())
val firebaseTokenSnapshot: StateFlow<FirebaseTokenSnapshot> = _firebaseTokenSnapshot.asStateFlow()

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
  addAuthStateListener(listener)
  awaitClose { removeAuthStateListener(listener) }
}

/**
 * Emits updates on both Firebase Auth sign-in/out changes and automatic ID token rotations.
 */
fun FirebaseAuth.idTokenFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.IdTokenListener { auth -> trySend(auth.currentUser) }
  addIdTokenListener(listener)
  awaitClose { removeIdTokenListener(listener) }
}

private fun normalizeEpochMillis(rawTimestamp: Long): Long {
  if (rawTimestamp <= 0L) return 0L
  return if (rawTimestamp > 1_000_000_000_000L) rawTimestamp else rawTimestamp * 1000L
}

/**
 * Verifies and proactively refreshes the Firebase Auth ID token if it is expired or within
 * [minValidityMillis] of expiring. Never logs raw token strings.
 */
suspend fun ensureFreshIdToken(
  forceRefresh: Boolean = false,
  minValidityMillis: Long = TOKEN_MIN_VALIDITY_MILLIS,
): Result<String> {
  val user = Firebase.auth.currentUser
    ?: return Result.failure(IllegalStateException("No authenticated Firebase user."))
  return try {
    val now = System.currentTimeMillis()
    val cached = user.getIdToken(forceRefresh).await()
    val cachedToken = cached.token.orEmpty()
    val cachedExpMs = normalizeEpochMillis(cached.expirationTimestamp)
    val needsForcedRotation =
      !forceRefresh && (cachedToken.isBlank() || (cachedExpMs in 1L..(now + minValidityMillis)))

    val finalResult =
      if (needsForcedRotation) {
        user.getIdToken(true).await()
      } else {
        cached
      }
    val finalToken = finalResult.token.orEmpty()
    if (finalToken.isBlank()) {
      return Result.failure(IllegalStateException("Firebase Auth returned an empty ID token."))
    }
    val finalExpMs = normalizeEpochMillis(finalResult.expirationTimestamp)
    _firebaseTokenSnapshot.value =
      _firebaseTokenSnapshot.value.copy(
        isSignedIn = true,
        uid = user.uid,
        authTokenExpirationMillis = finalExpMs,
        lastSyncedAtMillis = System.currentTimeMillis(),
        signInProvider = finalResult.signInProvider,
      )
    Result.success(finalToken)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Log.w(AUTH_TAG, "Failed to verify/refresh Firebase Auth ID token: ${e.localizedMessage}")
    Result.failure(e)
  }
}

/**
 * Synchronizes both Firebase Auth ID token and Firebase App Check token freshness for reliable
 * Firestore and Firebase AI Logic calls.
 */
suspend fun ensureFreshFirebaseTokens(forceRefresh: Boolean = false): FirebaseTokenSnapshot {
  val user = Firebase.auth.currentUser
  if (user == null) {
    val empty = FirebaseTokenSnapshot()
    _firebaseTokenSnapshot.value = empty
    return empty
  }
  ensureFreshIdToken(forceRefresh = forceRefresh)
  ensureFreshAppCheckToken(forceRefresh = forceRefresh)
  val appCheckStatus = appCheckTokenStatus.value
  val updated =
    _firebaseTokenSnapshot.value.copy(
      isSignedIn = true,
      uid = user.uid,
      appCheckExpiresAtMillis = appCheckStatus.expiresAtMillis,
      lastSyncedAtMillis = System.currentTimeMillis(),
    )
  _firebaseTokenSnapshot.value = updated
  return updated
}

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  if (Firebase.auth.currentUser != null) {
    scope.launch { ensureFreshFirebaseTokens(forceRefresh = false) }
    onAuthSuccess()
    return
  }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onUnauthenticated()
      return
    }
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(context, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        if (token.isBlank()) {
          onUnauthenticated()
          return@launch
        }
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        ensureFreshFirebaseTokens(forceRefresh = false)
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (e: NoCredentialException) {
      Log.d(AUTH_TAG, "No saved Google credentials for auto sign-in: ${e.message}")
      onUnauthenticated()
    } catch (e: GetCredentialException) {
      Log.w(AUTH_TAG, "Credential Manager auto sign-in skipped: ${e.message}")
      onUnauthenticated()
    } catch (_: Exception) {
      onUnauthenticated()
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
      return
    }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    try {
      val activity = context as? Activity
      val cred =
        if (activity != null) {
          credentialManager.getCredential(activity, request).credential
        } else {
          credentialManager.getCredential(context, request).credential
        }
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        if (token.isBlank()) {
          onAuthError("Google Sign-In returned an empty identity token. Please try again.")
          return@launch
        }
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        ensureFreshFirebaseTokens(forceRefresh = false)
        onAuthSuccess()
      } else {
        onAuthError("Unexpected credential type returned by Google Sign-In.")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: NoCredentialException) {
      Log.w(AUTH_TAG, "No Google account available on device: ${e.message}", e)
      onAuthError("No Google account found on this device. Add a Google account in Settings and try again.")
    } catch (e: GetCredentialException) {
      Log.e(AUTH_TAG, "Google Sign-In credential error", e)
      onAuthError(e.errorMessage?.toString() ?: e.localizedMessage ?: "Google Sign-In failed.")
    } catch (e: Exception) {
      Log.e(AUTH_TAG, "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Sign in failed")
    }
  }
}

fun signOut(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        _firebaseTokenSnapshot.value = FirebaseTokenSnapshot()
        onSignOutComplete()
      }
    }
  }
}

@Composable
fun GoogleSignInButton(
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  var isLoading by remember { mutableStateOf(false) }

  Button(
    onClick = {
      isLoading = true
      onGoogleSignInClicked(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = {
          isLoading = false
          onAuthSuccess()
        },
        onAuthError = { msg ->
          isLoading = false
          onAuthError(msg)
        },
        scope = scope,
        onAuthCancelled = { isLoading = false },
      )
    },
    enabled = !isLoading,
    modifier = modifier.fillMaxWidth().height(54.dp).testTag("google_sign_in_button"),
    shape = MaterialTheme.shapes.medium,
    colors =
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        modifier = Modifier.size(22.dp),
        color = MaterialTheme.colorScheme.onPrimary,
        strokeWidth = 2.5.dp,
      )
    } else {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.Login,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = stringResource(R.string.sign_in_with_google),
        style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}
