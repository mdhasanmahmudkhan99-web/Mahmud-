package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SomitiRole(val wireValue: String, val labelBn: String) {
    ADMIN("admin", "অ্যাডমিন কন্ট্রোলার"),
    PRESIDENT("president", "সভাপতি"),
    CASHIER("cashier", "কোষাধ্যক্ষ"),
    MEMBER("member", "সাধারণ সদস্য");

    val canManageMembersAndNotices: Boolean
        get() = this == ADMIN || this == PRESIDENT

    val canRecordPayments: Boolean
        get() = this == ADMIN || this == PRESIDENT || this == CASHIER

    val canManageSettings: Boolean
        get() = this == ADMIN

    val isOfficial: Boolean
        get() = this != MEMBER

    companion object {
        fun fromWire(raw: String?): SomitiRole =
            entries.firstOrNull { it.wireValue == raw } ?: MEMBER
    }
}

enum class MemberStatus(val wireValue: String, val labelBn: String) {
    APPROVED("approved", "অনুমোদিত (সক্রিয়)"),
    INACTIVE("inactive", "স্থগিত (লগইন বন্ধ)");

    companion object {
        fun fromWire(raw: String?): MemberStatus =
            entries.firstOrNull { it.wireValue == raw } ?: APPROVED
    }
}

enum class NoticePriority(val wireValue: String, val labelBn: String) {
    NORMAL("normal", "সাধারণ নোটিশ"),
    URGENT("urgent", "জরুরি বিজ্ঞপ্তি");

    companion object {
        fun fromWire(raw: String?): NoticePriority =
            entries.firstOrNull { it.wireValue == raw } ?: NORMAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val displayName: String = "",
    val activeSomitiId: String = "",
    val role: String = SomitiRole.MEMBER.wireValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Somiti(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val committeeName: String = "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
    val tagline: String = "ফুলপুর, ময়মনসিংহ • ❤️ বন্ধুত্বের বন্ধন অটুট থাকুক সারা জীবন ❤️",
    val defaultMonthlyFee: Long = 500L,
    val tickerBanner: String = "",
    val adminPresidentPhones: List<String> = emptyList(),
    val officialPhones: List<String> = emptyList(),
    val memberPhones: List<String> = emptyList(),
    val adminPresidentEmails: List<String> = emptyList(),
    val officialEmails: List<String> = emptyList(),
    val memberEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SomitiMember(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val memberCode: String = "",
    val name: String = "",
    val phone: String = "",
    val linkedPhone: String? = null,
    val email: String = "",
    val linkedEmail: String? = null,
    val role: String = SomitiRole.MEMBER.wireValue,
    val status: String = MemberStatus.APPROVED.wireValue,
    val monthlyFee: Long = 500L,
    val totalExpected: Long = 6000L,
    val address: String = "",
    val adminPresidentPhones: List<String> = emptyList(),
    val officialPhones: List<String> = emptyList(),
    val adminPresidentEmails: List<String> = emptyList(),
    val officialEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedRole: SomitiRole get() = SomitiRole.fromWire(role)
    val parsedStatus: MemberStatus get() = MemberStatus.fromWire(status)
}

@Keep
@IgnoreExtraProperties
data class SomitiPayment(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val receiptCode: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val memberLinkedPhone: String? = null,
    val memberLinkedEmail: String? = null,
    val amount: Long = 0L,
    val monthLabel: String = "",
    val method: String = "নগদ (Cash)",
    val paymentDate: String = "",
    val note: String = "",
    val collector: String = "",
    val adminPresidentPhones: List<String> = emptyList(),
    val officialPhones: List<String> = emptyList(),
    val adminPresidentEmails: List<String> = emptyList(),
    val officialEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SomitiNotice(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val title: String = "",
    val body: String = "",
    val noticeDate: String = "",
    val priority: String = NoticePriority.NORMAL.wireValue,
    val author: String = "",
    val adminPresidentPhones: List<String> = emptyList(),
    val officialPhones: List<String> = emptyList(),
    val audiencePhones: List<String> = emptyList(),
    val adminPresidentEmails: List<String> = emptyList(),
    val officialEmails: List<String> = emptyList(),
    val audienceEmails: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedPriority: NoticePriority get() = NoticePriority.fromWire(priority)
}

data class MemberFinancialStats(
    val paid: Long,
    val expected: Long,
    val due: Long,
)
