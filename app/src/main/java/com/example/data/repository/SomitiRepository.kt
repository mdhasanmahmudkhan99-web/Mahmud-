package com.example.data.repository

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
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
import com.example.util.isValidEmail
import com.example.util.normalizeBdPhoneE164
import com.example.util.normalizeEmail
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
        val accountEmail: String,
        val phoneNumber: String,
        val currentMember: SomitiMember?,
    ) : WorkspaceResolution

    data class Suspended(
        val somitiId: String,
        val memberName: String,
    ) : WorkspaceResolution

    data class NeedsOnboarding(
        val accountEmail: String,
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

class SomitiRepository(private val appContext: Context) {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )

    private fun somitiDoc(somitiId: String) = db.collection("somitis").document(somitiId)
    private fun membersCol(somitiId: String) = somitiDoc(somitiId).collection("members")
    private fun paymentsCol(somitiId: String) = somitiDoc(somitiId).collection("payments")
    private fun noticesCol(somitiId: String) = somitiDoc(somitiId).collection("notices")
    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun isSuperAdmin(uid: String, email: String = "", isEmailVerified: Boolean = false): Boolean =
        uid.isNotBlank() &&
            uid == BOOTSTRAPPED_ADMIN_UID &&
            isEmailVerified &&
            normalizeEmail(email) == BOOTSTRAPPED_ADMIN_EMAIL

    private fun isCurrentUserVerifiedSuperAdmin(): Boolean {
        val user = Firebase.auth.currentUser ?: return false
        return isSuperAdmin(user.uid, user.email.orEmpty(), user.isEmailVerified)
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
            }
        }
    }

    suspend fun resolveWorkspaceForUser(
        uid: String,
        rawEmail: String,
        rawPhone: String,
        isEmailVerified: Boolean,
        displayName: String,
    ): WorkspaceResolution {
        val normalizedEmail = normalizeEmail(rawEmail).takeIf { isValidEmail(it) }.orEmpty()
        val normalizedPhone = normalizeBdPhoneE164(rawPhone).takeIf { isValidE164Phone(it) }.orEmpty()
        val effectiveDisplayName = displayName.trim().ifBlank {
            normalizedEmail.substringBefore("@").ifBlank {
                if (normalizedPhone.isNotBlank()) normalizedPhone else "সদস্য"
            }
        }.take(100)

        val signedInUid = Firebase.auth.currentUser?.uid
        require(signedInUid == null || signedInUid == uid) {
            "ফায়ারবেস ইউজার আইডি যাচাই করা যায়নি।"
        }

        val profileSnap = userDoc(uid).get().await()
        val hasValidExistingProfile = profileSnap.exists() &&
            profileSnap.getString("userId") == uid &&
            profileSnap.getTimestamp("createdAt") != null
        val callerIsSuperAdmin = isSuperAdmin(uid, normalizedEmail, isEmailVerified)

        // 1. Sole Super Admin flow (requires BOTH exact Firebase UID AND verified Gmail)
        if (callerIsSuperAdmin) {
            val mainSnap = somitiDoc(MAIN_SOMITI_ID).get().await()
            if (!mainSnap.exists()) {
                seedSomitiData(
                    somitiId = MAIN_SOMITI_ID,
                    ownerUid = BOOTSTRAPPED_ADMIN_UID,
                    creatorEmail = normalizedEmail,
                    creatorPhone = normalizedPhone,
                    creatorName = effectiveDisplayName,
                    includeSampleData = true,
                )
            } else {
                repairBondhuMoholAndSuperAdmin(
                    somitiId = MAIN_SOMITI_ID,
                    superAdminEmail = normalizedEmail,
                    superAdminPhone = normalizedPhone,
                )
            }
            upsertUserProfile(
                uid = uid,
                email = normalizedEmail,
                phoneNumber = normalizedPhone,
                displayName = effectiveDisplayName,
                activeSomitiId = MAIN_SOMITI_ID,
                role = SUPER_ADMIN_USER_ROLE,
                canUpdateInPlace = hasValidExistingProfile,
            )
            val matchedMember = findMemberByAccount(MAIN_SOMITI_ID, normalizedEmail, normalizedPhone)
            return WorkspaceResolution.Ready(MAIN_SOMITI_ID, normalizedEmail, normalizedPhone, matchedMember)
        }

        // 2. All other Gmail accounts default strictly to ordinary member role
        upsertUserProfile(
            uid = uid,
            email = normalizedEmail,
            phoneNumber = normalizedPhone,
            displayName = effectiveDisplayName,
            activeSomitiId = MAIN_SOMITI_ID,
            role = DEFAULT_USER_ROLE,
            canUpdateInPlace = hasValidExistingProfile,
        )

        // 3. Check own member status first (works even for suspended/pending accounts via linkedEmail/linkedPhone rule)
        val matchedMember = findMemberByAccount(MAIN_SOMITI_ID, normalizedEmail, normalizedPhone)
            ?.let { member ->
                if (member.parsedRole == SomitiRole.ADMIN) {
                    member.copy(role = SomitiRole.MEMBER.wireValue)
                } else {
                    member
                }
            }
        if (matchedMember?.parsedStatus == MemberStatus.INACTIVE) {
            return WorkspaceResolution.Suspended(MAIN_SOMITI_ID, matchedMember.name)
        }

        // 4. Verify approved membership on bondhu_mohol ACL so subsequent real-time reads never hit PERMISSION_DENIED
        var isApprovedInMainSomiti = false
        if (isEmailVerified && normalizedEmail.isNotBlank()) {
            val sharedSnap = try {
                db.collection("somitis")
                    .whereArrayContains("memberEmails", normalizedEmail)
                    .limit(5)
                    .get()
                    .await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) null
                else throw e
            }
            isApprovedInMainSomiti = sharedSnap?.documents?.any { it.id == MAIN_SOMITI_ID } == true
        }
        if (!isApprovedInMainSomiti && normalizedPhone.isNotBlank()) {
            val phoneSnap = try {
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
            isApprovedInMainSomiti = phoneSnap?.documents?.any { it.id == MAIN_SOMITI_ID } == true
        }

        if (isApprovedInMainSomiti) {
            return WorkspaceResolution.Ready(MAIN_SOMITI_ID, normalizedEmail, normalizedPhone, matchedMember)
        }

        // 5. Pending/unapproved Gmail accounts remain default ordinary members awaiting Super Admin approval
        return WorkspaceResolution.NeedsOnboarding(
            accountEmail = normalizedEmail.ifBlank { rawEmail.ifBlank { uid } },
            phoneNumber = normalizedPhone,
            personalSomitiId = MAIN_SOMITI_ID,
        )
    }

    suspend fun createPersonalWorkspace(
        @Suppress("UNUSED_PARAMETER") includeSampleData: Boolean,
        @Suppress("UNUSED_PARAMETER") customOwnerName: String = "",
        @Suppress("UNUSED_PARAMETER") customCommitteeName: String = "",
    ): Result<String> = Result.failure(
        SecurityException("অন্য কোনো অ্যাকাউন্ট নতুন অ্যাডমিন ওয়ার্কস্পেস তৈরি করতে পারবে না। শুধুমাত্র সুপার অ্যাডমিন বন্ধু মহল সমিতি পরিচালনা করেন।")
    )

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

    private fun isApprovedMemberInSomiti(
        somiti: Somiti,
        currentEmail: String,
        currentPhone: String,
        isEmailVerified: Boolean,
    ): Boolean {
        val verifiedNonSuperEmail = isEmailVerified &&
            currentEmail.isNotBlank() &&
            currentEmail != BOOTSTRAPPED_ADMIN_EMAIL
        return (verifiedNonSuperEmail && (currentEmail in somiti.memberEmails || currentEmail in somiti.officialEmails)) ||
            (currentPhone.isNotBlank() && (currentPhone in somiti.memberPhones || currentPhone in somiti.officialPhones))
    }

    fun observeMembers(
        somitiId: String,
        somiti: Somiti,
        currentEmail: String,
        currentPhone: String,
        currentUid: String,
        isEmailVerified: Boolean,
    ): Flow<List<SomitiMember>> = callbackFlow {
        val canReadAllMembers = isSuperAdmin(currentUid, currentEmail, isEmailVerified) ||
            isApprovedMemberInSomiti(somiti, currentEmail, currentPhone, isEmailVerified)

        val query = when {
            canReadAllMembers -> membersCol(somitiId)
            currentEmail.isNotBlank() -> membersCol(somitiId).whereEqualTo("linkedEmail", currentEmail)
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
        currentEmail: String,
        currentPhone: String,
        currentUid: String,
        isEmailVerified: Boolean,
    ): Flow<List<SomitiPayment>> = callbackFlow {
        val canReadAllPayments = isSuperAdmin(currentUid, currentEmail, isEmailVerified) ||
            isApprovedMemberInSomiti(somiti, currentEmail, currentPhone, isEmailVerified)

        val query = when {
            canReadAllPayments -> paymentsCol(somitiId)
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
        currentEmail: String,
        currentPhone: String,
        currentUid: String,
        isEmailVerified: Boolean,
    ): Flow<List<SomitiNotice>> = callbackFlow {
        val canReadAllNotices = isSuperAdmin(currentUid, currentEmail, isEmailVerified) ||
            isApprovedMemberInSomiti(somiti, currentEmail, currentPhone, isEmailVerified)

        val query = when {
            canReadAllNotices -> noticesCol(somitiId)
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
        email: String,
        role: SomitiRole,
        status: MemberStatus,
        monthlyFee: Long,
        totalExpected: Long,
        address: String,
    ): Result<Unit> = runSuspendCatching {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        val cleanEmail = normalizeEmail(email)
        require(cleanName.isNotBlank()) { "সদস্যের নাম দেওয়া বাধ্যতামূলক।" }
        if (cleanEmail.isNotBlank()) {
            require(isValidEmail(cleanEmail)) { "সঠিক Gmail / ইমেইল ঠিকানা লিখুন।" }
        }
        require(cleanEmail.isNotBlank() || cleanPhone.length >= 3) {
            "সদস্যের মোবাইল নম্বর অথবা Google ইমেইল অন্তত একটি দিন।"
        }

        val callerIsSuperAdmin = isCurrentUserVerifiedSuperAdmin()
        val normalizedLinkedEmail = cleanEmail.takeIf { isValidEmail(it) }
        val normalizedLinkedPhone = normalizeBdPhoneE164(cleanPhone)
            .takeIf { it.length in 8..30 && isValidE164Phone(it) }

        val targetId = editMemberId?.takeIf { it.isNotBlank() }
            ?: sanitizeDocId(memberCode.trim().ifBlank { "M-${100 + existingMembers.size + 1}" })

        val existingTarget = existingMembers.firstOrNull { it.id == targetId }
        val targetIsSuperAdminRecord = existingTarget?.linkedEmail == BOOTSTRAPPED_ADMIN_EMAIL ||
            existingTarget?.parsedRole == SomitiRole.ADMIN ||
            normalizedLinkedEmail == BOOTSTRAPPED_ADMIN_EMAIL
        if (targetIsSuperAdminRecord) {
            require(callerIsSuperAdmin) { "সুপার অ্যাডমিনের তথ্য শুধুমাত্র সুপার অ্যাডমিন পরিবর্তন করতে পারবেন।" }
        }
        if (role == SomitiRole.ADMIN) {
            require(callerIsSuperAdmin && normalizedLinkedEmail == BOOTSTRAPPED_ADMIN_EMAIL) {
                "অন্য কোনো অ্যাকাউন্টকে সুপার অ্যাডমিন হিসেবে নির্ধারণ করা যাবে না।"
            }
        }
        if (role == SomitiRole.PRESIDENT) {
            require(callerIsSuperAdmin) { "সভাপতি পদবী শুধুমাত্র সুপার অ্যাডমিন নির্ধারণ করতে পারবেন।" }
        }
        val isSoleSuperAdminEmail = normalizedLinkedEmail == BOOTSTRAPPED_ADMIN_EMAIL ||
            existingTarget?.linkedEmail == BOOTSTRAPPED_ADMIN_EMAIL
        val enforcedRole = if (isSoleSuperAdminEmail) SomitiRole.ADMIN else role.takeIf { it != SomitiRole.ADMIN } ?: SomitiRole.MEMBER
        val enforcedStatus = if (isSoleSuperAdminEmail) MemberStatus.APPROVED else status

        val duplicateEmail = existingMembers.firstOrNull {
            it.id != targetId &&
                normalizedLinkedEmail != null &&
                it.linkedEmail == normalizedLinkedEmail
        }
        require(duplicateEmail == null) {
            "এই ইমেইলটি ইতিমধ্যে অন্য সদস্যের (${duplicateEmail?.name}) নামে নিবন্ধিত।"
        }

        val duplicatePhone = existingMembers.firstOrNull {
            it.id != targetId &&
                normalizedLinkedPhone != null &&
                it.linkedPhone == normalizedLinkedPhone
        }
        require(duplicatePhone == null) {
            "এই মোবাইল নম্বরটি ইতিমধ্যে অন্য সদস্যের (${duplicatePhone?.name}) নামে নিবন্ধিত।"
        }

        val finalCode = memberCode.trim().ifBlank { targetId }
        val updatedList = existingMembers.toMutableList()
        val draftMember = SomitiMember(
            id = targetId,
            ownerUid = BOOTSTRAPPED_ADMIN_UID,
            memberCode = finalCode,
            name = cleanName,
            phone = cleanPhone.take(30),
            linkedPhone = normalizedLinkedPhone,
            email = cleanEmail.take(150),
            linkedEmail = normalizedLinkedEmail,
            role = enforcedRole.wireValue,
            status = enforcedStatus.wireValue,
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
                "ownerUid" to BOOTSTRAPPED_ADMIN_UID,
                "memberCode" to draftMember.memberCode,
                "name" to draftMember.name,
                "phone" to draftMember.phone,
                "email" to draftMember.email,
                "role" to draftMember.role,
                "status" to draftMember.status,
                "monthlyFee" to draftMember.monthlyFee,
                "totalExpected" to draftMember.totalExpected,
                "address" to draftMember.address,
                "adminPresidentPhones" to acl.adminPresidentPhones,
                "officialPhones" to acl.officialPhones,
                "adminPresidentEmails" to acl.adminPresidentEmails,
                "officialEmails" to acl.officialEmails,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (normalizedLinkedPhone != null) payload["linkedPhone"] = normalizedLinkedPhone
            if (normalizedLinkedEmail != null) payload["linkedEmail"] = normalizedLinkedEmail
            batchOps += { b -> b.set(memberRef, payload) }
        } else {
            val updates = hashMapOf<String, Any>(
                "memberCode" to draftMember.memberCode,
                "name" to draftMember.name,
                "phone" to draftMember.phone,
                "linkedPhone" to (normalizedLinkedPhone ?: FieldValue.delete()),
                "email" to draftMember.email,
                "linkedEmail" to (normalizedLinkedEmail ?: FieldValue.delete()),
                "role" to draftMember.role,
                "status" to draftMember.status,
                "monthlyFee" to draftMember.monthlyFee,
                "totalExpected" to draftMember.totalExpected,
                "address" to draftMember.address,
                "adminPresidentPhones" to acl.adminPresidentPhones,
                "officialPhones" to acl.officialPhones,
                "adminPresidentEmails" to acl.adminPresidentEmails,
                "officialEmails" to acl.officialEmails,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            batchOps += { b -> b.update(memberRef, updates) }
        }

        appendAclSyncOps(
            somitiId = somitiId,
            acl = acl,
            existingMembers = existingMembers,
            excludeMemberId = targetId,
            updatedMemberForPayments = if (editMemberId != null) draftMember else null,
            batchOps = batchOps,
        )
        try {
            commitInBatches(batchOps)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(
                e,
                if (editMemberId == null) OperationType.CREATE else OperationType.UPDATE,
                "somitis/$somitiId/members/$targetId",
            )
        }
    }

    suspend fun toggleMemberStatus(
        somitiId: String,
        somiti: Somiti,
        existingMembers: List<SomitiMember>,
        member: SomitiMember,
    ): Result<Unit> = runSuspendCatching {
        require(member.linkedEmail != BOOTSTRAPPED_ADMIN_EMAIL && member.parsedRole != SomitiRole.ADMIN) {
            "সুপার অ্যাডমিনের সদস্যপদ স্থগিত করা যাবে না।"
        }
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
                    "adminPresidentEmails" to acl.adminPresidentEmails,
                    "officialEmails" to acl.officialEmails,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        appendAclSyncOps(
            somitiId = somitiId,
            acl = acl,
            existingMembers = existingMembers,
            excludeMemberId = member.id,
            updatedMemberForPayments = null,
            batchOps = batchOps,
        )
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
        val targetMember = existingMembers.firstOrNull { it.id == memberId }
        require(targetMember?.linkedEmail != BOOTSTRAPPED_ADMIN_EMAIL && targetMember?.parsedRole != SomitiRole.ADMIN) {
            "সুপার অ্যাডমিনকে সদস্য তালিকা থেকে মুছে ফেলা যাবে না।"
        }
        val remaining = existingMembers.filterNot { it.id == memberId }
        val acl = computeAclLists(remaining, somiti)
        val batchOps = mutableListOf<(WriteBatch) -> Unit>()
        batchOps += { b -> b.delete(membersCol(somitiId).document(memberId)) }
        appendAclSyncOps(
            somitiId = somitiId,
            acl = acl,
            existingMembers = existingMembers,
            excludeMemberId = memberId,
            updatedMemberForPayments = null,
            batchOps = batchOps,
        )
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
        val linkedEmail = member.linkedEmail?.takeIf { isValidEmail(it) }
        val ref = paymentsCol(somitiId).document(targetId)

        try {
            if (editPaymentId == null) {
                val payload = hashMapOf<String, Any>(
                    "ownerUid" to BOOTSTRAPPED_ADMIN_UID,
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
                    "adminPresidentEmails" to somiti.adminPresidentEmails,
                    "officialEmails" to somiti.officialEmails,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (linkedPhone != null) payload["memberLinkedPhone"] = linkedPhone
                if (linkedEmail != null) payload["memberLinkedEmail"] = linkedEmail
                ref.set(payload).await()
            } else {
                val updates = hashMapOf<String, Any>(
                    "memberId" to member.id,
                    "memberName" to member.name.take(100),
                    "memberLinkedPhone" to (linkedPhone ?: FieldValue.delete()),
                    "memberLinkedEmail" to (linkedEmail ?: FieldValue.delete()),
                    "amount" to amount,
                    "monthLabel" to cleanMonth.take(100),
                    "method" to method.trim().ifBlank { "নগদ (Cash)" }.take(60),
                    "paymentDate" to paymentDate.trim().ifBlank { todayIsoDate() }.take(30),
                    "note" to note.trim().take(200),
                    "collector" to collectorName.trim().ifBlank { "সমিতি কর্মকর্তা" }.take(120),
                    "adminPresidentPhones" to somiti.adminPresidentPhones,
                    "officialPhones" to somiti.officialPhones,
                    "adminPresidentEmails" to somiti.adminPresidentEmails,
                    "officialEmails" to somiti.officialEmails,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.update(updates).await()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(
                e,
                if (editPaymentId == null) OperationType.CREATE else OperationType.UPDATE,
                "somitis/$somitiId/payments/$targetId",
            )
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
        val audienceEmails = somiti.memberEmails.distinct().take(50)

        try {
            if (editNoticeId == null) {
                val payload = mapOf(
                    "ownerUid" to BOOTSTRAPPED_ADMIN_UID,
                    "title" to cleanTitle.take(150),
                    "body" to cleanBody.take(1500),
                    "noticeDate" to noticeDate.trim().ifBlank { todayIsoDate() }.take(30),
                    "priority" to priority.wireValue,
                    "author" to authorName.trim().ifBlank { "সমিতি কর্তৃপক্ষ" }.take(120),
                    "adminPresidentPhones" to somiti.adminPresidentPhones,
                    "officialPhones" to somiti.officialPhones,
                    "audiencePhones" to audiencePhones,
                    "adminPresidentEmails" to somiti.adminPresidentEmails,
                    "officialEmails" to somiti.officialEmails,
                    "audienceEmails" to audienceEmails,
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
                    "adminPresidentEmails" to somiti.adminPresidentEmails,
                    "officialEmails" to somiti.officialEmails,
                    "audienceEmails" to audienceEmails,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.update(updates).await()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: FirebaseFirestoreException) {
            reportAndWrap(
                e,
                if (editNoticeId == null) OperationType.CREATE else OperationType.UPDATE,
                "somitis/$somitiId/notices/$targetId",
            )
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
        require(isCurrentUserVerifiedSuperAdmin()) {
            "শুধুমাত্র সুপার অ্যাডমিন সমিতির সেটিংস পরিবর্তন করতে পারবেন।"
        }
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
        require(isSuperAdmin(user.uid, user.email.orEmpty(), user.isEmailVerified)) {
            "শুধুমাত্র সুপার অ্যাডমিন নমুনা ডাটা রিসেট করতে পারবেন।"
        }
        val normalizedEmail = normalizeEmail(user.email.orEmpty()).takeIf { isValidEmail(it) }.orEmpty()
        val normalizedPhone = normalizeBdPhoneE164(user.phoneNumber.orEmpty()).takeIf { isValidE164Phone(it) }.orEmpty()
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "সুপার অ্যাডমিন"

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
                ownerUid = BOOTSTRAPPED_ADMIN_UID,
                creatorEmail = normalizedEmail,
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
        email: String,
        phoneNumber: String,
        displayName: String,
        activeSomitiId: String,
        role: String,
        canUpdateInPlace: Boolean,
    ) {
        if (!canUpdateInPlace) {
            userDoc(uid).set(
                mapOf(
                    "userId" to uid,
                    "email" to email.take(150),
                    "phoneNumber" to phoneNumber.take(40),
                    "displayName" to displayName.take(100),
                    "activeSomitiId" to activeSomitiId,
                    "role" to role,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } else {
            userDoc(uid).update(
                mapOf(
                    "email" to email.take(150),
                    "phoneNumber" to phoneNumber.take(40),
                    "displayName" to displayName.take(100),
                    "activeSomitiId" to activeSomitiId,
                    "role" to role,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }
    }

    private suspend fun findMemberByAccount(
        somitiId: String,
        normalizedEmail: String,
        normalizedPhone: String,
    ): SomitiMember? {
        if (normalizedEmail.isNotBlank()) {
            val snap = try {
                membersCol(somitiId)
                    .whereEqualTo("linkedEmail", normalizedEmail)
                    .limit(1)
                    .get()
                    .await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: FirebaseFirestoreException) {
                null
            }
            val found = snap?.documents?.firstOrNull()?.toObject(
                SomitiMember::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            if (found != null) return found
        }

        if (normalizedPhone.isNotBlank()) {
            val snap = try {
                membersCol(somitiId)
                    .whereEqualTo("linkedPhone", normalizedPhone)
                    .limit(1)
                    .get()
                    .await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: FirebaseFirestoreException) {
                null
            }
            return snap?.documents?.firstOrNull()?.toObject(
                SomitiMember::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
        }
        return null
    }

    /**
     * Automatically repairs any previously misassigned admin roles, wrong ownerUid,
     * or stale ACL lists inside bondhu_mohol whenever the sole verified Super Admin logs in.
     */
    private suspend fun repairBondhuMoholAndSuperAdmin(
        somitiId: String,
        superAdminEmail: String,
        superAdminPhone: String,
    ) {
        val somitiSnap = somitiDoc(somitiId).get().await()
        val somiti = somitiSnap.toObject(Somiti::class.java) ?: return
        val membersSnap = membersCol(somitiId).get().await()
        val rawMembers = membersSnap.documents.mapNotNull {
            it.toObject(SomitiMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

        val superAdminMemberDocId = rawMembers.firstOrNull {
            it.linkedEmail == BOOTSTRAPPED_ADMIN_EMAIL
        }?.id ?: rawMembers.firstOrNull {
            it.id == "M-100" && (it.linkedEmail.isNullOrBlank() || it.parsedRole == SomitiRole.ADMIN)
        }?.id

        var hasAnyRepair = somiti.ownerUid != BOOTSTRAPPED_ADMIN_UID
        val validPhone = superAdminPhone.takeIf { it.length in 8..30 && isValidE164Phone(it) }
        val repairedMembersMutable = rawMembers.map { m ->
            val isSuperAdminDoc = m.id == superAdminMemberDocId
            if (isSuperAdminDoc) {
                val updatedEmail = if (superAdminEmail.isNotBlank()) superAdminEmail else BOOTSTRAPPED_ADMIN_EMAIL
                if (m.ownerUid != BOOTSTRAPPED_ADMIN_UID ||
                    m.parsedRole != SomitiRole.ADMIN ||
                    m.parsedStatus != MemberStatus.APPROVED ||
                    m.linkedEmail != updatedEmail
                ) {
                    hasAnyRepair = true
                }
                m.copy(
                    ownerUid = BOOTSTRAPPED_ADMIN_UID,
                    email = updatedEmail,
                    linkedEmail = updatedEmail,
                    phone = validPhone ?: m.phone,
                    linkedPhone = validPhone ?: m.linkedPhone,
                    role = SomitiRole.ADMIN.wireValue,
                    status = MemberStatus.APPROVED.wireValue,
                )
            } else {
                // Demote any other account that was wrongly assigned ADMIN previously
                val fixedRole = if (m.parsedRole == SomitiRole.ADMIN) {
                    hasAnyRepair = true
                    SomitiRole.MEMBER.wireValue
                } else {
                    m.role
                }
                if (m.ownerUid != BOOTSTRAPPED_ADMIN_UID) {
                    hasAnyRepair = true
                }
                m.copy(ownerUid = BOOTSTRAPPED_ADMIN_UID, role = fixedRole)
            }
        }.toMutableList()

        val createdSuperAdminDoc = if (superAdminMemberDocId == null) {
            hasAnyRepair = true
            val newDocId = if (rawMembers.none { it.id == "M-100" }) "M-100" else "ADMIN-SUPER"
            val adminEmail = superAdminEmail.ifBlank { BOOTSTRAPPED_ADMIN_EMAIL }
            val newAdmin = SomitiMember(
                id = newDocId,
                ownerUid = BOOTSTRAPPED_ADMIN_UID,
                memberCode = "ADMIN-01",
                name = "সুপার অ্যাডমিন",
                phone = validPhone ?: "01700000000",
                linkedPhone = validPhone,
                email = adminEmail,
                linkedEmail = adminEmail,
                role = SomitiRole.ADMIN.wireValue,
                status = MemberStatus.APPROVED.wireValue,
                monthlyFee = 500L,
                totalExpected = 6000L,
                address = "ময়মনসিংহ",
            )
            repairedMembersMutable.add(newAdmin)
            newAdmin
        } else {
            null
        }
        val repairedMembers = repairedMembersMutable.toList()

        val acl = computeAclLists(repairedMembers, somiti)
        val aclChanged = somiti.adminPresidentEmails != acl.adminPresidentEmails ||
            somiti.officialEmails != acl.officialEmails ||
            somiti.memberEmails != acl.memberEmails ||
            somiti.adminPresidentPhones != acl.adminPresidentPhones ||
            somiti.officialPhones != acl.officialPhones ||
            somiti.memberPhones != acl.memberPhones

        if (!hasAnyRepair && !aclChanged) return

        val batchOps = mutableListOf<(WriteBatch) -> Unit>()
        batchOps += { b ->
            b.update(
                somitiDoc(somitiId),
                mapOf(
                    "ownerUid" to BOOTSTRAPPED_ADMIN_UID,
                    "adminPresidentPhones" to acl.adminPresidentPhones,
                    "officialPhones" to acl.officialPhones,
                    "memberPhones" to acl.memberPhones,
                    "adminPresidentEmails" to acl.adminPresidentEmails,
                    "officialEmails" to acl.officialEmails,
                    "memberEmails" to acl.memberEmails,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }

        repairedMembers.forEach { m ->
            if (createdSuperAdminDoc != null && m.id == createdSuperAdminDoc.id) {
                val payload = hashMapOf<String, Any>(
                    "ownerUid" to BOOTSTRAPPED_ADMIN_UID,
                    "memberCode" to m.memberCode,
                    "name" to m.name,
                    "phone" to m.phone,
                    "email" to m.email,
                    "role" to m.role,
                    "status" to m.status,
                    "monthlyFee" to m.monthlyFee,
                    "totalExpected" to m.totalExpected,
                    "address" to m.address,
                    "adminPresidentPhones" to acl.adminPresidentPhones,
                    "officialPhones" to acl.officialPhones,
                    "adminPresidentEmails" to acl.adminPresidentEmails,
                    "officialEmails" to acl.officialEmails,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                m.linkedEmail?.let { payload["linkedEmail"] = it }
                m.linkedPhone?.let { payload["linkedPhone"] = it }
                batchOps += { b -> b.set(membersCol(somitiId).document(m.id), payload) }
            } else {
                val updates = hashMapOf<String, Any>(
                    "ownerUid" to BOOTSTRAPPED_ADMIN_UID,
                    "role" to m.role,
                    "status" to m.status,
                    "email" to m.email,
                    "adminPresidentPhones" to acl.adminPresidentPhones,
                    "officialPhones" to acl.officialPhones,
                    "adminPresidentEmails" to acl.adminPresidentEmails,
                    "officialEmails" to acl.officialEmails,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                m.linkedEmail?.let { updates["linkedEmail"] = it }
                m.linkedPhone?.let { updates["linkedPhone"] = it }
                batchOps += { b -> b.update(membersCol(somitiId).document(m.id), updates) }
            }
        }

        val paymentsSnap = paymentsCol(somitiId).get().await()
        paymentsSnap.documents.forEach { d ->
            batchOps += { b ->
                b.update(
                    d.reference,
                    mapOf(
                        "ownerUid" to BOOTSTRAPPED_ADMIN_UID,
                        "adminPresidentPhones" to acl.adminPresidentPhones,
                        "officialPhones" to acl.officialPhones,
                        "adminPresidentEmails" to acl.adminPresidentEmails,
                        "officialEmails" to acl.officialEmails,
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
                        "ownerUid" to BOOTSTRAPPED_ADMIN_UID,
                        "adminPresidentPhones" to acl.adminPresidentPhones,
                        "officialPhones" to acl.officialPhones,
                        "audiencePhones" to acl.audiencePhones,
                        "adminPresidentEmails" to acl.adminPresidentEmails,
                        "officialEmails" to acl.officialEmails,
                        "audienceEmails" to acl.audienceEmails,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
        }

        commitInBatches(batchOps)
    }

    private suspend fun seedSomitiData(
        somitiId: String,
        ownerUid: String,
        creatorEmail: String,
        creatorPhone: String,
        creatorName: String,
        includeSampleData: Boolean,
        committeeNameOverride: String = "",
    ) {
        val validCreatorEmail = creatorEmail.takeIf { isValidEmail(it) }
        val validCreatorPhone = creatorPhone.takeIf { it.length in 8..30 && isValidE164Phone(it) }
        val finalCommitteeName = committeeNameOverride.trim()
            .ifBlank { "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি" }
            .take(100)

        val members = if (includeSampleData) {
            SAMPLE_MEMBERS.mapIndexed { index, seed ->
                val resolvedPhone = if (index == 0 && validCreatorPhone != null) validCreatorPhone else seed.phone
                val resolvedEmail = if (index == 0 && validCreatorEmail != null) validCreatorEmail else ""
                val linkedPhone = normalizeBdPhoneE164(resolvedPhone).takeIf { it.length in 8..30 && isValidE164Phone(it) }
                val linkedEmail = resolvedEmail.takeIf { isValidEmail(it) }
                SomitiMember(
                    id = seed.id,
                    ownerUid = ownerUid,
                    memberCode = seed.memberCode,
                    name = if (index == 0 && creatorName.isNotBlank() && !creatorName.contains("@")) creatorName else seed.name,
                    phone = resolvedPhone,
                    linkedPhone = linkedPhone,
                    email = resolvedEmail,
                    linkedEmail = linkedEmail,
                    role = seed.role.wireValue,
                    status = seed.status.wireValue,
                    monthlyFee = seed.monthlyFee,
                    totalExpected = seed.totalExpected,
                    address = seed.address,
                )
            }
        } else {
            listOf(
                SomitiMember(
                    id = "M-100",
                    ownerUid = ownerUid,
                    memberCode = "ADMIN-01",
                    name = creatorName.ifBlank { "সমিতি অ্যাডমিন" },
                    phone = validCreatorPhone ?: "01700000000",
                    linkedPhone = validCreatorPhone,
                    email = validCreatorEmail ?: "",
                    linkedEmail = validCreatorEmail,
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

        val adminPresidentEmails = (members
            .filter { it.parsedRole == SomitiRole.ADMIN || it.parsedRole == SomitiRole.PRESIDENT }
            .mapNotNull { it.linkedEmail } + listOfNotNull(validCreatorEmail))
            .distinct()
            .take(5)
        val officialEmails = (members
            .filter { it.parsedRole.isOfficial }
            .mapNotNull { it.linkedEmail } + adminPresidentEmails)
            .distinct()
            .take(10)
        val memberEmails = (members.mapNotNull { it.linkedEmail } + officialEmails)
            .distinct()
            .take(50)

        val batchOps = mutableListOf<(WriteBatch) -> Unit>()
        batchOps += { b ->
            b.set(
                somitiDoc(somitiId),
                mapOf(
                    "ownerUid" to ownerUid,
                    "committeeName" to finalCommitteeName,
                    "tagline" to "ফুলপুর, ময়মনসিংহ • ❤️ বন্ধুত্বের বন্ধন অটুট থাকুক সারা জীবন ❤️",
                    "defaultMonthlyFee" to 500L,
                    "tickerBanner" to "আগামী শুক্রবার বিকাল ৪টায় মাসিক সাধারণ সভা ও চাঁদা সংগ্রহ অনুষ্ঠিত হবে।",
                    "adminPresidentPhones" to adminPresidentPhones,
                    "officialPhones" to officialPhones,
                    "memberPhones" to memberPhones,
                    "adminPresidentEmails" to adminPresidentEmails,
                    "officialEmails" to officialEmails,
                    "memberEmails" to memberEmails,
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
                "email" to m.email,
                "role" to m.role,
                "status" to m.status,
                "monthlyFee" to m.monthlyFee,
                "totalExpected" to m.totalExpected,
                "address" to m.address,
                "adminPresidentPhones" to adminPresidentPhones,
                "officialPhones" to officialPhones,
                "adminPresidentEmails" to adminPresidentEmails,
                "officialEmails" to officialEmails,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            m.linkedPhone?.let { payload["linkedPhone"] = it }
            m.linkedEmail?.let { payload["linkedEmail"] = it }
            batchOps += { b -> b.set(membersCol(somitiId).document(m.id), payload) }
        }

        if (includeSampleData) {
            val memberById = members.associateBy { it.id }
            SAMPLE_PAYMENTS.forEach { p ->
                val targetMember = memberById[p.memberId]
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
                    "adminPresidentEmails" to adminPresidentEmails,
                    "officialEmails" to officialEmails,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                targetMember?.linkedPhone?.let { payload["memberLinkedPhone"] = it }
                targetMember?.linkedEmail?.let { payload["memberLinkedEmail"] = it }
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
                            "adminPresidentEmails" to adminPresidentEmails,
                            "officialEmails" to officialEmails,
                            "audienceEmails" to memberEmails,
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
        val adminPresidentEmails: List<String>,
        val officialEmails: List<String>,
        val memberEmails: List<String>,
        val audienceEmails: List<String>,
    )

    private fun computeAclLists(members: List<SomitiMember>, somiti: Somiti): AclLists {
        val approved = members.filter { it.parsedStatus == MemberStatus.APPROVED }

        val adminPresidentPhones = approved
            .filter { it.parsedRole == SomitiRole.ADMIN || it.parsedRole == SomitiRole.PRESIDENT }
            .mapNotNull { it.linkedPhone?.takeIf { p -> p.length in 8..30 } }
            .distinct()
            .take(10)

        val officialPhones = (approved
            .filter { it.parsedRole.isOfficial }
            .mapNotNull { it.linkedPhone?.takeIf { p -> p.length in 8..30 } } + adminPresidentPhones)
            .distinct()
            .take(25)

        val approvedMemberPhones = (approved
            .mapNotNull { it.linkedPhone?.takeIf { p -> p.length in 8..30 } } + officialPhones)
            .distinct()
            .take(500)

        val adminPresidentEmails = (approved
            .filter {
                (it.parsedRole == SomitiRole.ADMIN && it.linkedEmail == BOOTSTRAPPED_ADMIN_EMAIL) ||
                    it.parsedRole == SomitiRole.PRESIDENT
            }
            .mapNotNull { it.linkedEmail?.takeIf { e -> isValidEmail(e) } } +
            listOf(BOOTSTRAPPED_ADMIN_EMAIL))
            .distinct()
            .take(10)

        val officialEmails = (approved
            .filter { it.parsedRole.isOfficial && (it.parsedRole != SomitiRole.ADMIN || it.linkedEmail == BOOTSTRAPPED_ADMIN_EMAIL) }
            .mapNotNull { it.linkedEmail?.takeIf { e -> isValidEmail(e) } } + adminPresidentEmails)
            .distinct()
            .take(25)

        val approvedMemberEmails = (approved
            .mapNotNull { it.linkedEmail?.takeIf { e -> isValidEmail(e) } } + officialEmails)
            .distinct()
            .take(500)

        return AclLists(
            adminPresidentPhones = adminPresidentPhones,
            officialPhones = officialPhones,
            memberPhones = approvedMemberPhones,
            audiencePhones = approvedMemberPhones,
            adminPresidentEmails = adminPresidentEmails,
            officialEmails = officialEmails,
            memberEmails = approvedMemberEmails,
            audienceEmails = approvedMemberEmails,
        )
    }

    private suspend fun appendAclSyncOps(
        somitiId: String,
        acl: AclLists,
        existingMembers: List<SomitiMember>,
        excludeMemberId: String?,
        updatedMemberForPayments: SomitiMember?,
        batchOps: MutableList<(WriteBatch) -> Unit>,
    ) {
        batchOps += { b ->
            b.update(
                somitiDoc(somitiId),
                mapOf(
                    "adminPresidentPhones" to acl.adminPresidentPhones,
                    "officialPhones" to acl.officialPhones,
                    "memberPhones" to acl.memberPhones,
                    "adminPresidentEmails" to acl.adminPresidentEmails,
                    "officialEmails" to acl.officialEmails,
                    "memberEmails" to acl.memberEmails,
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
                        "adminPresidentEmails" to acl.adminPresidentEmails,
                        "officialEmails" to acl.officialEmails,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
        }
        val paymentsSnap = paymentsCol(somitiId).get().await()
        paymentsSnap.documents.forEach { d ->
            val updates = hashMapOf<String, Any>(
                "adminPresidentPhones" to acl.adminPresidentPhones,
                "officialPhones" to acl.officialPhones,
                "adminPresidentEmails" to acl.adminPresidentEmails,
                "officialEmails" to acl.officialEmails,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (updatedMemberForPayments != null && d.getString("memberId") == updatedMemberForPayments.id) {
                updates["memberName"] = updatedMemberForPayments.name.take(100)
                updates["memberLinkedPhone"] = updatedMemberForPayments.linkedPhone ?: FieldValue.delete()
                updates["memberLinkedEmail"] = updatedMemberForPayments.linkedEmail ?: FieldValue.delete()
            }
            batchOps += { b -> b.update(d.reference, updates) }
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
                        "adminPresidentEmails" to acl.adminPresidentEmails,
                        "officialEmails" to acl.officialEmails,
                        "audienceEmails" to acl.audienceEmails,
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
        const val BOOTSTRAPPED_ADMIN_EMAIL = "mdhasanmahmudkhan99@gmail.com"
        const val SUPER_ADMIN_USER_ROLE = "super_admin"
        const val DEFAULT_USER_ROLE = "member"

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
