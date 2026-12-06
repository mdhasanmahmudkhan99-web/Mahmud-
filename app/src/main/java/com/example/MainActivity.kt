package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.PhoneLoginScreen
import com.example.data.repository.SomitiRepository
import com.example.ui.SomitiShell
import com.example.ui.SomitiViewModel
import com.example.ui.theme.SomitiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SomitiTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        PhoneLoginScreen(
            onSignedIn = { currentUser = auth.currentUser },
        )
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
                            rawPhone = signedInUser.phoneNumber.orEmpty(),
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
