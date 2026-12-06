package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MemberStatus
import com.example.data.model.NoticePriority
import com.example.data.model.SomitiMember
import com.example.data.model.SomitiNotice
import com.example.data.model.SomitiPayment
import com.example.data.model.SomitiRole
import com.example.ui.SomitiUiState
import com.example.ui.components.StatSummaryCard
import com.example.ui.theme.AdminPurple
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerSoft
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldMedium
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.util.formatDateBn
import com.example.util.formatPercentBn
import com.example.util.formatTaka
import com.example.util.toBengaliDigits

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: SomitiUiState.Ready,
    currentUserName: String,
    onAddPaymentClick: () -> Unit,
    onAddMemberClick: () -> Unit,
    onViewAllPayments: () -> Unit,
    onViewAllNotices: () -> Unit,
    onOpenReceipt: (SomitiPayment) -> Unit,
) {
    val role = state.effectiveRole
    if (role == SomitiRole.MEMBER) {
        MemberPersonalDashboard(
            state = state,
            currentUserName = currentUserName,
            onViewAllPayments = onViewAllPayments,
            onViewAllNotices = onViewAllNotices,
            onOpenReceipt = onOpenReceipt,
        )
        return
    }

    val totalFund = state.payments.sumOf { it.amount }
    val totalExpected = state.members.sumOf { it.totalExpected }
    val totalDue = (totalExpected - totalFund).coerceAtLeast(0L)
    val approvedCount = state.members.count { it.parsedStatus == MemberStatus.APPROVED }
    val progressPct = if (totalExpected > 0L) {
        ((totalFund.toDouble() / totalExpected.toDouble()) * 100).toInt().coerceIn(0, 100)
    } else {
        0
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progressPct / 100f,
        animationSpec = tween(durationMillis = 600),
        label = "fund_progress",
    )
    val recentPayments = state.payments.take(4)
    val latestUrgentNotice = state.notices.firstOrNull { it.parsedPriority == NoticePriority.URGENT }
        ?: state.notices.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Executive Hero Card with Layered Decorative Arcs & Primary Balance
        item {
            val gradientColors = if (role == SomitiRole.ADMIN) {
                listOf(Color(0xFF1E1B4B), EmeraldDark, EmeraldPrimary)
            } else {
                listOf(EmeraldDeep, EmeraldDark, EmeraldPrimary)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(gradientColors))
                    .drawBehind {
                        drawCircle(
                            color = GoldAccent.copy(alpha = 0.10f),
                            radius = size.width * 0.34f,
                            center = Offset(size.width * 0.92f, size.height * 0.15f),
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.05f),
                            radius = size.width * 0.28f,
                            center = Offset(size.width * 0.78f, size.height * 0.95f),
                        )
                    }
                    .padding(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = GoldAccent.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = role.labelBn,
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldLight,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            text = "আদায়: ${formatPercentBn(progressPct)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSoft,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Text(
                        text = "আসসালামু আলাইকুম, ${(state.currentMember?.name ?: currentUserName).substringBefore(" (")}",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldSoft,
                    )

                    Column {
                        Text(
                            text = "সমিতির মোট তহবিল",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                        Text(
                            text = formatTaka(totalFund),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Text(
                        text = state.somiti.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldSoft.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (role.canRecordPayments) {
                            Button(
                                onClick = onAddPaymentClick,
                                modifier = Modifier.testTag("dashboard_add_payment_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GoldAccent,
                                    contentColor = EmeraldDeep,
                                ),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("নতুন চাঁদা জমা", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        if (role.canManageMembersAndNotices) {
                            Button(
                                onClick = onAddMemberClick,
                                modifier = Modifier.testTag("dashboard_add_member_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("নতুন সদস্য", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // 4 Stat Cards (2x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatSummaryCard(
                        label = "মোট তহবিল জমা",
                        value = formatTaka(totalFund),
                        subtitle = "${toBengaliDigits(state.payments.size.toString())} টি লেনদেন",
                        valueColor = EmeraldPrimary,
                        icon = Icons.Filled.AccountBalance,
                        modifier = Modifier.weight(1f),
                    )
                    StatSummaryCard(
                        label = "মোট বকেয়া চাঁদা",
                        value = formatTaka(totalDue),
                        subtitle = "ধার্যকৃত: ${formatTaka(totalExpected)}",
                        valueColor = if (totalDue > 0) DangerRed else EmeraldPrimary,
                        icon = Icons.Filled.WarningAmber,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatSummaryCard(
                        label = "অনুমোদিত সদস্য",
                        value = "${toBengaliDigits(approvedCount.toString())} জন",
                        subtitle = "মোট তালিকা: ${toBengaliDigits(state.members.size.toString())} জন",
                        valueColor = AdminPurple,
                        icon = Icons.Filled.Groups,
                        modifier = Modifier.weight(1f),
                    )
                    StatSummaryCard(
                        label = "আদায়ের হার",
                        value = formatPercentBn(progressPct),
                        subtitle = "ডিফল্ট মাসিক: ${formatTaka(state.somiti.defaultMonthlyFee)}",
                        valueColor = EmeraldMedium,
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Collection Progress Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("তহবিল সংগ্রহের অগ্রগতি", style = MaterialTheme.typography.titleSmall)
                        Surface(
                            shape = CircleShape,
                            color = EmeraldSoft,
                        ) {
                            Text(
                                text = formatPercentBn(progressPct),
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldDark,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape),
                        color = EmeraldPrimary,
                        trackColor = EmeraldSoft,
                        strokeCap = StrokeCap.Round,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "আদায়: ${formatTaka(totalFund)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "লক্ষ্যমাত্রা: ${formatTaka(totalExpected)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Latest Notice Spotlight
        if (latestUrgentNotice != null) {
            item {
                NoticeSpotlightCard(
                    notice = latestUrgentNotice,
                    onViewAllNotices = onViewAllNotices,
                )
            }
        }

        // Recent Transactions
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("সাম্প্রতিক লেনদেন", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onViewAllPayments) {
                            Text("সব দেখুন →")
                        }
                    }
                    if (recentPayments.isEmpty()) {
                        Text(
                            text = "এখনও কোনো চাঁদা জমা রেকর্ড করা হয়নি।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        recentPayments.forEachIndexed { index, payment ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            CompactPaymentRow(payment = payment, onClick = { onOpenReceipt(payment) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberPersonalDashboard(
    state: SomitiUiState.Ready,
    currentUserName: String,
    onViewAllPayments: () -> Unit,
    onViewAllNotices: () -> Unit,
    onOpenReceipt: (SomitiPayment) -> Unit,
) {
    val member: SomitiMember? = state.currentMember
    val myPayments = if (member != null) {
        state.payments.filter { it.memberId == member.id || it.memberId == member.memberCode }
    } else {
        state.payments
    }
    val paid = myPayments.sumOf { it.amount }
    val expected = member?.totalExpected ?: state.somiti.defaultMonthlyFee * 12
    val due = (expected - paid).coerceAtLeast(0L)
    val latestNotice = state.notices.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(EmeraldDeep, EmeraldDark, EmeraldPrimary)))
                    .drawBehind {
                        drawCircle(
                            color = GoldAccent.copy(alpha = 0.11f),
                            radius = size.width * 0.34f,
                            center = Offset(size.width * 0.9f, size.height * 0.15f),
                        )
                    }
                    .padding(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = GoldAccent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = "সদস্য আইডি: ${member?.memberCode ?: "সক্রিয়"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldLight,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Text(
                        text = "আসসালামু আলাইকুম, ${member?.name ?: currentUserName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldSoft,
                    )
                    Column {
                        Text(
                            text = "আমার মোট সঞ্চয় জমা",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                        Text(
                            text = formatTaka(paid),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "মোবাইল: ${member?.phone ?: "—"} • মাসিক চাঁদা: ${formatTaka(member?.monthlyFee ?: state.somiti.defaultMonthlyFee)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldSoft,
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatSummaryCard(
                    label = "আমার মোট জমা",
                    value = formatTaka(paid),
                    subtitle = "${toBengaliDigits(myPayments.size.toString())} টি রশিদ",
                    valueColor = EmeraldPrimary,
                    icon = Icons.Filled.AccountBalance,
                    modifier = Modifier.weight(1f),
                )
                StatSummaryCard(
                    label = "আমার বকেয়া",
                    value = formatTaka(due),
                    subtitle = "ধার্যকৃত: ${formatTaka(expected)}",
                    valueColor = if (due > 0) DangerRed else EmeraldPrimary,
                    icon = Icons.Filled.WarningAmber,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (latestNotice != null) {
            item {
                NoticeSpotlightCard(notice = latestNotice, onViewAllNotices = onViewAllNotices)
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("আমার সাম্প্রতিক লেনদেন", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onViewAllPayments) {
                            Text("সব দেখুন →")
                        }
                    }
                    if (myPayments.isEmpty()) {
                        Text(
                            text = "আপনার কোনো চাঁদা জমার রেকর্ড পাওয়া যায়নি।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        myPayments.take(5).forEachIndexed { index, payment ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            CompactPaymentRow(payment = payment, onClick = { onOpenReceipt(payment) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeSpotlightCard(
    notice: SomitiNotice,
    onViewAllNotices: () -> Unit,
) {
    val isUrgent = notice.parsedPriority == NoticePriority.URGENT
    val accent = if (isUrgent) DangerRed else EmeraldPrimary
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isUrgent) DangerSoft.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            if (isUrgent) DangerRed.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
        ),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(112.dp)
                    .background(accent),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Campaign,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (isUrgent) "জরুরি বিজ্ঞপ্তি" else "সর্বশেষ নোটিশ",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    TextButton(
                        onClick = onViewAllNotices,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("সব নোটিশ →")
                    }
                }
                Text(
                    text = notice.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = notice.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CompactPaymentRow(
    payment: SomitiPayment,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = EmeraldSoft,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = "রশিদ দেখুন",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column {
                Text(
                    text = payment.memberName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${payment.monthLabel} • ${formatDateBn(payment.paymentDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatTaka(payment.amount),
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = payment.receiptCode,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
