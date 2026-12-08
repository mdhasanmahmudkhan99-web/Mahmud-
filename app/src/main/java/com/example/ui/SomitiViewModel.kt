package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.MemberFinancialStats
import com.example.data.model.MemberStatus
import com.example.data.model.NoticePriority
import com.example.data.model.Somiti
import com.example.data.model.SomitiMember
import com.example.data.model.SomitiNotice
import com.example.data.model.SomitiPayment
import com.example.data.model.SomitiRole
import com.example.data.repository.SomitiRepository
import com.example.data.repository.WorkspaceResolution
import com.example.util.friendlyFirestoreMessage
import com.example.util.normalizeBdPhoneE164
import com.example.util.normalizeEmail
import com.example.util.todayIsoDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SomitiTab(val labelMember: String, val labelOfficial: String) {
    DASHBOARD("ড্যাশবোর্ড", "ড্যাশবোর্ড"),
    MEMBERS("সদস্য তালিকা", "সদস্য তালিকা"),
    PAYMENTS("জমা ও হিসাব", "চাঁদা ও হিসাব"),
    NOTICES("নোটিশ বোর্ড", "নোটিশ"),
    SETTINGS("অ্যাপ কন্ট্রোল", "অ্যাপ কন্ট্রোল"),
}

sealed interface SomitiUiState {
    data object Loading : SomitiUiState
    data class Suspended(val memberName: String, val somitiName: String) : SomitiUiState
    data class NeedsOnboarding(
        val accountEmail: String,
        val phoneNumber: String,
        val displayName: String,
        val personalSomitiId: String,
    ) : SomitiUiState
    data class Error(val message: String) : SomitiUiState
    data class Ready(
        val somiti: Somiti,
        val actualRole: SomitiRole,
        val effectiveRole: SomitiRole,
        val canPreviewRoles: Boolean,
        val currentMember: SomitiMember?,
        val members: List<SomitiMember>,
        val payments: List<SomitiPayment>,
        val notices: List<SomitiNotice>,
    ) : SomitiUiState
}

private sealed interface WorkspaceState {
    data object Loading : WorkspaceState
    data class Resolved(val resolution: WorkspaceResolution) : WorkspaceState
    data class Failed(val message: String) : WorkspaceState
}

