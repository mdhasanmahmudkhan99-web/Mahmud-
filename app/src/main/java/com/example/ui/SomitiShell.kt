package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.SomitiMember
import com.example.data.model.SomitiNotice
import com.example.data.model.SomitiPayment
import com.example.data.model.SomitiRole
import com.example.ui.screens.ConfirmActionDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DigitalReceiptDialog
import com.example.ui.screens.MemberEditorDialog
import com.example.ui.screens.MembersScreen
import com.example.ui.screens.NoticeEditorDialog
import com.example.ui.screens.NoticesScreen
import com.example.ui.screens.PaymentEditorDialog
import com.example.ui.screens.PaymentsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AdminPurple
import com.example.ui.theme.AdminPurpleSoft
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight

@Composable
fun SomitiShell(
    viewModel: SomitiViewModel,
    uiState: SomitiUiState,
    onSignOutClick: () -> Unit,
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val memberSearch by viewModel.memberSearch.collectAsStateWithLifecycle()
    val memberFilter by viewModel.memberFilter.collectAsStateWithLifecycle()
    val paymentMemberFilter by viewModel.paymentMemberFilter.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var showMemberDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<SomitiMember?>(null) }

    var showPaymentDialog by remember { mutableStateOf(false) }
    var editingPayment by remember { mutableStateOf<SomitiPayment?>(null) }

    var showNoticeDialog by remember { mutableStateOf(false) }
    var editingNotice by remember { mutableStateOf<SomitiNotice?>(null) }

    var receiptPayment by remember { mutableStateOf<SomitiPayment?>(null) }
    var confirmAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    if (activeTab != SomitiTab.DASHBOARD) {
        BackHandler { viewModel.selectTab(SomitiTab.DASHBOARD) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val state = uiState) {
            SomitiUiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = EmeraldPrimary)
                    Text("সমিতির তথ্য লোড হচ্ছে...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        is SomitiUiState.Suspended -> {
            StatusInfoScreen(
                title = "সদস্যপদ স্থগিত রয়েছে",
                message = "${state.memberName}, '${state.somitiName}'-এ আপনার সদস্যপদ বর্তমানে স্থগিত রয়েছে। অনুগ্রহ করে অ্যাডমিন বা সভাপতির সাথে যোগাযোগ করুন।",
                actionLabel = null,
                onAction = null,
                onSignOutClick = onSignOutClick,
            )
        }

        is SomitiUiState.NeedsOnboarding -> {
            OnboardingWorkspaceScreen(
                accountEmail = state.accountEmail,
                initialName = state.displayName,
                isBusy = isBusy,
                onCreateWithSampleClick = { ownerName, committeeName ->
                    viewModel.createPersonalWorkspace(
                        loadSampleData = true,
                        ownerName = ownerName,
                        committeeName = committeeName,
                    )
                },
                onCreateEmptyClick = { ownerName, committeeName ->
                    viewModel.createPersonalWorkspace(
                        loadSampleData = false,
                        ownerName = ownerName,
                        committeeName = committeeName,
                    )
                },
                onRefreshClick = viewModel::refreshWorkspace,
                onSignOutClick = onSignOutClick,
            )
        }

        is SomitiUiState.Error -> {
            StatusInfoScreen(
                title = "তথ্য লোড করা যায়নি",
                message = state.message,
                actionLabel = "পুনরায় চেষ্টা করুন",
                onAction = viewModel::refreshWorkspace,
                onSignOutClick = onSignOutClick,
            )
        }

        is SomitiUiState.Ready -> {
            val tabs = remember(state.effectiveRole, state.canPreviewRoles) {
                buildList {
                    add(SomitiTab.DASHBOARD)
                    if (state.effectiveRole != SomitiRole.MEMBER) {
                        add(SomitiTab.MEMBERS)
                    }
                    add(SomitiTab.PAYMENTS)
                    add(SomitiTab.NOTICES)
                    if (state.effectiveRole.canManageSettings || state.canPreviewRoles) {
                        add(SomitiTab.SETTINGS)
                    }
                }
            }

            val currentTab = if (activeTab in tabs) activeTab else SomitiTab.DASHBOARD

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 720.dp

                Scaffold(
                    topBar = {
                        SomitiTopHeader(
                            committeeName = state.somiti.committeeName,
                            tickerBanner = state.somiti.tickerBanner,
                            userName = state.currentMember?.name ?: "সদস্য",
                            effectiveRole = state.effectiveRole,
                            isPreviewing = state.canPreviewRoles && state.effectiveRole != state.actualRole,
                            onExitPreviewClick = { viewModel.exitPreviewMode(openSettings = true) },
                            onSignOutClick = onSignOutClick,
                        )
                    },
                    bottomBar = {
                        if (!useNavigationRail) {
                            Column {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                NavigationBar(
                                    windowInsets = WindowInsets.navigationBars,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp,
                                ) {
                                    tabs.forEach { tab ->
                                        val label = if (state.effectiveRole == SomitiRole.MEMBER) {
                                            tab.labelMember
                                        } else {
                                            tab.labelOfficial
                                        }
                                        NavigationBarItem(
                                            selected = currentTab == tab,
                                            onClick = { viewModel.selectTab(tab) },
                                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                            icon = { Icon(tabIcon(tab), contentDescription = label) },
                                            label = {
                                                Text(
                                                    text = label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = EmeraldDark,
                                                selectedTextColor = EmeraldDark,
                                                indicatorColor = EmeraldSoft,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavigationRail) {
                            NavigationRail(
                                modifier = Modifier.fillMaxHeight(),
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                Spacer(modifier = Modifier.height(12.dp))
                                tabs.forEach { tab ->
                                    val label = if (state.effectiveRole == SomitiRole.MEMBER) {
                                        tab.labelMember
                                    } else {
                                        tab.labelOfficial
                                    }
                                    NavigationRailItem(
                                        selected = currentTab == tab,
                                        onClick = { viewModel.selectTab(tab) },
                                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                        icon = { Icon(tabIcon(tab), contentDescription = label) },
                                        label = { Text(label) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = EmeraldDark,
                                            selectedTextColor = EmeraldDark,
                                            indicatorColor = EmeraldSoft,
                                        ),
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Box(modifier = Modifier.widthIn(max = 900.dp).fillMaxSize()) {
                                when (currentTab) {
                                    SomitiTab.DASHBOARD -> DashboardScreen(
                                        state = state,
                                        currentUserName = state.currentMember?.name ?: "সদস্য",
                                        onAddPaymentClick = {
                                            editingPayment = null
                                            showPaymentDialog = true
                                        },
                                        onAddMemberClick = {
                                            editingMember = null
                                            showMemberDialog = true
                                        },
                                        onViewAllPayments = { viewModel.selectTab(SomitiTab.PAYMENTS) },
                                        onViewAllNotices = { viewModel.selectTab(SomitiTab.NOTICES) },
                                        onOpenReceipt = { receiptPayment = it },
                                    )

                                    SomitiTab.MEMBERS -> MembersScreen(
                                        state = state,
                                        searchQuery = memberSearch,
                                        selectedFilter = memberFilter,
                                        onSearchChange = viewModel::updateMemberSearch,
                                        onFilterChange = viewModel::updateMemberFilter,
                                        onAddMemberClick = {
                                            editingMember = null
                                            showMemberDialog = true
                                        },
                                        onEditMemberClick = {
                                            editingMember = it
                                            showMemberDialog = true
                                        },
                                        onToggleStatusClick = { viewModel.toggleMemberStatus(it) },
                                        onDeleteMemberClick = { m ->
                                            confirmAction = Triple(
                                                "সদস্য মুছে ফেলবেন?",
                                                "${m.name}-কে তালিকা থেকে মুছে ফেলা হবে।",
                                            ) { viewModel.deleteMember(m) }
                                        },
                                    )

                                    SomitiTab.PAYMENTS -> PaymentsScreen(
                                        state = state,
                                        selectedMemberId = paymentMemberFilter,
                                        onMemberFilterChange = viewModel::updatePaymentMemberFilter,
                                        onAddPaymentClick = {
                                            editingPayment = null
                                            showPaymentDialog = true
                                        },
                                        onEditPaymentClick = {
                                            editingPayment = it
                                            showPaymentDialog = true
                                        },
                                        onDeletePaymentClick = { p ->
                                            confirmAction = Triple(
                                                "লেনদেন মুছে ফেলবেন?",
                                                "রশিদ ${p.receiptCode} স্থায়ীভাবে মুছে ফেলা হবে।",
                                            ) { viewModel.deletePayment(p) }
                                        },
                                        onOpenReceipt = { receiptPayment = it },
                                    )

                                    SomitiTab.NOTICES -> NoticesScreen(
                                        state = state,
                                        onAddNoticeClick = {
                                            editingNotice = null
                                            showNoticeDialog = true
                                        },
                                        onEditNoticeClick = {
                                            editingNotice = it
                                            showNoticeDialog = true
                                        },
                                        onDeleteNoticeClick = { n ->
                                            confirmAction = Triple(
                                                "নোটিশ মুছে ফেলবেন?",
                                                "'${n.title}' নোটিশটি মুছে ফেলা হবে।",
                                            ) { viewModel.deleteNotice(n) }
                                        },
                                    )

                                    SomitiTab.SETTINGS -> SettingsScreen(
                                        state = state,
                                        isBusy = isBusy,
                                        onSaveSettings = viewModel::updateSettings,
                                        onSelectPreviewRole = viewModel::setPreviewRole,
                                        onResetDemoDataClick = {
                                            confirmAction = Triple(
                                                "নমুনা ডাটা রিসেট করবেন?",
                                                "সকল বর্তমান পরিবর্তন মুছে গিয়ে প্রাথমিক ৫ জন সদস্য ও লেনদেন ফিরে আসবে।",
                                            ) { viewModel.resetDemoData() }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showMemberDialog) {
                MemberEditorDialog(
                    initialMember = editingMember,
                    defaultMonthlyFee = state.somiti.defaultMonthlyFee,
                    allowAdminRole = state.actualRole == SomitiRole.ADMIN,
                    isBusy = isBusy,
                    onDismiss = { showMemberDialog = false },
                    onSave = { code, name, phone, email, role, status, monthly, expected, address ->
                        viewModel.saveMember(
                            editMemberId = editingMember?.id,
                            memberCode = code,
                            name = name,
                            phone = phone,
                            email = email,
                            role = role,
                            status = status,
                            monthlyFee = monthly,
                            totalExpected = expected,
                            address = address,
                            onSuccess = { showMemberDialog = false },
                        )
                    },
                )
            }

            if (showPaymentDialog) {
                PaymentEditorDialog(
                    members = state.members,
                    initialPayment = editingPayment,
                    isBusy = isBusy,
                    onDismiss = { showPaymentDialog = false },
                    onSave = { member, amount, date, month, method, note ->
                        viewModel.savePayment(
                            editPaymentId = editingPayment?.id,
                            member = member,
                            amount = amount,
                            paymentDate = date,
                            monthLabel = month,
                            method = method,
                            note = note,
                            onSuccess = { showPaymentDialog = false },
                        )
                    },
                )
            }

            if (showNoticeDialog) {
                NoticeEditorDialog(
                    initialNotice = editingNotice,
                    isBusy = isBusy,
                    onDismiss = { showNoticeDialog = false },
                    onSave = { title, body, priority ->
                        viewModel.saveNotice(
                            editNoticeId = editingNotice?.id,
                            title = title,
                            body = body,
                            priority = priority,
                            onSuccess = { showNoticeDialog = false },
                        )
                    },
                )
            }

            val activeReceipt = receiptPayment
            if (activeReceipt != null) {
                DigitalReceiptDialog(
                    somiti = state.somiti,
                    payment = activeReceipt,
                    onDismiss = { receiptPayment = null },
                )
            }

            val pendingConfirm = confirmAction
            if (pendingConfirm != null) {
                ConfirmActionDialog(
                    title = pendingConfirm.first,
                    message = pendingConfirm.second,
                    onDismiss = { confirmAction = null },
                    onConfirm = {
                        confirmAction = null
                        pendingConfirm.third()
                    },
                )
            }
        }
    }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
internal fun SomitiTopHeader(
    committeeName: String,
    tickerBanner: String,
    userName: String,
    effectiveRole: SomitiRole,
    isPreviewing: Boolean,
    onExitPreviewClick: () -> Unit,
    onSignOutClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(EmeraldDeep, EmeraldDark)))
            .statusBarsPadding(),
    ) {
        if (tickerBanner.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(GoldAccent, Color(0xFFFBBF24))))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Campaign,
                    contentDescription = null,
                    tint = EmeraldDeep,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = tickerBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldDeep,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(1.5.dp, GoldLight),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.somiti_logo),
                        contentDescription = "সমিতির লোগো",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = committeeName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = userName.substringBefore(" ("),
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = CircleShape,
                            color = GoldAccent.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .then(
                                    if (isPreviewing) {
                                        Modifier.clickable(onClick = onExitPreviewClick)
                                    } else {
                                        Modifier
                                    }
                                ),
                        ) {
                            Text(
                                text = if (isPreviewing) "${effectiveRole.labelBn} (প্রিভিউ)" else effectiveRole.labelBn,
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldLight,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0x30EF4444),
                border = BorderStroke(1.dp, Color(0x66FCA5A5)),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onSignOutClick)
                    .testTag("sign_out_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "লগআউট",
                        tint = Color(0xFFFEE2E2),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "লগআউট",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (isPreviewing) {
            Surface(
                color = AdminPurpleSoft,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = AdminPurple,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "প্রিভিউ: ${effectiveRole.labelBn} হিসেবে দেখছেন",
                            style = MaterialTheme.typography.labelMedium,
                            color = AdminPurple,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onExitPreviewClick,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = AdminPurple,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("exit_preview_role_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "অ্যাডমিনে ফিরুন",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingWorkspaceScreen(
    accountEmail: String,
    initialName: String,
    isBusy: Boolean,
    onCreateWithSampleClick: (ownerName: String, committeeName: String) -> Unit,
    onCreateEmptyClick: (ownerName: String, committeeName: String) -> Unit,
    onRefreshClick: () -> Unit,
    onSignOutClick: () -> Unit,
) {
    val context = LocalContext.current
    var ownerName by remember(initialName) { mutableStateOf(initialName) }
    var committeeName by remember { mutableStateOf("আমার সমিতি") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(EmeraldDeep, EmeraldDark)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = GoldSoftCopy(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Email,
                            contentDescription = null,
                            tint = EmeraldDark,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Text(
                    text = "নতুন অ্যাকাউন্ট তৈরি করুন",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "আপনার নিজের নতুন সমিতি অ্যাকাউন্ট খুলে এখনই অ্যাপ চালানো শুরু করুন অথবা বন্ধু মহল সমিতিতে যুক্ত হোন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("আপনার নাম") },
                    placeholder = { Text("যেমন: মোঃ হাসান মাহমুদ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_owner_name_input"),
                    shape = RoundedCornerShape(12.dp),
                )

                OutlinedTextField(
                    value = committeeName,
                    onValueChange = { committeeName = it },
                    label = { Text("সমিতির নাম") },
                    placeholder = { Text("যেমন: বন্ধু মহল সঞ্চয় সমিতি") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_committee_name_input"),
                    shape = RoundedCornerShape(12.dp),
                )

                Button(
                    onClick = { onCreateWithSampleClick(ownerName, committeeName) },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("create_sample_workspace_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("নমুনা ডাটা দিয়ে অ্যাকাউন্ট খুলুন")
                }

                OutlinedButton(
                    onClick = { onCreateEmptyClick(ownerName, committeeName) },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("create_empty_workspace_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("খালি নতুন সমিতি অ্যাকাউন্ট খুলুন")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmeraldSoft,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "বন্ধু মহল সমিতিতে যোগ দিতে চাইলে এই Gmail অ্যাডমিনকে দিন",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldDark,
                            )
                            Text(
                                text = accountEmail,
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldDeep,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Gmail", accountEmail))
                                Toast.makeText(context, "ইমেইল কপি করা হয়েছে", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "কপি করুন", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("কপি")
                        }
                    }
                }

                OutlinedButton(
                    onClick = onRefreshClick,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("refresh_membership_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("অ্যাডমিন অনুমোদনের পর রিফ্রেশ করুন")
                }

                OutlinedButton(
                    onClick = onSignOutClick,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_sign_out_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("অন্য Google অ্যাকাউন্ট ব্যবহার করুন (লগআউট)", color = DangerRed)
                }
            }
        }
    }
}

@Composable
private fun GoldSoftCopy(): Color = GoldLight.copy(alpha = 0.35f)

@Composable
private fun StatusInfoScreen(
    title: String,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    onSignOutClick: () -> Unit,
) {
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
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (actionLabel != null && onAction != null) {
                    Button(onClick = onAction, modifier = Modifier.fillMaxWidth()) {
                        Text(actionLabel)
                    }
                }
                OutlinedButton(onClick = onSignOutClick, modifier = Modifier.fillMaxWidth()) {
                    Text("লগআউট করুন", color = DangerRed)
                }
            }
        }
    }
}

private fun tabIcon(tab: SomitiTab): ImageVector = when (tab) {
    SomitiTab.DASHBOARD -> Icons.Filled.Dashboard
    SomitiTab.MEMBERS -> Icons.Filled.Groups
    SomitiTab.PAYMENTS -> Icons.Filled.AccountBalanceWallet
    SomitiTab.NOTICES -> Icons.Filled.Campaign
    SomitiTab.SETTINGS -> Icons.Filled.Settings
}
