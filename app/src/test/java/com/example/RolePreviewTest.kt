package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.example.data.model.Somiti
import com.example.data.model.SomitiRole
import com.example.ui.SomitiTopHeader
import com.example.ui.SomitiUiState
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
}
