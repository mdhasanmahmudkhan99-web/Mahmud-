package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.MemberStatus
import com.example.data.model.NoticePriority
import com.example.data.model.Somiti
import com.example.data.model.SomitiMember
import com.example.data.model.SomitiNotice
import com.example.data.model.SomitiPayment
import com.example.data.model.SomitiRole
import com.example.data.model.UserProfile
import com.example.util.OperationType
import com.example.util.friendlyFirestoreMessage
import com.example.util.handleFirestoreError
import com.example.util.isValidE164Phone
import com.example.util.normalizeBdPhoneE164
import com.example.util.todayIsoDate
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface WorkspaceResolution {
    data class Ready(
        val somitiId: String,
        val phoneNumber: String,
        val currentMember: SomitiMember?,
    ) : WorkspaceResolution

    data class Suspended(
        val somitiId: String,
        val memberName: String,
    ) : WorkspaceResolution

    data class NeedsOnboarding(
        val phoneNumber: String,
        val personalSomitiId: String,
    ) : WorkspaceResolution
}

private data class SampleMemberSeed(
    val id: String,
    val memberCode: String,
    val name: String,
    val phone: String,
    val role: SomitiRole,
    val status: MemberStatus,
    val monthlyFee: Long,
    val totalExpected: Long,
    val address: String,
)

private data class SamplePaymentSeed(
    val id: String,
    val receiptCode: String,
    val memberId: String,
    val memberName: String,
    val amount: Long,
    val monthLabel: String,
    val method: String,
    val paymentDate: String,
    val note: String,
    val collector: String,
)

private data class SampleNoticeSeed(
    val id: String,
    val title: String,
    val body: String,
    val noticeDate: String,
    val priority: NoticePriority,
    val author: String,
)

