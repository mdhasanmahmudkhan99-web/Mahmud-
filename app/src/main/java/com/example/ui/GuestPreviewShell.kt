package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MemberStatus
import com.example.data.model.NoticePriority
import com.example.data.model.Somiti
import com.example.data.model.SomitiMember
import com.example.data.model.SomitiNotice
import com.example.data.model.SomitiPayment
import com.example.data.model.SomitiRole
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DigitalReceiptDialog
import com.example.ui.screens.MembersScreen
import com.example.ui.screens.NoticesScreen
import com.example.ui.screens.PaymentsScreen
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldDarkText
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldSoft

@Composable
fun GuestPreviewShell(
    onOpenAccountClick: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(SomitiTab.DASHBOARD) }
    var memberSearch by remember { mutableStateOf("") }
    var memberFilter by remember { mutableStateOf("all") }
    var paymentMemberFilter by remember { mutableStateOf("all") }
    var receiptPayment by remember { mutableStateOf<SomitiPayment?>(null) }
    var showAccountPrompt by remember { mutableStateOf(false) }

    val previewState = remember { buildGuestPreviewState() }
    val previewTabs = remember {
        listOf(SomitiTab.DASHBOARD, SomitiTab.MEMBERS, SomitiTab.PAYMENTS, SomitiTab.NOTICES)
    }

    BackHandler {
        if (activeTab != SomitiTab.DASHBOARD) {
            activeTab = SomitiTab.DASHBOARD
        } else {
            onOpenAccountClick()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 720.dp

        Scaffold(
            topBar = {
                GuestPreviewTopHeader(
                    committeeName = previewState.somiti.committeeName,
                    onOpenAccountClick = onOpenAccountClick,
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
                            previewTabs.forEach { tab ->
                                val label = tab.labelOfficial
                                NavigationBarItem(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    modifier = Modifier.testTag("guest_nav_tab_${tab.name.lowercase()}"),
                                    icon = { Icon(guestTabIcon(tab), contentDescription = label) },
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
                        previewTabs.forEach { tab ->
                            val label = tab.labelOfficial
                            NavigationRailItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                modifier = Modifier.testTag("guest_nav_tab_${tab.name.lowercase()}"),
                                icon = { Icon(guestTabIcon(tab), contentDescription = label) },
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
                        when (activeTab) {
                            SomitiTab.DASHBOARD -> DashboardScreen(
                                state = previewState,
                                currentUserName = "সম্মানিত অতিথি",
                                onAddPaymentClick = { showAccountPrompt = true },
                                onAddMemberClick = { showAccountPrompt = true },
                                onViewAllPayments = { activeTab = SomitiTab.PAYMENTS },
                                onViewAllNotices = { activeTab = SomitiTab.NOTICES },
                                onOpenReceipt = { receiptPayment = it },
                            )

                            SomitiTab.MEMBERS -> MembersScreen(
                                state = previewState,
                                searchQuery = memberSearch,
                                selectedFilter = memberFilter,
                                onSearchChange = { memberSearch = it },
                                onFilterChange = { memberFilter = it },
                                onAddMemberClick = { showAccountPrompt = true },
                                onEditMemberClick = { showAccountPrompt = true },
                                onToggleStatusClick = { showAccountPrompt = true },
                                onDeleteMemberClick = { showAccountPrompt = true },
                            )

                            SomitiTab.PAYMENTS -> PaymentsScreen(
                                state = previewState,
                                selectedMemberId = paymentMemberFilter,
                                onMemberFilterChange = { paymentMemberFilter = it },
                                onAddPaymentClick = { showAccountPrompt = true },
                                onEditPaymentClick = { showAccountPrompt = true },
                                onDeletePaymentClick = { showAccountPrompt = true },
                                onOpenReceipt = { receiptPayment = it },
                            )

                            SomitiTab.NOTICES -> NoticesScreen(
                                state = previewState,
                                onAddNoticeClick = { showAccountPrompt = true },
                                onEditNoticeClick = { showAccountPrompt = true },
                                onDeleteNoticeClick = { showAccountPrompt = true },
                            )

                            SomitiTab.SETTINGS -> Unit
                        }
                    }
                }
            }
        }
    }

    val activeReceipt = receiptPayment
    if (activeReceipt != null) {
        DigitalReceiptDialog(
            somiti = previewState.somiti,
            payment = activeReceipt,
            onDismiss = { receiptPayment = null },
        )
    }

    if (showAccountPrompt) {
        AlertDialog(
            onDismissRequest = { showAccountPrompt = false },
            title = {
                Text("অ্যাকাউন্ট খুলুন বা লগইন করুন", style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Text(
                    text = "নতুন সদস্য যোগ, চাঁদা এন্ট্রি বা আপনার নিজের সমিতির হিসাব স্থায়ীভাবে সংরক্ষণ করতে এখনই একটি অ্যাকাউন্ট খুলুন।",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccountPrompt = false
                        onOpenAccountClick()
                    },
                ) {
                    Text("এখনই অ্যাকাউন্ট খুলুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountPrompt = false }) {
                    Text("পরে করবো")
                }
            },
        )
    }
}

@Composable
private fun GuestPreviewTopHeader(
    committeeName: String,
    onOpenAccountClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(EmeraldDeep, EmeraldDark)))
            .statusBarsPadding(),
    ) {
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
                    modifier = Modifier.size(42.dp),
                    shape = RoundedCornerShape(13.dp),
                    color = GoldAccent,
                    border = BorderStroke(1.5.dp, GoldLight.copy(alpha = 0.7f)),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = EmeraldDeep,
                            modifier = Modifier.size(22.dp),
                        )
                    }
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
                    Surface(
                        shape = CircleShape,
                        color = GoldAccent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = "অতিথি প্রিভিউ মোড",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldLight,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onOpenAccountClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldAccent,
                    contentColor = EmeraldDeep,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("guest_open_account_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Login,
                    contentDescription = "অ্যাকাউন্ট খুলুন",
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "অ্যাকাউন্ট খুলুন",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Surface(
            color = GoldSoft,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Visibility,
                    contentDescription = null,
                    tint = GoldDarkText,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "অ্যাকাউন্ট ছাড়াই নমুনা ডাটা দেখছেন • নিজের হিসাব চালাতে উপরে 'অ্যাকাউন্ট খুলুন' চাপুন",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldDarkText,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun guestTabIcon(tab: SomitiTab) = when (tab) {
    SomitiTab.DASHBOARD -> Icons.Filled.Dashboard
    SomitiTab.MEMBERS -> Icons.Filled.Groups
    SomitiTab.PAYMENTS -> Icons.Filled.AccountBalanceWallet
    SomitiTab.NOTICES -> Icons.Filled.Campaign
    SomitiTab.SETTINGS -> Icons.Filled.Dashboard
}

private fun buildGuestPreviewState(): SomitiUiState.Ready {
    val somiti = Somiti(
        id = "guest_preview",
        ownerUid = "guest",
        committeeName = "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
        tagline = "ফুলপুর, ময়মনসিংহ • ❤️ বন্ধুত্বের বন্ধন অটুট থাকুক সারা জীবন ❤️",
        defaultMonthlyFee = 500L,
        tickerBanner = "নমুনা প্রিভিউ: অ্যাকাউন্ট ছাড়াই সকল ফিচার ঘুরে দেখুন।",
    )
    val members = listOf(
        SomitiMember(
            id = "M-100",
            memberCode = "ADMIN-01",
            name = "মোঃ রাকিবুল হাসান",
            phone = "01700000000",
            role = SomitiRole.ADMIN.wireValue,
            status = MemberStatus.APPROVED.wireValue,
            monthlyFee = 500L,
            totalExpected = 6000L,
            address = "ফুলপুর, ময়মনসিংহ",
        ),
        SomitiMember(
            id = "M-101",
            memberCode = "PRES-01",
            name = "হাজী আব্দুল করিম",
            phone = "01711111111",
            role = SomitiRole.PRESIDENT.wireValue,
            status = MemberStatus.APPROVED.wireValue,
            monthlyFee = 500L,
            totalExpected = 6000L,
            address = "উত্তরা, ঢাকা",
        ),
        SomitiMember(
            id = "M-102",
            memberCode = "CASH-01",
            name = "মোঃ তানভীর আহমেদ",
            phone = "01722222222",
            role = SomitiRole.CASHIER.wireValue,
            status = MemberStatus.APPROVED.wireValue,
            monthlyFee = 500L,
            totalExpected = 6000L,
            address = "বনানী, ঢাকা",
        ),
        SomitiMember(
            id = "M-103",
            memberCode = "M-103",
            name = "মোঃ সাইফুল ইসলাম",
            phone = "01733333333",
            role = SomitiRole.MEMBER.wireValue,
            status = MemberStatus.APPROVED.wireValue,
            monthlyFee = 500L,
            totalExpected = 6000L,
            address = "মিরপুর-১০, ঢাকা",
        ),
    )
    val payments = listOf(
        SomitiPayment(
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
        SomitiPayment(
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
        SomitiPayment(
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
    )
    val notices = listOf(
        SomitiNotice(
            id = "N-101",
            title = "বার্ষিক সাধারণ সভা ও হিসাব বিবরণী প্রকাশ",
            body = "আগামী শুক্রবার বিকাল ৪টায় সমিতির কার্যালয়ে সকল অনুমোদিত সদস্যের উপস্থিতিতে বার্ষিক হিসাব পর্যালোচনা করা হবে।",
            noticeDate = "2026-12-01",
            priority = NoticePriority.URGENT.wireValue,
            author = "হাজী আব্দুল করিম (সভাপতি)",
        ),
        SomitiNotice(
            id = "N-102",
            title = "চলতি মাসের চাঁদা পরিশোধের সময়সীমা",
            body = "সম্মানিত সকল সদস্যকে আগামী ১০ তারিখের মধ্যে নির্ধারিত সঞ্চয়ী চাঁদা জমা দেওয়ার অনুরোধ করা হলো।",
            noticeDate = "2026-11-25",
            priority = NoticePriority.NORMAL.wireValue,
            author = "মোঃ তানভীর আহমেদ (কোষাধ্যক্ষ)",
        ),
    )
    return SomitiUiState.Ready(
        somiti = somiti,
        actualRole = SomitiRole.PRESIDENT,
        effectiveRole = SomitiRole.PRESIDENT,
        canPreviewRoles = false,
        currentMember = null,
        members = members,
        payments = payments,
        notices = notices,
    )
}
