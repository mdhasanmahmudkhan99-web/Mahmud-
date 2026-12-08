package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.data.repository.SomitiRepository
import com.example.ui.GuestPreviewShell
import com.example.ui.SomitiShell
import com.example.ui.SomitiViewModel
import com.example.ui.theme.SomitiTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initError = ensureFirebaseInitialized()

        setContent {
            SomitiTheme {
                if (initError != null) {
                    StartupConfigErrorScreen(message = initError)
                } else {
                    AppContent()
                }
            }
        }
    }

    private fun ensureFirebaseInitialized(): String? {
        return try {
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                val initialized = FirebaseApp.initializeApp(applicationContext)
                if (initialized == null && FirebaseApp.getApps(applicationContext).isEmpty()) {
                    return "Firebase কনফিগারেশন (google-services.json) এই APK বিল্ডে পাওয়া যায়নি। দয়া করে GitHub-এ app/google-services.json ফাইলটি আছে কিনা যাচাই করে পুনরায় APK তৈরি করুন।"
                }
            }
            null
        } catch (t: Throwable) {
            "অ্যাপ চালু করতে Firebase ত্রুটি হয়েছে: ${t.localizedMessage ?: t.javaClass.simpleName}"
        }
    }
}

@Composable
fun AppContent() {
    val auth = remember {
        runCatching { Firebase.auth }.getOrNull()
    }
    if (auth == null) {
        StartupConfigErrorScreen(
            message = "Firebase Auth চালু করা যায়নি। অনুগ্রহ করে app/google-services.json কনফিগারেশন যাচাই করুন।"
        )
        return
    }

    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }
    var isGuestPreview by remember { mutableStateOf(false) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
            if (firebaseAuth.currentUser != null) {
                isGuestPreview = false
            }
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        if (isGuestPreview) {
            GuestPreviewShell(
                onOpenAccountClick = { isGuestPreview = false },
            )
        } else {
            AuthScreen(
                onSignedIn = {
                    isGuestPreview = false
                    currentUser = auth.currentUser
                },
                onBrowseAsGuest = { isGuestPreview = true },
            )
        }
    } else {
        key(signedInUser.uid) {
            val viewModel: SomitiViewModel = viewModel(
                key = signedInUser.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        SomitiViewModel(
                            repository = SomitiRepository(app.applicationContext),
                            currentUid = signedInUser.uid,
                            rawEmail = signedInUser.email.orEmpty(),
                            rawPhone = signedInUser.phoneNumber.orEmpty(),
                            isEmailVerified = signedInUser.isEmailVerified,
                            currentDisplayName = signedInUser.displayName.orEmpty(),
                        )
                    }
                },
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            SomitiShell(
                viewModel = viewModel,
                uiState = uiState,
                onSignOutClick = viewModel::signOut,
            )
        }
    }
}

@Composable
private fun StartupConfigErrorScreen(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "কনফিগারেশন ত্রুটি",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }
    }
}