class SomitiRepository(appContext: Context) {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )

    private fun somitiDoc(somitiId: String) = db.collection("somitis").document(somitiId)
    private fun membersCol(somitiId: String) = somitiDoc(somitiId).collection("members")
    private fun paymentsCol(somitiId: String) = somitiDoc(somitiId).collection("payments")
    private fun noticesCol(somitiId: String) = somitiDoc(somitiId).collection("notices")
    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun isBootstrappedAdmin(uid: String): Boolean = uid == BOOTSTRAPPED_ADMIN_UID

    suspend fun signOut() {
        withContext(NonCancellable) {
            Firebase.auth.signOut()
        }
    }

    suspend fun resolveWorkspaceForUser(
        uid: String,
        rawPhone: String,
        displayName: String,
    ): WorkspaceResolution {
        val normalizedPhone = normalizeBdPhoneE164(rawPhone)
        val effectiveDisplayName = displayName.trim().ifBlank {
            if (normalizedPhone.isNotBlank()) normalizedPhone else "সদস্য"
        }.take(100)

        // 1. Check if the signed-in phone belongs to an existing Somiti (prioritize main Somiti)
        val sharedSomitiId: String? = if (normalizedPhone.isNotBlank() && isValidE164Phone(normalizedPhone)) {
            val sharedSnap = try {
                db.collection("somitis")
                    .whereArrayContains("memberPhones", normalizedPhone)
                    .limit(5)
                    .get()
                    .await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) null
                else throw e
            }
            sharedSnap?.documents
                ?.sortedByDescending { it.id == MAIN_SOMITI_ID }
                ?.firstOrNull()
                ?.id
        } else {
            null
        }

        // 2. Check existing user profile
        val profileSnap = userDoc(uid).get().await()
        val existingProfile = profileSnap.toObject(UserProfile::class.java)
        val personalSomitiId = "ws_$uid"

        // 3. Bootstrapped Admin flow
        if (uid == BOOTSTRAPPED_ADMIN_UID) {
            val mainSnap = somitiDoc(MAIN_SOMITI_ID).get().await()
            if (!mainSnap.exists()) {
                seedSomitiData(
                    somitiId = MAIN_SOMITI_ID,
                    ownerUid = uid,
                    creatorPhone = normalizedPhone,
                    creatorName = effectiveDisplayName,
                    includeSampleData = true,
                )
            } else if (normalizedPhone.isNotBlank() && isValidE164Phone(normalizedPhone)) {
                ensurePhoneAuthorizedInSomiti(MAIN_SOMITI_ID, uid, normalizedPhone)
            }
            upsertUserProfile(
                uid = uid,
                phoneNumber = normalizedPhone,
                displayName = effectiveDisplayName,
                activeSomitiId = MAIN_SOMITI_ID,
                exists = profileSnap.exists(),
            )
            val matchedMember = findMemberByPhone(MAIN_SOMITI_ID, normalizedPhone)
            return if (matchedMember?.parsedStatus == MemberStatus.INACTIVE) {
                WorkspaceResolution.Suspended(MAIN_SOMITI_ID, matchedMember.name)
            } else {
                WorkspaceResolution.Ready(MAIN_SOMITI_ID, normalizedPhone, matchedMember)
            }
        }

        // 4. Shared Somiti matched by phone number
        if (sharedSomitiId != null) {
            upsertUserProfile(
                uid = uid,
                phoneNumber = normalizedPhone,
                displayName = effectiveDisplayName,
                activeSomitiId = sharedSomitiId,
                exists = profileSnap.exists(),
            )
            val matchedMember = findMemberByPhone(sharedSomitiId, normalizedPhone)
            return if (matchedMember?.parsedStatus == MemberStatus.INACTIVE) {
                WorkspaceResolution.Suspended(sharedSomitiId, matchedMember.name)
            } else {
                WorkspaceResolution.Ready(sharedSomitiId, normalizedPhone, matchedMember)
            }
        }

        // 5. Fallback to existing personal workspace if present
        val candidateId = existingProfile?.activeSomitiId?.takeIf { it.isNotBlank() } ?: personalSomitiId
        if (candidateId == personalSomitiId) {
            val personalSnap = try {
                somitiDoc(personalSomitiId).get().await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: FirebaseFirestoreException) {
                null
            }
            if (personalSnap != null && personalSnap.exists()) {
                upsertUserProfile(
                    uid = uid,
                    phoneNumber = normalizedPhone,
                    displayName = effectiveDisplayName,
                    activeSomitiId = personalSomitiId,
                    exists = profileSnap.exists(),
                )
                val matchedMember = findMemberByPhone(personalSomitiId, normalizedPhone)
                return WorkspaceResolution.Ready(personalSomitiId, normalizedPhone, matchedMember)
            }
        }

        // 6. User has not joined a shared Somiti nor created a personal workspace
        return WorkspaceResolution.NeedsOnboarding(
            phoneNumber = normalizedPhone.ifBlank { uid },
            personalSomitiId = personalSomitiId,
        )
    }

    suspend fun createPersonalWorkspace(includeSampleData: Boolean): Result<String> = runSuspendCatching {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("অনুগ্রহ করে প্রথমে ফোন OTP দিয়ে লগইন করুন।")
        val uid = user.uid
        val normalizedPhone = normalizeBdPhoneE164(user.phoneNumber.orEmpty())
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: normalizedPhone.ifBlank { "অ্যাডমিন" }
        val somitiId = "ws_$uid"

        try {
            seedSomitiData(
                somitiId = somitiId,
                ownerUid = uid,
                creatorPhone = normalizedPhone,
                creatorName = displayName,
                includeSampleData = includeSampleData,
            )
            val profileExists = userDoc(uid).get().await().exists()
            upsertUserProfile(
                uid = uid,
                phoneNumber = normalizedPhone,
                displayName = displayName,
                activeSomitiId = somitiId,
                exists = profileExists,
            )
            somitiId
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, OperationType.WRITE, "somitis/$somitiId")
        }
    }

    fun observeSomiti(somitiId: String): Flow<Somiti?> = callbackFlow {
        val registration = somitiDoc(somitiId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val item = snapshot?.takeIf { it.exists() }?.toObject(
                    Somiti::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                trySend(item)
            }
        awaitClose { registration.remove() }
    }

    fun observeMembers(
        somitiId: String,
        somiti: Somiti,
        currentPhone: String,
        currentUid: String,
    ): Flow<List<SomitiMember>> = callbackFlow {
        val isPrivileged = somiti.ownerUid == currentUid ||
            isBootstrappedAdmin(currentUid) ||
            somitiId == "ws_$currentUid" ||
            (currentPhone.isNotBlank() && currentPhone in somiti.officialPhones)

        val query = when {
            isPrivileged -> membersCol(somitiId)
            currentPhone.isNotBlank() -> membersCol(somitiId).whereEqualTo("linkedPhone", currentPhone)
            else -> {
                trySend(emptyList())
                awaitClose { }
                return@callbackFlow
            }
        }

        val registration = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents
                ?.mapNotNull {
                    it.toObject(SomitiMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                ?.sortedBy { it.memberCode }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { registration.remove() }
    }

    fun observePayments(
        somitiId: String,
        somiti: Somiti,
        currentPhone: String,
        currentUid: String,
    ): Flow<List<SomitiPayment>> = callbackFlow {
        val isPrivileged = somiti.ownerUid == currentUid ||
            isBootstrappedAdmin(currentUid) ||
            somitiId == "ws_$currentUid" ||
            (currentPhone.isNotBlank() && currentPhone in somiti.officialPhones)

        val query = when {
            isPrivileged -> paymentsCol(somitiId)
            currentPhone.isNotBlank() -> paymentsCol(somitiId).whereEqualTo("memberLinkedPhone", currentPhone)
            else -> {
                trySend(emptyList())
                awaitClose { }
                return@callbackFlow
            }
        }

        val registration = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents
                ?.mapNotNull {
                    it.toObject(SomitiPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                ?.sortedByDescending { it.paymentDate }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { registration.remove() }
    }

    fun observeNotices(
        somitiId: String,
        somiti: Somiti,
        currentPhone: String,
        currentUid: String,
    ): Flow<List<SomitiNotice>> = callbackFlow {
        val isPrivileged = somiti.ownerUid == currentUid ||
            isBootstrappedAdmin(currentUid) ||
            somitiId == "ws_$currentUid" ||
            (currentPhone.isNotBlank() && currentPhone in somiti.officialPhones)

        val query = when {
            isPrivileged -> noticesCol(somitiId)
            currentPhone.isNotBlank() -> noticesCol(somitiId).whereArrayContains("audiencePhones", currentPhone)
            else -> {
                trySend(emptyList())
                awaitClose { }
                return@callbackFlow
            }
        }

        val registration = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents
                ?.mapNotNull {
                    it.toObject(SomitiNotice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                ?.sortedByDescending { it.noticeDate }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { registration.remove() }
    }

    suspend fun saveMember(
        somitiId: String,
        somiti: Somiti,
        existingMembers: List<SomitiMember>,
        editMemberId: String?,
        memberCode: String,
        name: String,
        phone: String,
        role: SomitiRole,
        status: MemberStatus,
        monthlyFee: Long,
        totalExpected: Long,
        address: String,
    ): Result<Unit> = runSuspendCatching {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        require(cleanName.isNotBlank()) { "সদস্যের নাম দেওয়া বাধ্যতামূলক।" }
        require(cleanPhone.length >= 3) { "সঠিক মোবাইল নম্বর দিন।" }

        val normalizedLinked = normalizeBdPhoneE164(cleanPhone)
            .takeIf { it.length in 8..30 && isValidE164Phone(it) }

        val targetId = editMemberId?.takeIf { it.isNotBlank() }
            ?: sanitizeDocId(memberCode.trim().ifBlank { "M-${100 + existingMembers.size + 1}" })

        val duplicate = existingMembers.firstOrNull {
            it.id != targetId &&
                normalizedLinked != null &&
                it.linkedPhone == normalizedLinked
        }
        require(duplicate == null) { "এই মোবাইল নম্বরটি ইতিমধ্যে অন্য সদস্যের (${duplicate?.name}) নামে নিবন্ধিত।" }

        val finalCode = memberCode.trim().ifBlank { targetId }
        val updatedList = existingMembers.toMutableList()
        val draftMember = SomitiMember(
            id = targetId,
            ownerUid = somiti.ownerUid,
            memberCode = finalCode,
            name = cleanName,
            phone = cleanPhone,
            linkedPhone = normalizedLinked,
            role = role.wireValue,
            status = status.wireValue,
            monthlyFee = monthlyFee.coerceIn(0L, 10_000_000L),
            totalExpected = totalExpected.coerceIn(0L, 100_000_000L),
            address = address.trim().take(200),
        )
        val idx = updatedList.indexOfFirst { it.id == targetId }
        if (idx >= 0) updatedList[idx] = draftMember else updatedList.add(draftMember)

        val acl = computeAclLists(updatedList, somiti)
        val batchOps = mutableListOf<(WriteBatch) -> Unit>()
        val memberRef = membersCol(somitiId).document(targetId)

        if (editMemberId == null) {
            val payload = hashMapOf<String, Any>(
                "ownerUid" to somiti.ownerUid,
                "memberCode" to draftMember.memberCode,
                "name" to draftMember.name,
                "phone" to draftMember.phone,
                "role" to draftMember.role,
                "status" to draftMember.status,
                "monthlyFee" to draftMember.monthlyFee,
                "totalExpected" to draftMember.totalExpected,
                "address" to draftMember.address,
                "adminPresidentPhones" to acl.adminPresidentPhones,
                "officialPhones" to acl.officialPhones,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (normalizedLinked != null) {
                payload["linkedPhone"] = normalizedLinked
            }
            batchOps += { b -> b.set(memberRef, payload) }
        } else {
            val updates = hashMapOf<String, Any>(
                "memberCode" to draftMember.memberCode,
                "name" to draftMember.name,
                "phone" to draftMember.phone,
                "linkedPhone" to (normalizedLinked ?: FieldValue.delete()),
                "role" to draftMember.role,
                "status" to draftMember.status,
                "monthlyFee" to draftMember.monthlyFee,
                "totalExpected" to draftMember.totalExpected,
                "address" to draftMember.address,
                "adminPresidentPhones" to acl.adminPresidentPhones,
                "officialPhones" to acl.officialPhones,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            batchOps += { b -> b.update(memberRef, updates) }
        }

        appendAclSyncOps(somitiId, acl, existingMembers, excludeMemberId = targetId, batchOps = batchOps)
        try {
            commitInBatches(batchOps)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, if (editMemberId == null) OperationType.CREATE else OperationType.UPDATE, "somitis/$somitiId/members/$targetId")
        }
    }

    suspend fun toggleMemberStatus(
        somitiId: String,
        somiti: Somiti,
        existingMembers: List<SomitiMember>,
        member: SomitiMember,
    ): Result<Unit> = runSuspendCatching {
        val nextStatus = if (member.parsedStatus == MemberStatus.APPROVED) {
            MemberStatus.INACTIVE
        } else {
            MemberStatus.APPROVED
        }
        val updatedMembers = existingMembers.map {
            if (it.id == member.id) it.copy(status = nextStatus.wireValue) else it
        }
        val acl = computeAclLists(updatedMembers, somiti)
        val batchOps = mutableListOf<(WriteBatch) -> Unit>()
        batchOps += { b ->
            b.update(
                membersCol(somitiId).document(member.id),
                mapOf(
                    "status" to nextStatus.wireValue,
                    "adminPresidentPhones" to acl.adminPresidentPhones,
                    "officialPhones" to acl.officialPhones,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        appendAclSyncOps(somitiId, acl, existingMembers, excludeMemberId = member.id, batchOps = batchOps)
        try {
            commitInBatches(batchOps)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, OperationType.UPDATE, "somitis/$somitiId/members/${member.id}")
        }
    }

    suspend fun deleteMember(
        somitiId: String,
        somiti: Somiti,
        existingMembers: List<SomitiMember>,
        memberId: String,
    ): Result<Unit> = runSuspendCatching {
        val remaining = existingMembers.filterNot { it.id == memberId }
        val acl = computeAclLists(remaining, somiti)
        val batchOps = mutableListOf<(WriteBatch) -> Unit>()
        batchOps += { b -> b.delete(membersCol(somitiId).document(memberId)) }
        appendAclSyncOps(somitiId, acl, existingMembers, excludeMemberId = memberId, batchOps = batchOps)
        try {
            commitInBatches(batchOps)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, OperationType.DELETE, "somitis/$somitiId/members/$memberId")
        }
    }

    suspend fun savePayment(
        somitiId: String,
        somiti: Somiti,
        editPaymentId: String?,
        member: SomitiMember,
        amount: Long,
        paymentDate: String,
        monthLabel: String,
        method: String,
        note: String,
        collectorName: String,
    ): Result<Unit> = runSuspendCatching {
        require(amount in 1L..10_000_000L) { "সঠিক টাকার পরিমাণ লিখুন।" }
        val cleanMonth = monthLabel.trim()
        require(cleanMonth.isNotBlank()) { "মাসের বিবরণ দেওয়া বাধ্যতামূলক।" }

        val targetId = editPaymentId?.takeIf { it.isNotBlank() }
            ?: "TRX-${UUID.randomUUID().toString().take(8).uppercase()}"
        val linkedPhone = member.linkedPhone?.takeIf { it.length in 8..30 }
        val ref = paymentsCol(somitiId).document(targetId)

        try {
            if (editPaymentId == null) {
                val payload = hashMapOf<String, Any>(
                    "ownerUid" to somiti.ownerUid,
                    "receiptCode" to targetId,
                    "memberId" to member.id,
                    "memberName" to member.name.take(100),
                    "amount" to amount,
                    "monthLabel" to cleanMonth.take(100),
                    "method" to method.trim().ifBlank { "নগদ (Cash)" }.take(60),
                    "paymentDate" to paymentDate.trim().ifBlank { todayIsoDate() }.take(30),
                    "note" to note.trim().take(200),
                    "collector" to collectorName.trim().ifBlank { "সমিতি কর্মকর্তা" }.take(120),
                    "adminPresidentPhones" to somiti.adminPresidentPhones,
                    "officialPhones" to somiti.officialPhones,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (linkedPhone != null) {
                    payload["memberLinkedPhone"] = linkedPhone
                }
                ref.set(payload).await()
            } else {
                val updates = hashMapOf<String, Any>(
                    "memberId" to member.id,
                    "memberName" to member.name.take(100),
                    "memberLinkedPhone" to (linkedPhone ?: FieldValue.delete()),
                    "amount" to amount,
                    "monthLabel" to cleanMonth.take(100),
                    "method" to method.trim().ifBlank { "নগদ (Cash)" }.take(60),
                    "paymentDate" to paymentDate.trim().ifBlank { todayIsoDate() }.take(30),
                    "note" to note.trim().take(200),
                    "collector" to collectorName.trim().ifBlank { "সমিতি কর্মকর্তা" }.take(120),
                    "adminPresidentPhones" to somiti.adminPresidentPhones,
                    "officialPhones" to somiti.officialPhones,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.update(updates).await()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, if (editPaymentId == null) OperationType.CREATE else OperationType.UPDATE, "somitis/$somitiId/payments/$targetId")
        }
    }

    suspend fun deletePayment(somitiId: String, paymentId: String): Result<Unit> = runSuspendCatching {
        try {
            paymentsCol(somitiId).document(paymentId).delete().await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, OperationType.DELETE, "somitis/$somitiId/payments/$paymentId")
        }
    }

    suspend fun saveNotice(
        somitiId: String,
        somiti: Somiti,
        editNoticeId: String?,
        title: String,
        body: String,
        priority: NoticePriority,
        noticeDate: String,
        authorName: String,
    ): Result<Unit> = runSuspendCatching {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        require(cleanTitle.isNotBlank() && cleanBody.isNotBlank()) { "নোটিশের শিরোনাম ও বিবরণ লিখুন।" }

        val targetId = editNoticeId?.takeIf { it.isNotBlank() }
            ?: "N-${UUID.randomUUID().toString().take(8).uppercase()}"
        val ref = noticesCol(somitiId).document(targetId)
        val audiencePhones = somiti.memberPhones.distinct().take(50)

        try {
            if (editNoticeId == null) {
                val payload = mapOf(
                    "ownerUid" to somiti.ownerUid,
                    "title" to cleanTitle.take(150),
                    "body" to cleanBody.take(1500),
                    "noticeDate" to noticeDate.trim().ifBlank { todayIsoDate() }.take(30),
                    "priority" to priority.wireValue,
                    "author" to authorName.trim().ifBlank { "সমিতি কর্তৃপক্ষ" }.take(120),
                    "adminPresidentPhones" to somiti.adminPresidentPhones,
                    "officialPhones" to somiti.officialPhones,
                    "audiencePhones" to audiencePhones,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.set(payload).await()
            } else {
                val updates = mapOf(
                    "title" to cleanTitle.take(150),
                    "body" to cleanBody.take(1500),
                    "noticeDate" to noticeDate.trim().ifBlank { todayIsoDate() }.take(30),
                    "priority" to priority.wireValue,
                    "author" to authorName.trim().ifBlank { "সমিতি কর্তৃপক্ষ" }.take(120),
                    "adminPresidentPhones" to somiti.adminPresidentPhones,
                    "officialPhones" to somiti.officialPhones,
                    "audiencePhones" to audiencePhones,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.update(updates).await()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, if (editNoticeId == null) OperationType.CREATE else OperationType.UPDATE, "somitis/$somitiId/notices/$targetId")
        }
    }

    suspend fun deleteNotice(somitiId: String, noticeId: String): Result<Unit> = runSuspendCatching {
        try {
            noticesCol(somitiId).document(noticeId).delete().await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, OperationType.DELETE, "somitis/$somitiId/notices/$noticeId")
        }
    }

    suspend fun updateSettings(
        somitiId: String,
        committeeName: String,
        tagline: String,
        defaultMonthlyFee: Long,
        tickerBanner: String,
    ): Result<Unit> = runSuspendCatching {
        val cleanName = committeeName.trim()
        require(cleanName.isNotBlank()) { "সমিতির নাম খালি রাখা যাবে না।" }
        try {
            somitiDoc(somitiId).update(
                mapOf(
                    "committeeName" to cleanName.take(100),
                    "tagline" to tagline.trim().take(200),
                    "defaultMonthlyFee" to defaultMonthlyFee.coerceIn(0L, 10_000_000L),
                    "tickerBanner" to tickerBanner.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, OperationType.UPDATE, "somitis/$somitiId")
        }
    }

    suspend fun resetWithSampleData(somitiId: String): Result<Unit> = runSuspendCatching {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("অনুগ্রহ করে প্রথমে লগইন করুন।")
        val normalizedPhone = normalizeBdPhoneE164(user.phoneNumber.orEmpty())
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "অ্যাডমিন"
        val ownerUid = somitiDoc(somitiId).get().await().getString("ownerUid") ?: user.uid

        try {
            val existingMembers = membersCol(somitiId).get().await().documents
            val existingPayments = paymentsCol(somitiId).get().await().documents
            val existingNotices = noticesCol(somitiId).get().await().documents
            val deleteOps = mutableListOf<(WriteBatch) -> Unit>()
            existingMembers.forEach { d -> deleteOps += { b -> b.delete(d.reference) } }
            existingPayments.forEach { d -> deleteOps += { b -> b.delete(d.reference) } }
            existingNotices.forEach { d -> deleteOps += { b -> b.delete(d.reference) } }
            commitInBatches(deleteOps)

            seedSomitiData(
                somitiId = somitiId,
                ownerUid = ownerUid,
                creatorPhone = normalizedPhone,
                creatorName = displayName,
                includeSampleData = true,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(e, OperationType.WRITE, "somitis/$somitiId")
        }
    }

    private suspend fun upsertUserProfile(
        uid: String,
        phoneNumber: String,
        displayName: String,
        activeSomitiId: String,
        exists: Boolean,
    ) {
        if (!exists) {
            userDoc(uid).set(
                mapOf(
                    "userId" to uid,
                    "phoneNumber" to phoneNumber.take(40),
                    "displayName" to displayName.take(100),
                    "activeSomitiId" to activeSomitiId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } else {
            userDoc(uid).update(
                mapOf(
                    "phoneNumber" to phoneNumber.take(40),
                    "displayName" to displayName.take(100),
                    "activeSomitiId" to activeSomitiId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }
    }

    private suspend fun findMemberByPhone(somitiId: String, normalizedPhone: String): SomitiMember? {
        if (normalizedPhone.isBlank()) return null
        val snap = try {
            membersCol(somitiId)
                .whereEqualTo("linkedPhone", normalizedPhone)
                .limit(1)
                .get()
                .await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: FirebaseFirestoreException) {
            return null
        }
        return snap.documents.firstOrNull()?.toObject(
            SomitiMember::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
        )
    }

    private suspend fun ensurePhoneAuthorizedInSomiti(somitiId: String, uid: String, phone: String) {
        val snap = somitiDoc(somitiId).get().await()
        val somiti = snap.toObject(Somiti::class.java) ?: return
        if (phone in somiti.adminPresidentPhones && phone in somiti.officialPhones && phone in somiti.memberPhones) {
            return
        }
        val nextAdmin = (somiti.adminPresidentPhones + phone).distinct().take(5)
        val nextOfficial = (somiti.officialPhones + phone).distinct().take(10)
        val nextMembers = (somiti.memberPhones + phone).distinct().take(50)
        val batchOps = mutableListOf<(WriteBatch) -> Unit>()
        batchOps += { b ->
            b.update(
                somitiDoc(somitiId),
                mapOf(
                    "adminPresidentPhones" to nextAdmin,
                    "officialPhones" to nextOfficial,
                    "memberPhones" to nextMembers,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        if (somiti.ownerUid == uid || isBootstrappedAdmin(uid)) {
            val membersSnap = membersCol(somitiId).get().await()
            membersSnap.documents.forEach { d ->
                batchOps += { b ->
                    b.update(
                        d.reference,
                        mapOf(
                            "adminPresidentPhones" to nextAdmin,
                            "officialPhones" to nextOfficial,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }
        }
        commitInBatches(batchOps)
    }

    private suspend fun seedSomitiData(
        somitiId: String,
        ownerUid: String,
        creatorPhone: String,
        creatorName: String,
        includeSampleData: Boolean,
    ) {
        val validCreatorPhone = creatorPhone.takeIf { it.length in 8..30 && isValidE164Phone(it) }

        val members = if (includeSampleData) {
            SAMPLE_MEMBERS.mapIndexed { index, seed ->
                val resolvedPhone = if (index == 0 && validCreatorPhone != null) {
                    validCreatorPhone
                } else {
                    seed.phone
                }
                val linked = normalizeBdPhoneE164(resolvedPhone).takeIf { it.length in 8..30 && isValidE164Phone(it) }
                SomitiMember(
                    id = seed.id,
                    ownerUid = ownerUid,
                    memberCode = seed.memberCode,
                    name = seed.name,
                    phone = resolvedPhone,
                    linkedPhone = linked,
                    role = seed.role.wireValue,
                    status = seed.status.wireValue,
                    monthlyFee = seed.monthlyFee,
                    totalExpected = seed.totalExpected,
                    address = seed.address,
                )
            }
        } else {
            val phoneDisplay = validCreatorPhone ?: "01700000000"
            listOf(
                SomitiMember(
                    id = "M-100",
                    ownerUid = ownerUid,
                    memberCode = "ADMIN-01",
                    name = creatorName.ifBlank { "সমিতি অ্যাডমিন" },
                    phone = phoneDisplay,
                    linkedPhone = validCreatorPhone,
                    role = SomitiRole.ADMIN.wireValue,
                    status = MemberStatus.APPROVED.wireValue,
                    monthlyFee = 500L,
                    totalExpected = 6000L,
                    address = "ময়মনসিংহ",
                )
            )
        }

        val adminPresidentPhones = (members
            .filter { it.parsedRole == SomitiRole.ADMIN || it.parsedRole == SomitiRole.PRESIDENT }
            .mapNotNull { it.linkedPhone } + listOfNotNull(validCreatorPhone))
            .distinct()
            .take(5)
        val officialPhones = (members
            .filter { it.parsedRole.isOfficial }
            .mapNotNull { it.linkedPhone } + adminPresidentPhones)
            .distinct()
            .take(10)
        val memberPhones = (members.mapNotNull { it.linkedPhone } + officialPhones)
            .distinct()
            .take(50)

        val batchOps = mutableListOf<(WriteBatch) -> Unit>()
        batchOps += { b ->
            b.set(
                somitiDoc(somitiId),
                mapOf(
                    "ownerUid" to ownerUid,
                    "committeeName" to "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
                    "tagline" to "ফুলপুর, ময়মনসিংহ • ❤️ বন্ধুত্বের বন্ধন অটুট থাকুক সারা জীবন ❤️",
                    "defaultMonthlyFee" to 500L,
                    "tickerBanner" to "আগামী শুক্রবার বিকাল ৪টায় মাসিক সাধারণ সভা ও চাঁদা সংগ্রহ অনুষ্ঠিত হবে।",
                    "adminPresidentPhones" to adminPresidentPhones,
                    "officialPhones" to officialPhones,
                    "memberPhones" to memberPhones,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }

        members.forEach { m ->
            val payload = hashMapOf<String, Any>(
                "ownerUid" to ownerUid,
                "memberCode" to m.memberCode,
                "name" to m.name,
                "phone" to m.phone,
                "role" to m.role,
                "status" to m.status,
                "monthlyFee" to m.monthlyFee,
                "totalExpected" to m.totalExpected,
                "address" to m.address,
                "adminPresidentPhones" to adminPresidentPhones,
                "officialPhones" to officialPhones,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            m.linkedPhone?.let { payload["linkedPhone"] = it }
            batchOps += { b -> b.set(membersCol(somitiId).document(m.id), payload) }
        }

        if (includeSampleData) {
            val memberById = members.associateBy { it.id }
            SAMPLE_PAYMENTS.forEach { p ->
                val targetLinked = memberById[p.memberId]?.linkedPhone
                val payload = hashMapOf<String, Any>(
                    "ownerUid" to ownerUid,
                    "receiptCode" to p.receiptCode,
                    "memberId" to p.memberId,
                    "memberName" to p.memberName,
                    "amount" to p.amount,
                    "monthLabel" to p.monthLabel,
                    "method" to p.method,
                    "paymentDate" to p.paymentDate,
                    "note" to p.note,
                    "collector" to p.collector,
                    "adminPresidentPhones" to adminPresidentPhones,
                    "officialPhones" to officialPhones,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                targetLinked?.let { payload["memberLinkedPhone"] = it }
                batchOps += { b -> b.set(paymentsCol(somitiId).document(p.id), payload) }
            }

            SAMPLE_NOTICES.forEach { n ->
                batchOps += { b ->
                    b.set(
                        noticesCol(somitiId).document(n.id),
                        mapOf(
                            "ownerUid" to ownerUid,
                            "title" to n.title,
                            "body" to n.body,
                            "noticeDate" to n.noticeDate,
                            "priority" to n.priority.wireValue,
                            "author" to n.author,
                            "adminPresidentPhones" to adminPresidentPhones,
                            "officialPhones" to officialPhones,
                            "audiencePhones" to memberPhones,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }
        }

        commitInBatches(batchOps)
    }

    private data class AclLists(
        val adminPresidentPhones: List<String>,
        val officialPhones: List<String>,
        val memberPhones: List<String>,
        val audiencePhones: List<String>,
    )

    private fun computeAclLists(members: List<SomitiMember>, somiti: Somiti): AclLists {
        val currentUserPhone = normalizeBdPhoneE164(Firebase.auth.currentUser?.phoneNumber.orEmpty())
            .takeIf { it.length in 8..30 && isValidE164Phone(it) }

        val approved = members.filter { it.parsedStatus == MemberStatus.APPROVED }
        val adminPresident = (approved
            .filter { it.parsedRole == SomitiRole.ADMIN || it.parsedRole == SomitiRole.PRESIDENT }
            .mapNotNull { it.linkedPhone?.takeIf { p -> p.length in 8..30 } } +
            listOfNotNull(currentUserPhone).filter {
                somiti.ownerUid == Firebase.auth.currentUser?.uid ||
                    it in somiti.adminPresidentPhones
            })
            .distinct()
            .take(5)

        val official = (approved
            .filter { it.parsedRole.isOfficial }
            .mapNotNull { it.linkedPhone?.takeIf { p -> p.length in 8..30 } } + adminPresident)
            .distinct()
            .take(10)

        val allMemberPhones = (members
            .mapNotNull { it.linkedPhone?.takeIf { p -> p.length in 8..30 } } + official)
            .distinct()
            .take(50)

        val audience = (approved
            .mapNotNull { it.linkedPhone?.takeIf { p -> p.length in 8..30 } } + official)
            .distinct()
            .take(50)

        return AclLists(adminPresident, official, allMemberPhones, audience)
    }

    private suspend fun appendAclSyncOps(
        somitiId: String,
        acl: AclLists,
        existingMembers: List<SomitiMember>,
        excludeMemberId: String?,
        batchOps: MutableList<(WriteBatch) -> Unit>,
    ) {
        batchOps += { b ->
            b.update(
                somitiDoc(somitiId),
                mapOf(
                    "adminPresidentPhones" to acl.adminPresidentPhones,
                    "officialPhones" to acl.officialPhones,
                    "memberPhones" to acl.memberPhones,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        existingMembers.filter { it.id != excludeMemberId }.forEach { m ->
            batchOps += { b ->
                b.update(
                    membersCol(somitiId).document(m.id),
                    mapOf(
                        "adminPresidentPhones" to acl.adminPresidentPhones,
                        "officialPhones" to acl.officialPhones,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
        }
        val paymentsSnap = paymentsCol(somitiId).get().await()
        paymentsSnap.documents.forEach { d ->
            batchOps += { b ->
                b.update(
                    d.reference,
                    mapOf(
                        "adminPresidentPhones" to acl.adminPresidentPhones,
                        "officialPhones" to acl.officialPhones,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
        }
        val noticesSnap = noticesCol(somitiId).get().await()
        noticesSnap.documents.forEach { d ->
            batchOps += { b ->
                b.update(
                    d.reference,
                    mapOf(
                        "adminPresidentPhones" to acl.adminPresidentPhones,
                        "officialPhones" to acl.officialPhones,
                        "audiencePhones" to acl.audiencePhones,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
        }
    }

    private suspend fun commitInBatches(ops: List<(WriteBatch) -> Unit>) {
        if (ops.isEmpty()) return
        ops.chunked(450).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { op -> op(batch) }
            batch.commit().await()
        }
    }

    private fun reportAndWrap(
        e: FirebaseFirestoreException,
        operationType: OperationType,
        path: String,
    ): Nothing {
        try {
            handleFirestoreError(e, operationType, path)
        } catch (wrapped: RuntimeException) {
            throw RuntimeException(friendlyFirestoreMessage(e), wrapped)
        }
    }

    private inline fun <T> runSuspendCatching(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.ifBlank { "ID_${UUID.randomUUID().toString().take(8)}" }.take(128)
    }

    companion object {
        const val MAIN_SOMITI_ID = "bondhu_mohol"
        const val BOOTSTRAPPED_ADMIN_UID = "wGLIDOmXnpSytEtlqRkvxkoJSHV2"

        private val SAMPLE_MEMBERS = listOf(
            SampleMemberSeed(
                id = "M-100",
                memberCode = "ADMIN-01",
                name = "মোঃ রাকিবুল হাসান",
                phone = "01700000000",
                role = SomitiRole.ADMIN,
                status = MemberStatus.APPROVED,
                monthlyFee = 500L,
                totalExpected = 6000L,
                address = "ফুলপুর, ময়মনসিংহ",
            ),
            SampleMemberSeed(
                id = "M-101",
                memberCode = "PRES-01",
                name = "হাজী আব্দুল করিম",
                phone = "01711111111",
                role = SomitiRole.PRESIDENT,
                status = MemberStatus.APPROVED,
                monthlyFee = 500L,
                totalExpected = 6000L,
                address = "উত্তরা, ঢাকা",
            ),
            SampleMemberSeed(
                id = "M-102",
                memberCode = "CASH-01",
                name = "মোঃ তানভীর আহমেদ",
                phone = "01722222222",
                role = SomitiRole.CASHIER,
                status = MemberStatus.APPROVED,
                monthlyFee = 500L,
                totalExpected = 6000L,
                address = "বনানী, ঢাকা",
            ),
            SampleMemberSeed(
                id = "M-103",
                memberCode = "M-103",
                name = "মোঃ সাইফুল ইসলাম",
                phone = "01733333333",
                role = SomitiRole.MEMBER,
                status = MemberStatus.APPROVED,
                monthlyFee = 500L,
                totalExpected = 6000L,
                address = "মিরপুর-১০, ঢাকা",
            ),
            SampleMemberSeed(
                id = "M-104",
                memberCode = "M-104",
                name = "ডাঃ মাহমুদুল হাসান",
                phone = "01744444444",
                role = SomitiRole.MEMBER,
                status = MemberStatus.APPROVED,
                monthlyFee = 1000L,
                totalExpected = 12000L,
                address = "ধানমন্ডি, ঢাকা",
            ),
        )

        private val SAMPLE_PAYMENTS = listOf(
            SamplePaymentSeed(
                id = "TRX-8001",
                receiptCode = "TRX-8001",
                memberId = "M-101",
                memberName = "হাজী আব্দুল করিম",
                amount = 5000L,
                monthLabel = "জানুয়ারি - অক্টোবর ২০২৬",
                method = "ব্যাংক ট্রান্সফার",
                paymentDate = "2026-10-12",
                note = "দশ মাসের অগ্রিম চাঁদা",
                collector = "মোঃ রাকিবুল হাসান (অ্যাডমিন কন্ট্রোলার)",
            ),
            SamplePaymentSeed(
                id = "TRX-8002",
                receiptCode = "TRX-8002",
                memberId = "M-102",
                memberName = "মোঃ তানভীর আহমেদ",
                amount = 3000L,
                monthLabel = "জুলাই - ডিসেম্বর ২০২৬",
                method = "বিকাশ (bKash)",
                paymentDate = "2026-11-05",
                note = "TrxID: BKS8412",
                collector = "হাজী আব্দুল করিম (সভাপতি)",
            ),
            SamplePaymentSeed(
                id = "TRX-8003",
                receiptCode = "TRX-8003",
                memberId = "M-103",
                memberName = "মোঃ সাইফুল ইসলাম",
                amount = 1500L,
                monthLabel = "অক্টোবর - ডিসেম্বর ২০২৬",
                method = "নগদ (Cash)",
                paymentDate = "2026-11-18",
                note = "মাসিক চাঁদা আদায়",
                collector = "মোঃ তানভীর আহমেদ (কোষাধ্যক্ষ)",
            ),
            SamplePaymentSeed(
                id = "TRX-8004",
                receiptCode = "TRX-8004",
                memberId = "M-104",
                memberName = "ডাঃ মাহমুদুল হাসান",
                amount = 8000L,
                monthLabel = "জানুয়ারি - আগস্ট ২০২৬",
                method = "ব্যাংক ট্রান্সফার",
                paymentDate = "2026-11-28",
                note = "বার্ষিক তহবিল জমা",
                collector = "মোঃ রাকিবুল হাসান (অ্যাডমিন কন্ট্রোলার)",
            ),
        )

        private val SAMPLE_NOTICES = listOf(
            SampleNoticeSeed(
                id = "N-101",
                title = "বার্ষিক সাধারণ সভা ও হিসাব বিবরণী প্রকাশ",
                body = "আগামী শুক্রবার বিকাল ৪টায় সমিতির কার্যালয়ে সকল অনুমোদিত সদস্যের উপস্থিতিতে বার্ষিক হিসাব পর্যালোচনা ও নতুন বিনিয়োগ সিদ্ধান্ত গ্রহণ করা হবে।",
                noticeDate = "2026-12-01",
                priority = NoticePriority.URGENT,
                author = "হাজী আব্দুল করিম (সভাপতি)",
            ),
            SampleNoticeSeed(
                id = "N-102",
                title = "চলতি মাসের চাঁদা পরিশোধের সময়সীমা",
                body = "সম্মানিত সকল সদস্যকে আগামী ১০ তারিখের মধ্যে চলতি মাসের নির্ধারিত সঞ্চয়ী চাঁদা কোষাধ্যক্ষ বা বিকাশের মাধ্যমে জমা দেওয়ার অনুরোধ করা হলো।",
                noticeDate = "2026-11-25",
                priority = NoticePriority.NORMAL,
                author = "মোঃ তানভীর আহমেদ (কোষাধ্যক্ষ)",
            ),
        )
    }
}
