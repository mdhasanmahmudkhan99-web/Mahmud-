package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.MemberStatus
import com.example.data.model.Somiti
import com.example.data.model.SomitiMember
import com.example.data.model.SomitiPayment
import com.example.data.model.SomitiRole
import com.example.ui.SomitiTopHeader
import com.example.ui.SomitiUiState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PaymentsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SomitiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RolePreviewTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `top header shows exit preview banner when previewing president and calls callback on click`() {
        var exitClicked = false

        composeTestRule.setContent {
            SomitiTheme {
                SomitiTopHeader(
                    committeeName = "ভবিষ্যৎ সঞ্চয় বন্ধু মহল সমিতি",
                    tickerBanner = "",
                    userName = "অ্যাডমিন",
                    effectiveRole = SomitiRole.PRESIDENT,
                    isPreviewing = true,
                    onExitPreviewClick = { exitClicked = true },
                    onSignOutClick = {},
                )
            }
        }

        composeTestRule.onNodeWithText("প্রিভিউ: সভাপতি হিসেবে দেখছেন").assertIsDisplayed()
        composeTestRule.onNodeWithTag("exit_preview_role_button").assertIsDisplayed().performClick()
        assertTrue(exitClicked)
    }

    @Test
    fun `settings screen allows switching between president and admin preview chips`() {
        var selectedRole: SomitiRole? = SomitiRole.ADMIN
        val readyState = SomitiUiState.Ready(
            somiti = Somiti(id = "main_somiti"),
            actualRole = SomitiRole.ADMIN,
            effectiveRole = SomitiRole.ADMIN,
            canPreviewRoles = true,
            currentMember = null,
            members = emptyList(),
            payments = emptyList(),
            notices = emptyList(),
        )

        composeTestRule.setContent {
            SomitiTheme {
                SettingsScreen(
                    state = readyState,
                    isBusy = false,
                    onSaveSettings = { _, _, _, _ -> },
                    onSelectPreviewRole = { selectedRole = it },
                    onResetDemoDataClick = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("settings_list").performScrollToIndex(2)
        composeTestRule.onNodeWithTag("preview_role_chip_president").performClick()
        assertEquals(SomitiRole.PRESIDENT, selectedRole)

        composeTestRule.onNodeWithTag("preview_role_chip_admin").performClick()
        assertEquals(null, selectedRole)
    }

    @Test
    fun `approved ordinary member sees full somiti dashboard and personal summary in read-only mode`() {
        val member = SomitiMember(
            id = "M-103",
            memberCode = "M-103",
            name = "মোঃ সাইফুল ইসলাম",
            phone = "01733333333",
            role = SomitiRole.MEMBER.wireValue,
            status = MemberStatus.APPROVED.wireValue,
            monthlyFee = 500L,
            totalExpected = 6000L,
        )
        val otherMember = SomitiMember(
            id = "M-104",
            memberCode = "M-104",
            name = "ডাঃ মাহমুদুল হাসান",
            phone = "01744444444",
            role = SomitiRole.MEMBER.wireValue,
            status = MemberStatus.APPROVED.wireValue,
            monthlyFee = 1000L,
            totalExpected = 12000L,
        )
        val payments = listOf(
            SomitiPayment(
                id = "TRX-1",
                receiptCode = "TRX-1",
                memberId = "M-103",
                memberName = "মোঃ সাইফুল ইসলাম",
                amount = 1500L,
                monthLabel = "নভেম্বর ২০২৬",
                method = "নগদ (Cash)",
                paymentDate = "2026-11-18",
            ),
            SomitiPayment(
                id = "TRX-2",
                receiptCode = "TRX-2",
                memberId = "M-104",
                memberName = "ডাঃ মাহমুদুল হাসান",
                amount = 5000L,
                monthLabel = "নভেম্বর ২০২৬",
                method = "বিকাশ (bKash)",
                paymentDate = "2026-11-20",
            ),
        )
        val readyState = SomitiUiState.Ready(
            somiti = Somiti(id = "bondhu_mohol"),
            actualRole = SomitiRole.MEMBER,
            effectiveRole = SomitiRole.MEMBER,
            canPreviewRoles = false,
            currentMember = member,
            members = listOf(member, otherMember),
            payments = payments,
            notices = emptyList(),
        )

        composeTestRule.setContent {
            SomitiTheme {
                DashboardScreen(
                    state = readyState,
                    currentUserName = member.name,
                    onAddPaymentClick = {},
                    onAddMemberClick = {},
                    onViewAllPayments = {},
                    onViewAllNotices = {},
                    onOpenReceipt = {},
                )
            }
        }

        composeTestRule.onNodeWithText("সমিতির মোট তহবিল").assertIsDisplayed()
        composeTestRule.onNodeWithText("আমার ব্যক্তিগত সঞ্চয় ও বকেয়া").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_add_payment_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dashboard_add_member_button").assertDoesNotExist()
    }

    @Test
    fun `approved ordinary member sees all somiti payments and filter chips in read-only mode`() {
        val member = SomitiMember(
            id = "M-103",
            memberCode = "M-103",
            name = "মোঃ সাইফুল ইসলাম",
            role = SomitiRole.MEMBER.wireValue,
            status = MemberStatus.APPROVED.wireValue,
        )
        val otherMember = SomitiMember(
            id = "M-104",
            memberCode = "M-104",
            name = "ডাঃ মাহমুদুল হাসান",
            role = SomitiRole.MEMBER.wireValue,
            status = MemberStatus.APPROVED.wireValue,
        )
        val payments = listOf(
            SomitiPayment(
                id = "TRX-1",
                receiptCode = "TRX-1",
                memberId = "M-103",
                memberName = "মোঃ সাইফুল ইসলাম",
                amount = 1500L,
                monthLabel = "নভেম্বর ২০২৬",
                method = "নগদ (Cash)",
                paymentDate = "2026-11-18",
            ),
            SomitiPayment(
                id = "TRX-2",
                receiptCode = "TRX-2",
                memberId = "M-104",
                memberName = "ডাঃ মাহমুদুল হাসান",
                amount = 5000L,
                monthLabel = "নভেম্বর ২০২৬",
                method = "বিকাশ (bKash)",
                paymentDate = "2026-11-20",
            ),
        )
        val readyState = SomitiUiState.Ready(
            somiti = Somiti(id = "bondhu_mohol"),
            actualRole = SomitiRole.MEMBER,
            effectiveRole = SomitiRole.MEMBER,
            canPreviewRoles = false,
            currentMember = member,
            members = listOf(member, otherMember),
            payments = payments,
            notices = emptyList(),
        )

        composeTestRule.setContent {
            SomitiTheme {
                PaymentsScreen(
                    state = readyState,
                    selectedMemberId = "all",
                    onMemberFilterChange = {},
                    onAddPaymentClick = {},
                    onEditPaymentClick = {},
                    onDeletePaymentClick = {},
                    onOpenReceipt = {},
                )
            }
        }

        composeTestRule.onNodeWithText("চাঁদা ও হিসাব খাতা").assertIsDisplayed()
        composeTestRule.onNodeWithText("সকল সদস্য").assertIsDisplayed()
        composeTestRule.onNodeWithText("আমার জমা").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_payment_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("open_receipt_TRX-1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("payments_list")
            .performScrollToNode(hasTestTag("open_receipt_TRX-2"))
        composeTestRule.onNodeWithTag("open_receipt_TRX-2").assertIsDisplayed()
    }
}
