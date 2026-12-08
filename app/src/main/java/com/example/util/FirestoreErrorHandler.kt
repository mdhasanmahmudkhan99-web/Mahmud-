package com.example.util

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE,
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): Nothing {
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerArray = JSONArray()
    user?.providerData?.forEach { info ->
        providerArray.put(
            JSONObject().apply {
                put("providerId", info.providerId)
                put("displayName", info.displayName ?: JSONObject.NULL)
                put("phoneNumber", info.phoneNumber ?: JSONObject.NULL)
            }
        )
    }

    val authInfo = JSONObject().apply {
        put("userId", user?.uid ?: JSONObject.NULL)
        put("phoneNumber", user?.phoneNumber ?: JSONObject.NULL)
        put("providerInfo", providerArray)
    }

    val errorPayload = JSONObject().apply {
        put("error", exception.message ?: exception.toString())
        put("operationType", operationType.name.lowercase())
        put("path", path ?: JSONObject.NULL)
        put("authInfo", authInfo)
    }

    val jsonString = errorPayload.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString", exception)
    throw RuntimeException(jsonString, exception)
}

fun friendlyFirestoreMessage(error: Throwable): String {
    val firestoreException = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()

    return when (firestoreException?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "এই কাজটির জন্য আপনার অনুমতি নেই।"
        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            "সেশন শেষ হয়েছে। অনুগ্রহ করে পুনরায় Google অ্যাকাউন্ট দিয়ে লগইন করুন।"
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            "সার্ভার বা ইন্টারনেট সংযোগে সমস্যা হয়েছে। অনুগ্রহ করে আবার চেষ্টা করুন।"
        FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
            "প্রদত্ত তথ্য সঠিক ফরম্যাটে নেই।"
        else -> {
            val raw = error.message.orEmpty()
            if (raw.contains("PERMISSION_DENIED", ignoreCase = true)) {
                "এই কাজটির জন্য আপনার অনুমতি নেই।"
            } else {
                raw.ifBlank { "অপ্রত্যাশিত ত্রুটি ঘটেছে। আবার চেষ্টা করুন।" }
            }
        }
    }
}
