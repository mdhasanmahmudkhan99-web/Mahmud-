package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BENGALI_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

fun toBengaliDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
        if (ch in '0'..'9') {
            sb.append(BENGALI_DIGITS[ch - '0'])
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

fun toAsciiDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
        val bnIndex = BENGALI_DIGITS.indexOf(ch)
        if (bnIndex >= 0) {
            sb.append(('0'.code + bnIndex).toChar())
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

fun normalizeBdPhoneE164(raw: String): String {
    val ascii = toAsciiDigits(raw).trim()
    if (ascii.isBlank()) return ""
    val hasPlus = ascii.startsWith("+")
    val digits = ascii.filter(Char::isDigit)
    if (digits.isEmpty()) return ""
    return when {
        hasPlus -> "+$digits"
        digits.startsWith("880") && digits.length >= 13 -> "+$digits"
        digits.startsWith("01") && digits.length == 11 -> "+88$digits"
        digits.startsWith("1") && digits.length == 10 -> "+880$digits"
        else -> "+$digits"
    }
}

fun isValidE164Phone(e164: String): Boolean =
    e164.matches(Regex("^\\+[1-9]\\d{7,14}$"))

fun normalizeEmail(raw: String): String = raw.trim().lowercase()

fun isValidEmail(email: String): Boolean {
    val clean = normalizeEmail(email)
    return clean.length in 3..150 &&
        clean.matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))
}

fun formatTaka(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(Locale.Builder().setLanguage("en").setRegion("IN").build())
    return "৳ " + toBengaliDigits(formatter.format(amount))
}

fun formatPercentBn(percent: Int): String = "${toBengaliDigits(percent.toString())}%"

fun todayIsoDate(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Date())
}

fun formatDateBn(isoDate: String): String {
    if (isoDate.isBlank()) return ""
    return toBengaliDigits(isoDate)
}
