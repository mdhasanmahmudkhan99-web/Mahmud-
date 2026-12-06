package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldDarkText
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldSoft
import com.example.util.isValidE164Phone
import com.example.util.normalizeBdPhoneE164
import com.example.util.toAsciiDigits
import com.example.util.toBengaliDigits
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

@Composable
fun PhoneLoginScreen(
    onSignedIn: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var rawPhoneInput by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var sentPhoneE164 by remember { mutableStateOf("") }
    var resendCountdown by remember { mutableIntStateOf(0) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resendCountdown) {
        if (resendCountdown > 0) {
            delay(1000L)
            resendCountdown -= 1
        }
    }

    val normalizedPreview = remember(rawPhoneInput) {
        normalizeBdPhoneE164(rawPhoneInput)
    }
    val isPhoneValid = remember(normalizedPreview) {
        isValidE164Phone(normalizedPreview) && normalizedPreview.length in 8..30
    }

    fun signInWithCredential(credential: PhoneAuthCredential) {
        scope.launch {
            isBusy = true
            errorMessage = null
            try {
                Firebase.auth.signInWithCredential(credential).await()
                onSignedIn()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                isBusy = false
                errorMessage = friendlyPhoneAuthError(e)
            }
        }
    }

    fun startPhoneVerification(forceResend: Boolean = false) {
        val e164 = if (forceResend && sentPhoneE164.isNotBlank()) sentPhoneE164 else normalizedPreview
        if (!isValidE164Phone(e164)) {
            errorMessage = "সঠিক ১১ ডিজিটের মোবাইল নম্বর দিন (যেমন: 01712345678)।"
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            errorMessage = "ভেরিফিকেশনের জন্য সক্রিয় স্ক্রিন পাওয়া যায়নি। আবার চেষ্টা করুন।"
            return
        }

        focusManager.clearFocus()
        isBusy = true
        errorMessage = null
        statusMessage = null

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                statusMessage = "নম্বর স্বয়ংক্রিয়ভাবে যাচাই হয়েছে। প্রবেশ করা হচ্ছে..."
                signInWithCredential(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                isBusy = false
                errorMessage = friendlyPhoneAuthError(e)
            }

            override fun onCodeSent(
                verId: String,
                token: PhoneAuthProvider.ForceResendingToken,
            ) {
                isBusy = false
                verificationId = verId
                resendToken = token
                sentPhoneE164 = e164
                otpCode = ""
                resendCountdown = 60
                statusMessage = "$e164 নম্বরে ৬ ডিজিটের OTP পাঠানো হয়েছে।"
            }
        }

        val optionsBuilder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(e164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        if (forceResend && resendToken != null) {
            optionsBuilder.setForceResendingToken(resendToken!!)
        }

        try {
            PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
        } catch (e: Exception) {
            isBusy = false
            errorMessage = friendlyPhoneAuthError(e)
        }
    }

    fun verifyEnteredOtp() {
        val currentVerId = verificationId ?: return
        val cleanOtp = toAsciiDigits(otpCode).filter(Char::isDigit)
        if (cleanOtp.length < 6) {
            errorMessage = "অনুগ্রহ করে ৬ ডিজিটের সম্পূর্ণ OTP কোডটি লিখুন।"
            return
        }
        focusManager.clearFocus()
        val credential = PhoneAuthProvider.getCredential(currentVerId, cleanOtp)
        signInWithCredential(credential)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(EmeraldDeep, EmeraldDark, Color(0xFF0A3A2F), Color(0xFF0F172A))
                )
            )
            .drawBehind {
                drawCircle(
                    color = GoldAccent.copy(alpha = 0.08f),
                    radius = size.minDimension * 0.45f,
                    center = Offset(size.width * 0.88f, size.height * 0.12f),
                )
                drawCircle(
                    color = EmeraldSoft.copy(alpha = 0.05f),
                    radius = size.minDimension * 0.52f,
                    center = Offset(size.width * 0.1f, size.height * 0.88f),
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                shadowElevation = 20.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Executive Emerald & Gold Hero Header
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(colors = listOf(EmeraldDark, EmeraldDeep)))
                            .drawBehind {
                                drawCircle(
                                    color = GoldAccent.copy(alpha = 0.09f),
                                    radius = size.width * 0.36f,
                                    center = Offset(size.width * 0.9f, size.height * 0.2f),
                                )
                            }
                            .padding(horizontal = 22.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Surface(
                            modifier = Modifier.size(68.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = GoldAccent,
                            border = BorderStroke(2.dp, GoldLight.copy(alpha = 0.7f)),
                            shadowElevation = 8.dp,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = "সমিতি সিল",
                                    tint = EmeraldDeep,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = "ফুলপুর, ময়মনসিংহ • ❤️ বন্ধুত্বের বন্ধন অটুট থাকুক সারা জীবন ❤️",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldSoft,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = CircleShape,
                            color = Color(0xCC022C22),
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = GoldLight,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Firebase মোবাইল OTP ভেরিফিকেশন",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldLight,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    // Phone OTP Form Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (verificationId == null) {
                            Text(
                                text = "মোবাইল নম্বর দিয়ে লগইন",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "আপনার ১১ ডিজিটের মোবাইল নম্বর দিন (যেমন: 01712345678)। আমরা SMS-এ একটি ৬ ডিজিটের OTP পাঠাবো।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            OutlinedTextField(
                                value = rawPhoneInput,
                                onValueChange = {
                                    rawPhoneInput = it
                                    if (errorMessage != null) errorMessage = null
                                },
                                label = { Text("মোবাইল নম্বর *") },
                                placeholder = { Text("017XXXXXXXX অথবা +88017XXXXXXXX") },
                                leadingIcon = {
                                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = EmeraldPrimary)
                                },
                                supportingText = {
                                    if (normalizedPreview.isNotBlank()) {
                                        Text(
                                            text = "ফরম্যাট: $normalizedPreview",
                                            color = if (isPhoneValid) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (!isBusy && isPhoneValid) startPhoneVerification(false)
                                    },
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_phone_input"),
                            )

                            if (errorMessage != null) {
                                ErrorBanner(errorMessage!!)
                            }

                            Button(
                                onClick = { startPhoneVerification(false) },
                                enabled = !isBusy && isPhoneValid,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("send_otp_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Color.White,
                                        strokeWidth = 2.5.dp,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("OTP পাঠানো হচ্ছে...", style = MaterialTheme.typography.labelLarge)
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = null,
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("OTP কোড পাঠান", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "OTP যাচাই করুন",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "$sentPhoneE164 নম্বরে পাঠানো কোডটি লিখুন",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        verificationId = null
                                        otpCode = ""
                                        errorMessage = null
                                        statusMessage = null
                                    },
                                    enabled = !isBusy,
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("পরিবর্তন")
                                }
                            }

                            if (statusMessage != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldSoft,
                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = statusMessage!!,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EmeraldDark,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = {
                                    otpCode = toAsciiDigits(it).filter(Char::isDigit).take(6)
                                    if (errorMessage != null) errorMessage = null
                                },
                                label = { Text("৬ ডিজিটের OTP কোড *") },
                                placeholder = { Text("যেমন: 123456") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Sms, contentDescription = null, tint = EmeraldPrimary)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (!isBusy && otpCode.length == 6) verifyEnteredOtp()
                                    },
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("otp_code_input"),
                            )

                            if (errorMessage != null) {
                                ErrorBanner(errorMessage!!)
                            }

                            Button(
                                onClick = { verifyEnteredOtp() },
                                enabled = !isBusy && otpCode.length == 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("verify_otp_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Color.White,
                                        strokeWidth = 2.5.dp,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("যাচাই হচ্ছে...", style = MaterialTheme.typography.labelLarge)
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("যাচাই ও লগইন করুন", style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            OutlinedButton(
                                onClick = { startPhoneVerification(forceResend = true) },
                                enabled = !isBusy && resendCountdown == 0,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("resend_otp_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (resendCountdown > 0) {
                                        "পুনরায় OTP পাঠান (${toBengaliDigits(resendCountdown.toString())} সেকেন্ড)"
                                    } else {
                                        "পুনরায় OTP পাঠান"
                                    },
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GoldSoft,
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "বিঃদ্রঃ অনুমোদিত সদস্যরা যে মোবাইল নম্বরটি সমিতিতে নিবন্ধিত রয়েছে সেই নম্বর দিয়ে OTP ভেরিফাই করে প্রবেশ করলে সরাসরি আপনার হিসাব দেখতে পাবেন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = GoldDarkText,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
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
            modifier = Modifier.padding(12.dp),
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun friendlyPhoneAuthError(e: Exception): String = when (e) {
    is FirebaseAuthInvalidCredentialsException ->
        "OTP কোডটি অথবা মোবাইল নম্বরটি সঠিক নয়। অনুগ্রহ করে যাচাই করুন।"
    is FirebaseTooManyRequestsException ->
        "অতিরিক্ত অনুরোধের কারণে সাময়িকভাবে ব্লক করা হয়েছে। কিছুক্ষণ পর আবার চেষ্টা করুন।"
    is FirebaseAuthMissingActivityForRecaptchaException ->
        "নিরাপত্তা যাচাই (reCAPTCHA) সম্পন্ন করা যায়নি। পুনরায় চেষ্টা করুন।"
    else -> {
        val raw = e.message.orEmpty()
        when {
            raw.contains("INVALID_PHONE_NUMBER", ignoreCase = true) ->
                "সঠিক মোবাইল নম্বর দিন (যেমন: +8801712345678)।"
            raw.contains("SESSION_EXPIRED", ignoreCase = true) ||
                raw.contains("CODE_EXPIRED", ignoreCase = true) ->
                "OTP কোডের মেয়াদ শেষ হয়েছে। অনুগ্রহ করে পুনরায় OTP পাঠান।"
            raw.contains("NETWORK", ignoreCase = true) ->
                "ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
            raw.contains("BILLING_NOT_ENABLED", ignoreCase = true) ||
                raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ->
                "Firebase Console-এ Phone Authentication / SMS কোটা সক্রিয় আছে কিনা নিশ্চিত করুন।"
            else -> raw.ifBlank { "মোবাইল যাচাইকরণ ব্যর্থ হয়েছে। আবার চেষ্টা করুন।" }
        }
    }
}
