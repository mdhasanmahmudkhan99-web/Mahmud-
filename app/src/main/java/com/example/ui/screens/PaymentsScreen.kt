package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.SomitiPayment
import com.example.data.model.SomitiRole
import com.example.ui.SomitiUiState
import com.example.ui.theme.BkashPink
import com.example.ui.theme.BkashPinkSoft
import com.example.ui.theme.CashierBlue
import com.example.ui.theme.CashierBlueSoft
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.NagadOrange
import com.example.ui.theme.NagadOrangeSoft
import com.example.util.formatDateBn
import com.example.util.formatTaka
import com.example.util.toBengaliDigits

@Composable
fun PaymentsScreen(
    state: SomitiUiState.Ready,
    selectedMemberId: String,
    onMemberFilterChange: (String) -> Unit,
    onAddPaymentClick: () -> Unit,
    onEditPaymentClick: (SomitiPayment) -> Unit,
    onDeletePaymentClick: (SomitiPayment) -> Unit,
    onOpenReceipt: (SomitiPayment) -> Unit,
) {
    val role = state.effectiveRole
    val canRecord = role.canRecordPayments
    val canDelete = role.canManageMembersAndNotices
    val currentMember = state.currentMember

    val visiblePayments = when {
        selectedMemberId == "all" -> state.payments
        selectedMemberId == "mine" && currentMember != null -> state.payments.filter {
            it.memberId == currentMember.id || it.memberId == currentMember.memberCode
        }
        else -> {
            val matchedMember = state.members.firstOrNull { it.id == selectedMemberId }
            state.payments.filter {
                it.memberId == selectedMemberId ||
                    (matchedMember != null && it.memberId == matchedMember.memberCode)
            }
        }
    }

    val totalAmount = visiblePayments.sumOf { it.amount }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("payments_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "চাঁদা ও হিসাব খাতা",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "মোট ${toBengaliDigits(visiblePayments.size.toString())} টি এন্ট্রি",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (canRecord) {
                    Button(
                        onClick = onAddPaymentClick,
                        modifier = Modifier.testTag("add_payment_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("চাঁদা জমা")
                    }
                }
            }
        }

        // Collection Summary Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.horizontalGradient(listOf(EmeraldDeep, EmeraldPrimary)))
                    .padding(horizontal = 18.dp, vertical = 15.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = if (selectedMemberId == "all") "সমিতির সর্বমোট আদায়" else "ফিল্টারকৃত সর্বমোট আদায়",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSoft,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatTaka(totalAmount),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.padding(10.dp).size(24.dp),
                        )
                    }
                }
            }
        }

        if (state.members.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedMemberId == "all",
                            onClick = { onMemberFilterChange("all") },
                            label = { Text("সকল সদস্য") },
                        )
                    }
                    if (currentMember != null && role == SomitiRole.MEMBER) {
                        item {
                            FilterChip(
                                selected = selectedMemberId == "mine",
                                onClick = { onMemberFilterChange("mine") },
                                label = { Text("আমার জমা") },
                            )
                        }
                    }
                    items(state.members, key = { it.id }) { m ->
                        FilterChip(
                            selected = selectedMemberId == m.id,
                            onClick = { onMemberFilterChange(m.id) },
                            label = { Text(m.name.substringBefore(" (")) },
                        )
                    }
                }
            }
        }

        if (visiblePayments.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(42.dp),
                        )
                        Text("কোনো লেনদেন পাওয়া যায়নি", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (canRecord) "উপরের 'চাঁদা জমা' বাটনে চাপ দিয়ে নতুন জমা এন্ট্রি করুন।" else "এখনও কোনো চাঁদা জমার তথ্য নেই।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(visiblePayments, key = { it.id }) { payment ->
                PaymentLedgerCard(
                    payment = payment,
                    canEdit = canRecord,
                    canDelete = canDelete,
                    onOpenReceipt = { onOpenReceipt(payment) },
                    onEdit = { onEditPaymentClick(payment) },
                    onDelete = { onDeletePaymentClick(payment) },
                )
            }
        }
    }
}

@Composable
private fun PaymentLedgerCard(
    payment: SomitiPayment,
    canEdit: Boolean,
    canDelete: Boolean,
    onOpenReceipt: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val (methodBg, methodFg) = when {
        payment.method.contains("bKash", ignoreCase = true) || payment.method.contains("বিকাশ") ->
            BkashPinkSoft to BkashPink
        payment.method.contains("Nagad", ignoreCase = true) || payment.method.contains("নগদ অ্যাপ") ->
            NagadOrangeSoft to NagadOrange
        payment.method.contains("ব্যাংক") || payment.method.contains("Bank", ignoreCase = true) ->
            CashierBlueSoft to CashierBlue
        else -> EmeraldSoft to EmeraldDark
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = payment.memberName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${payment.monthLabel} • ${formatDateBn(payment.paymentDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatTaka(payment.amount),
                    style = MaterialTheme.typography.titleLarge,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = methodBg,
                    border = BorderStroke(1.dp, methodFg.copy(alpha = 0.2f)),
                ) {
                    Text(
                        text = payment.method,
                        style = MaterialTheme.typography.labelSmall,
                        color = methodFg,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = "রশিদ: ${payment.receiptCode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (payment.note.isNotBlank() || payment.collector.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = buildString {
                        if (payment.note.isNotBlank()) append("মন্তব্য: ${payment.note} • ")
                        append("আদায়কারী: ${payment.collector}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onOpenReceipt,
                    modifier = Modifier.testTag("open_receipt_${payment.id}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("ডিজিটাল রশিদ", style = MaterialTheme.typography.labelMedium)
                }
                if (canEdit) {
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "সম্পাদনা করুন")
                    }
                }
                if (canDelete) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "মুছে ফেলুন",
                            tint = DangerRed,
                        )
                    }
                }
            }
        }
    }
}
