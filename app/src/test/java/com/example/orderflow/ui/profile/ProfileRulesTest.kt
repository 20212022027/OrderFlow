package com.example.orderflow.ui.profile

import com.example.orderflow.domain.model.ProfileRules
import com.example.orderflow.domain.model.UserRole
import org.junit.Assert.*
import org.junit.Test

class ProfileRulesTest {
    @Test fun acceptsDifferentMatchingPassword() = assertTrue(ProfileRules.validPasswordChange("CurrentPassword!", "NewPassword123!", "NewPassword123!"))
    @Test fun rejectsWrongConfirmation() = assertFalse(ProfileRules.validPasswordChange("CurrentPassword!", "NewPassword123!", "DifferentPassword!"))
    @Test fun rejectsSamePassword() = assertFalse(ProfileRules.validPasswordChange("CurrentPassword!", "CurrentPassword!", "CurrentPassword!"))
    @Test fun rejectsBlankAndTooShort() { assertFalse(ProfileRules.validPasswordChange("", "NewPassword123!", "NewPassword123!")); assertFalse(ProfileRules.validPasswordChange("old", "short", "short")); assertFalse(ProfileRules.validPasswordChange("old", " ".repeat(12), " ".repeat(12))) }
    @Test fun checksPasswordBoundaries() { for (length in listOf(12,128)) assertTrue(ProfileRules.validPasswordChange("old", "x".repeat(length), "x".repeat(length))); assertFalse(ProfileRules.validPasswordChange("old", "x".repeat(129), "x".repeat(129))); assertFalse(ProfileRules.validPasswordChange("x".repeat(129), "NewPassword123!", "NewPassword123!")) }
    @Test fun onlyManagerChangesOwnPhoto() { assertTrue(ProfileRules.canChangePhoto(UserRole.MANAGER)); assertFalse(ProfileRules.canChangePhoto(UserRole.COURIER)) }
    @Test fun badgeFormatting() { assertNull(ProfileRules.badgeLabel(null)); assertNull(ProfileRules.badgeLabel(0L)); assertNull(ProfileRules.badgeLabel(-1L)); assertEquals("1", ProfileRules.badgeLabel(1L)); assertEquals("99", ProfileRules.badgeLabel(99L)); assertEquals("99+", ProfileRules.badgeLabel(100L)); assertEquals("99+", ProfileRules.badgeLabel(Long.MAX_VALUE)) }
    @Test fun pollingDoesNotMoveOlderPagesOrOverlapActions() { assertTrue(ProfileRules.shouldPollPage(0,false)); assertFalse(ProfileRules.shouldPollPage(0,true)); assertFalse(ProfileRules.shouldPollPage(50,false)); assertFalse(ProfileRules.shouldPollPage(50,true)) }
}
