package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.ui.theme.CreamCardBorder
import com.example.ui.theme.CreamCardSurface
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ForestBadgeDark
import com.example.ui.theme.GoogleBlueEnd
import com.example.ui.theme.GoogleBlueStart
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun AuthScreen(
    onSignedIn: () -> Unit,
    onBrowseAsGuest: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isBusy by remember { mutableStateOf(false) }
    var isCheckingAutoSignIn by remember { mutableStateOf(true) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        autoSignInJob = attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingAutoSignIn = false
                onSignedIn()
            },
            onUnauthenticated = {
                isCheckingAutoSignIn = false
            },
            scope = scope,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        AuthScenicBackdrop(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Hero Branding Section
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HeroLogoWithLaurel(logoSize = 112.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        shadow = Shadow(
                            color = EmeraldDeep.copy(alpha = 0.7f),
                            offset = Offset(0f, 3f),
                            blurRadius = 8f,
                        ),
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                HeroGoldSubtitle("একসাথে সঞ্চয়, সবার জন্য নিরাপদ ভবিষ্যৎ")
            }

            // Overlapping Floating Badge + Off-White Rounded Auth Card
            Box(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 28.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = CreamCardSurface,
                    border = BorderStroke(1.5.dp, CreamCardBorder),
                    shadowElevation = 18.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 42.dp, bottom = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "আপনার Google অ্যাকাউন্ট দিয়ে\nপ্রবেশ করুন",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldDark,
                            textAlign = TextAlign.Center,
                        )

                        Text(
                            text = "আপনার Google অ্যাকাউন্ট ব্যবহার করে সহজেই সমিতির অ্যাপে প্রবেশ করুন।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        AnimatedVisibility(visible = errorMessage != null) {
                            errorMessage?.let { ErrorBanner(it) }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        GoogleContinuePillButton(
                            isLoading = isBusy || isCheckingAutoSignIn,
                            loadingText = if (isCheckingAutoSignIn) "অ্যাকাউন্ট যাচাই হচ্ছে..." else "লগইন হচ্ছে...",
                            enabled = !isBusy,
                            onClick = {
                                autoSignInJob?.cancel()
                                autoSignInJob = null
                                isCheckingAutoSignIn = false
                                isBusy = true
                                errorMessage = null
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isBusy = false
                                        onSignedIn()
                                    },
                                    onAuthError = { msg ->
                                        isBusy = false
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isBusy = false
                                    },
                                )
                            },
                        )

                        GuestBrowsePillButton(
                            enabled = !isBusy,
                            onClick = onBrowseAsGuest,
                        )
                    }
                }

                // Floating circular green group badge overlapping top center of the card
                Surface(
                    modifier = Modifier.size(60.dp),
                    shape = CircleShape,
                    color = ForestBadgeDark,
                    border = BorderStroke(3.dp, Color.White),
                    shadowElevation = 10.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Groups,
                            contentDescription = "সদস্য লগইন",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            UnityBottomFooter()
        }
    }
}

@Composable
private fun GoogleContinuePillButton(
    isLoading: Boolean,
    loadingText: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("google_sign_in_button"),
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
        shadowElevation = 6.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(GoogleBlueStart, GoogleBlueEnd),
                    )
                )
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                    )
                    Text(
                        text = loadingText,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GoogleLogoGlyph()
                    Spacer(modifier = Modifier.width(10.dp))
                    VerticalDivider(
                        modifier = Modifier.height(26.dp),
                        thickness = 1.dp,
                        color = Color.White.copy(alpha = 0.4f),
                    )
                    Text(
                        text = "Google দিয়ে চালিয়ে যান",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GuestBrowsePillButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("guest_preview_button"),
        shape = CircleShape,
        color = CreamCardSurface,
        border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.7f)),
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Visibility,
                contentDescription = null,
                tint = EmeraldDark,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            VerticalDivider(
                modifier = Modifier.height(24.dp),
                thickness = 1.dp,
                color = EmeraldPrimary.copy(alpha = 0.45f),
            )
            Text(
                text = "অ্যাকাউন্ট ছাড়া দেখুন",
                style = MaterialTheme.typography.titleSmall,
                color = EmeraldDark,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = EmeraldDark,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(12.dp),
        )
    }
}

private fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
): Job? {
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return null
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return null
    }
    if (clientId.isBlank()) {
        onUnauthenticated()
        return null
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return scope.launch {
        try {
            val hostContext = context.findActivity() ?: context
            val cred = credentialManager.getCredential(hostContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

private fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit,
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In কনফিগারেশন পাওয়া যায়নি (default_web_client_id)।")
        return
    }
    if (clientId.isBlank()) {
        onAuthError("Google Sign-In Web Client ID খালি রয়েছে।")
        return
    }

    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("লগইন স্ক্রিন পাওয়া যায়নি। আবার চেষ্টা করুন।")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("সঠিক Google অ্যাকাউন্ট তথ্য পাওয়া যায়নি।")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credential available: ${e.message}", e)
            onAuthError("এই ফোনে কোনো Google (Gmail) অ্যাকাউন্ট লগইন করা নেই। অনুগ্রহ করে ফোনের Settings থেকে একটি Google অ্যাকাউন্ট যোগ করুন।")
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Google Sign-In failed: ${e.type} - ${e.message}", e)
            onAuthError(friendlyGoogleAuthError(e))
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(friendlyGoogleAuthError(e))
        }
    }
}

private fun friendlyGoogleAuthError(e: Exception): String {
    if (e is GetCredentialProviderConfigurationException) {
        return "এই ফোনে Google Play Services বা Credential Manager আপডেট করা নেই।"
    }
    if (e is FirebaseAuthException) {
        return when (e.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Firebase Console → Authentication → Sign-in method থেকে Google চালু করা নেই।"
            "ERROR_USER_DISABLED" ->
                "এই Google অ্যাকাউন্টটি সাময়িকভাবে নিষ্ক্রিয় করা হয়েছে।"
            "ERROR_INVALID_CREDENTIAL" ->
                "Google টোকেন যাচাই করা যায়নি (SHA-1 বা Web Client ID মিলছে না)।"
            else -> e.localizedMessage ?: "Firebase লগইন ত্রুটি (${e.errorCode})।"
        }
    }
    val raw = e.message.orEmpty()
    return when {
        raw.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            raw.contains("10:", ignoreCase = true) ||
            raw.contains("28444", ignoreCase = true) ->
            "Google Sign-In-এ SHA-1 ফিঙ্গারপ্রিন্ট মিলছে না। GitHub Secret GOOGLE_SERVICES_JSON আপডেট করে পুনরায় Debug APK তৈরি করুন।"

        raw.contains("NETWORK", ignoreCase = true) ||
            raw.contains("7:", ignoreCase = true) ->
            "ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"

        else -> raw.ifBlank { "Google লগইন ব্যর্থ হয়েছে। আবার চেষ্টা করুন।" }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