class SomitiViewModel(
    private val repository: SomitiRepository,
    private val currentUid: String,
    rawEmail: String,
    rawPhone: String,
    private val isEmailVerified: Boolean,
    private val currentDisplayName: String,
) : ViewModel() {

    private val currentEmail: String = normalizeEmail(rawEmail)
    private val currentPhone: String = normalizeBdPhoneE164(rawPhone)
    private val isVerifiedSuperAdmin: Boolean =
        repository.isSuperAdmin(currentUid, currentEmail, isEmailVerified)

    private val _workspaceState = MutableStateFlow<WorkspaceState>(WorkspaceState.Loading)
    private val _previewRoleOverride = MutableStateFlow<SomitiRole?>(null)
    private val _activeTab = MutableStateFlow(SomitiTab.DASHBOARD)
    private var hasAttemptedPermissionRecovery = false
    val activeTab: StateFlow<SomitiTab> = _activeTab.asStateFlow()

    private val _memberSearch = MutableStateFlow("")
    val memberSearch: StateFlow<String> = _memberSearch.asStateFlow()

    private val _memberFilter = MutableStateFlow("all")
    val memberFilter: StateFlow<String> = _memberFilter.asStateFlow()

    private val _paymentMemberFilter = MutableStateFlow("all")
    val paymentMemberFilter: StateFlow<String> = _paymentMemberFilter.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<SomitiUiState> = _workspaceState
        .flatMapLatest { ws ->
            when (ws) {
                WorkspaceState.Loading -> flowOf(SomitiUiState.Loading)
                is WorkspaceState.Failed -> flowOf(SomitiUiState.Error(ws.message))
                is WorkspaceState.Resolved -> when (val resolution = ws.resolution) {
                    is WorkspaceResolution.Suspended -> flowOf(
                        SomitiUiState.Suspended(
                            memberName = resolution.memberName,
                            somitiName = "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
                        )
                    )

                    is WorkspaceResolution.NeedsOnboarding -> flowOf(
                        SomitiUiState.NeedsOnboarding(
                            accountEmail = resolution.accountEmail,
                            phoneNumber = resolution.phoneNumber,
                            displayName = currentDisplayName,
                            personalSomitiId = resolution.personalSomitiId,
                        )
                    )

                    is WorkspaceResolution.Ready -> observeReadyWorkspace(resolution)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = SomitiUiState.Loading,
        )

    init {
        refreshWorkspace()
    }

    private fun isPermissionDeniedError(error: Throwable): Boolean {
        val firestoreException = generateSequence(error) { it.cause }
            .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
            .firstOrNull()
        return firestoreException?.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
    }

    private fun recoverFromPermissionDenied() {
        if (hasAttemptedPermissionRecovery) return
        hasAttemptedPermissionRecovery = true
        viewModelScope.launch {
            try {
                val res = repository.resolveWorkspaceForUser(
                    uid = currentUid,
                    rawEmail = currentEmail,
                    rawPhone = currentPhone,
                    isEmailVerified = isEmailVerified,
                    displayName = currentDisplayName,
                )
                if (res !is WorkspaceResolution.Ready) {
                    _workspaceState.value = WorkspaceState.Resolved(res)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep existing Error state from observer if recovery check itself fails
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeReadyWorkspace(
        resolution: WorkspaceResolution.Ready,
    ) = repository.observeSomiti(resolution.somitiId)
        .map<Somiti?, Result<Somiti?>> { Result.success(it) }
        .catch { emit(Result.failure(it)) }
        .flatMapLatest { somitiResult ->
            val somitiError = somitiResult.exceptionOrNull()
            if (somitiError != null) {
                if (isPermissionDeniedError(somitiError)) {
                    recoverFromPermissionDenied()
                }
                return@flatMapLatest flowOf(SomitiUiState.Error(friendlyFirestoreMessage(somitiError)))
            }
            val somiti = somitiResult.getOrNull()
                ?: return@flatMapLatest flowOf(SomitiUiState.Error("সমিতির তথ্য খুঁজে পাওয়া যায়নি।"))

            val membersFlow = repository.observeMembers(resolution.somitiId, somiti, currentEmail, currentPhone, currentUid, isEmailVerified)
                .map<List<SomitiMember>, Result<List<SomitiMember>>> { Result.success(it) }
                .catch { emit(Result.failure(it)) }

            val paymentsFlow = repository.observePayments(resolution.somitiId, somiti, currentEmail, currentPhone, currentUid, isEmailVerified)
                .map<List<SomitiPayment>, Result<List<SomitiPayment>>> { Result.success(it) }
                .catch { emit(Result.failure(it)) }

            val noticesFlow = repository.observeNotices(resolution.somitiId, somiti, currentEmail, currentPhone, currentUid, isEmailVerified)
                .map<List<SomitiNotice>, Result<List<SomitiNotice>>> { Result.success(it) }
                .catch { emit(Result.failure(it)) }

            combine(membersFlow, paymentsFlow, noticesFlow, _previewRoleOverride) { mRes, pRes, nRes, previewOverride ->
                val firstErr = mRes.exceptionOrNull() ?: pRes.exceptionOrNull() ?: nRes.exceptionOrNull()
                if (firstErr != null) {
                    if (isPermissionDeniedError(firstErr)) {
                        recoverFromPermissionDenied()
                    }
                    return@combine SomitiUiState.Error(friendlyFirestoreMessage(firstErr))
                }

                val members = mRes.getOrDefault(emptyList())
                val payments = pRes.getOrDefault(emptyList())
                val notices = nRes.getOrDefault(emptyList())

                val currentMember = members.firstOrNull {
                    (currentEmail.isNotBlank() && it.linkedEmail == currentEmail) ||
                        (currentPhone.isNotBlank() && it.linkedPhone == currentPhone)
                } ?: resolution.currentMember

                if (currentMember?.parsedStatus == MemberStatus.INACTIVE) {
                    return@combine SomitiUiState.Suspended(
                        memberName = currentMember.name,
                        somitiName = somiti.committeeName,
                    )
                }

                val actualRole = if (isVerifiedSuperAdmin) {
                    SomitiRole.ADMIN
                } else {
                    when (val memberRole = currentMember?.parsedRole ?: SomitiRole.MEMBER) {
                        SomitiRole.ADMIN -> SomitiRole.MEMBER
                        else -> memberRole
                    }
                }

                val canPreview = isVerifiedSuperAdmin && actualRole == SomitiRole.ADMIN
                val effectiveRole = if (canPreview && previewOverride != null) previewOverride else actualRole

                SomitiUiState.Ready(
                    somiti = somiti,
                    actualRole = actualRole,
                    effectiveRole = effectiveRole,
                    canPreviewRoles = canPreview,
                    currentMember = currentMember,
                    members = members,
                    payments = payments,
                    notices = notices,
                )
            }
        }

    fun refreshWorkspace() {
        hasAttemptedPermissionRecovery = false
        viewModelScope.launch {
            _workspaceState.value = WorkspaceState.Loading
            try {
                val res = repository.resolveWorkspaceForUser(
                    uid = currentUid,
                    rawEmail = currentEmail,
                    rawPhone = currentPhone,
                    isEmailVerified = isEmailVerified,
                    displayName = currentDisplayName,
                )
                _workspaceState.value = WorkspaceState.Resolved(res)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _workspaceState.value = WorkspaceState.Failed(friendlyFirestoreMessage(t))
            }
        }
    }

    fun createPersonalWorkspace(
        loadSampleData: Boolean,
        ownerName: String = "",
        committeeName: String = "",
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createPersonalWorkspace(
                includeSampleData = loadSampleData,
                customOwnerName = ownerName,
                customCommitteeName = committeeName,
            )
            _isBusy.value = false
            if (result.isSuccess) {
                _toastEvents.tryEmit("আপনার সমিতি ওয়ার্কস্পেস তৈরি হয়েছে।")
                refreshWorkspace()
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "সমিতি তৈরি ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
        }
    }

    fun selectTab(tab: SomitiTab) {
        if (tab == SomitiTab.SETTINGS && _previewRoleOverride.value != null) {
            _previewRoleOverride.value = null
        }
        _activeTab.value = tab
    }

    fun exitPreviewMode(openSettings: Boolean = true) {
        _previewRoleOverride.value = null
        if (openSettings) {
            _activeTab.value = SomitiTab.SETTINGS
        }
    }

    fun updateMemberSearch(query: String) {
        _memberSearch.value = query
    }

    fun updateMemberFilter(filter: String) {
        _memberFilter.value = filter
    }

    fun updatePaymentMemberFilter(memberId: String) {
        _paymentMemberFilter.value = memberId
    }

    fun setPreviewRole(role: SomitiRole?) {
        if (!isVerifiedSuperAdmin) {
            _previewRoleOverride.value = null
            return
        }
        _previewRoleOverride.value = role
        if (role == SomitiRole.MEMBER && _activeTab.value == SomitiTab.MEMBERS) {
            _activeTab.value = SomitiTab.DASHBOARD
        }
        if (role != null && role != SomitiRole.ADMIN && _activeTab.value == SomitiTab.SETTINGS) {
            _activeTab.value = SomitiTab.DASHBOARD
        }
    }

    fun saveMember(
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
        onSuccess: () -> Unit,
    ) {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveMember(
                somitiId = ready.somiti.id,
                somiti = ready.somiti,
                existingMembers = ready.members,
                editMemberId = editMemberId,
                memberCode = memberCode,
                name = name,
                phone = phone,
                email = email,
                role = role,
                status = status,
                monthlyFee = monthlyFee,
                totalExpected = totalExpected,
                address = address,
            )
            _isBusy.value = false
            if (result.isSuccess) {
                _toastEvents.tryEmit("সদস্যের তথ্য সংরক্ষণ করা হয়েছে।")
                onSuccess()
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "সদস্য সংরক্ষণ ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun toggleMemberStatus(member: SomitiMember) {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        viewModelScope.launch {
            val result = repository.toggleMemberStatus(
                somitiId = ready.somiti.id,
                somiti = ready.somiti,
                existingMembers = ready.members,
                member = member,
            )
            if (result.isSuccess) {
                _toastEvents.tryEmit("সদস্যের অবস্থা পরিবর্তন করা হয়েছে।")
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "অবস্থা পরিবর্তন ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun deleteMember(member: SomitiMember) {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        viewModelScope.launch {
            val result = repository.deleteMember(
                somitiId = ready.somiti.id,
                somiti = ready.somiti,
                existingMembers = ready.members,
                memberId = member.id,
            )
            if (result.isSuccess) {
                _toastEvents.tryEmit("সদস্য মুছে ফেলা হয়েছে।")
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "সদস্য মুছে ফেলা ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun savePayment(
        editPaymentId: String?,
        member: SomitiMember,
        amount: Long,
        paymentDate: String,
        monthLabel: String,
        method: String,
        note: String,
        onSuccess: () -> Unit,
    ) {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        val collector = ready.currentMember?.let {
            "${it.name} (${it.parsedRole.labelBn})"
        } ?: "কমিটি কর্মকর্তা"

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.savePayment(
                somitiId = ready.somiti.id,
                somiti = ready.somiti,
                editPaymentId = editPaymentId,
                member = member,
                amount = amount,
                paymentDate = paymentDate.ifBlank { todayIsoDate() },
                monthLabel = monthLabel,
                method = method,
                note = note,
                collectorName = collector,
            )
            _isBusy.value = false
            if (result.isSuccess) {
                _toastEvents.tryEmit("চাঁদা জমা সফলভাবে সংরক্ষণ করা হয়েছে।")
                onSuccess()
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "চাঁদা জমা সংরক্ষণ ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun deletePayment(payment: SomitiPayment) {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        viewModelScope.launch {
            val result = repository.deletePayment(ready.somiti.id, payment.id)
            if (result.isSuccess) {
                _toastEvents.tryEmit("লেনদেন মুছে ফেলা হয়েছে।")
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "লেনদেন মুছে ফেলা ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun saveNotice(
        editNoticeId: String?,
        title: String,
        body: String,
        priority: NoticePriority,
        onSuccess: () -> Unit,
    ) {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        val author = ready.currentMember?.let {
            "${it.name} (${it.parsedRole.labelBn})"
        } ?: "সমিতি কর্তৃপক্ষ"

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveNotice(
                somitiId = ready.somiti.id,
                somiti = ready.somiti,
                editNoticeId = editNoticeId,
                title = title,
                body = body,
                priority = priority,
                noticeDate = todayIsoDate(),
                authorName = author,
            )
            _isBusy.value = false
            if (result.isSuccess) {
                _toastEvents.tryEmit("নোটিশ প্রকাশিত হয়েছে।")
                onSuccess()
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "নোটিশ প্রকাশ ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun deleteNotice(notice: SomitiNotice) {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        viewModelScope.launch {
            val result = repository.deleteNotice(ready.somiti.id, notice.id)
            if (result.isSuccess) {
                _toastEvents.tryEmit("নোটিশ মুছে ফেলা হয়েছে।")
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "নোটিশ মুছে ফেলা ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun updateSettings(
        committeeName: String,
        tagline: String,
        defaultMonthlyFee: Long,
        tickerBanner: String,
    ) {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateSettings(
                somitiId = ready.somiti.id,
                committeeName = committeeName,
                tagline = tagline,
                defaultMonthlyFee = defaultMonthlyFee,
                tickerBanner = tickerBanner,
            )
            _isBusy.value = false
            if (result.isSuccess) {
                _toastEvents.tryEmit("সমিতির সেটিংস আপডেট হয়েছে।")
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "সেটিংস সংরক্ষণ ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun resetDemoData() {
        val ready = uiState.value as? SomitiUiState.Ready ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.resetWithSampleData(ready.somiti.id)
            _isBusy.value = false
            if (result.isSuccess) {
                _toastEvents.tryEmit("প্রাথমিক নমুনা ডাটা রিসেট করা হয়েছে।")
            } else {
                _toastEvents.tryEmit(
                    result.exceptionOrNull()?.message ?: "ডাটা রিসেট ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    fun computeMemberStats(member: SomitiMember, payments: List<SomitiPayment>): MemberFinancialStats {
        val paid = payments.filter { it.memberId == member.id || it.memberId == member.memberCode }
            .sumOf { it.amount }
        val expected = member.totalExpected
        val due = (expected - paid).coerceAtLeast(0L)
        return MemberFinancialStats(paid = paid, expected = expected, due = due)
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
