package org.cenanaec.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.assertPositionInRootIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.cenanaec.ui.components.*
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Verifies Figma-derived list variants, isolated callbacks, read-only semantics and adaptive text. */
class CenaListItemsTest {
    @get:Rule
    val compose = createComposeRule()

    /** Captures the original dark Home card and compact upcoming row at their 361dp source width. */
    @Test
    fun captureHomeGallery() {
        capture("home") {
            Column(Modifier.width(361.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CenaNextAssignmentCard("NEXT ASSIGNMENT", "Sunday, May 25, 2025", "Front Entrance", "10:00 AM – 12:00 PM",
                    "11815 118 Ave NW, Edmonton", "Confirmed", "View Details", {}, Modifier.testTag("next"))
                CenaUpcomingAssignmentRow("Jun 1, 2025", "10:00 AM", "Church Service", "10:00 AM – 12:00 PM",
                    "11815 118 Ave NW, Edmonton", {}, Modifier.testTag("upcoming"))
            }
        }
        compose.onNodeWithTag("next").assertHeightIsEqualTo(340.dp)
        compose.onNodeWithTag("upcoming").assertHeightIsEqualTo(96.dp)
    }

    /** Captures all three observed Schedule statuses, each retaining the independent 140dp baseline. */
    @Test
    fun captureScheduleGallery() {
        capture("schedule") {
            Column(Modifier.width(393.dp)) {
                listOf("Available", "Pending", "Unavailable").forEachIndexed { index, status ->
                    CenaScheduleAssignmentRow(CenaDateLabels(if (index == 0) "MAY" else "JUN", listOf("25", "1", "8")[index], "Sun"),
                        if (index == 1) "Prayer Service" else "Church Service", "10:00 AM – 12:00 PM",
                        "11815 118 Ave NW, Edmonton", status, {}, Modifier.testTag("schedule-$index"))
                    if (index < 2) CenaListDivider(style = CenaListDividerStyle.Schedule)
                }
            }
        }
        repeat(3) { compose.onNodeWithTag("schedule-$it").assertHeightIsEqualTo(140.dp) }
    }

    /** Captures Published and Draft with their different typography and Draft-only chevron. */
    @Test
    fun captureEventsGallery() {
        capture("events") {
            Column(Modifier.width(393.dp)) {
                CenaEventListItem(CenaDateLabels("MAY", "25", "Sun"), "Church Service", "10:00 AM – 12:00 PM",
                    "11815 118 Ave NW, Edmonton", CenaEventPublication.Published, "Published", {}, Modifier.testTag("published"))
                CenaListDivider(style = CenaListDividerStyle.Events)
                CenaEventListItem(CenaDateLabels("JUN", "1", "Sun"), "Prayer Service", "10:00 AM – 12:00 PM",
                    "11815 118 Ave NW, Edmonton", CenaEventPublication.Draft, "Draft", {}, Modifier.testTag("draft"))
            }
        }
        compose.onNodeWithTag("published").assertHeightIsEqualTo(104.dp)
        compose.onNodeWithTag("draft").assertHeightIsEqualTo(104.dp)
    }

    /** Captures roster, management, role, picker and read-only summary variants with original portraits. */
    @Test
    fun capturePeopleGallery() {
        val leader = portrait("portrait_michael.png")
        val member = portrait("portrait_daniel.png")
        capture("people") {
            Column(Modifier.width(393.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CenaRosterLeaderListItem("Michael Osei", "Team Leader", leader, Modifier.testTag("leader"))
                CenaRosterMemberListItem("Daniel Agyemang", member, Modifier.testTag("member"))
                CenaTeamMemberRow("abena@example.com", "Team Member", {}, {}, "Change Abena role", "Abena actions",
                    Modifier.padding(horizontal = 20.dp).testTag("management"))
                CenaAssignmentSelectRow("Front Entrance", "Select member", {}, "Select front entrance member",
                    Modifier.padding(horizontal = 16.dp).testTag("selector"))
                CenaRoleSummaryRow("Team Leader", "2 members", {}, Modifier.testTag("role"))
                CenaAssignmentSummaryRow("Front Entrance", "Daniel Agyemang", "Unassigned", Modifier.testTag("summary"),
                    CenaAssignmentAvailability.Available, "Available")
                CenaAssignmentSummaryRow("Side Entrance", "Kofi Adjei", "Unassigned",
                    availability = CenaAssignmentAvailability.Unavailable, availabilityLabel = "Unavailable")
                CenaAssignmentSummaryRow("Rear Entrance", null, "Unassigned")
            }
        }
        listOf("leader" to 70, "member" to 54, "management" to 32, "selector" to 30, "role" to 60, "summary" to 31).forEach {
            compose.onNodeWithTag(it.first).assertHeightIsEqualTo(it.second.dp)
        }
    }

    /** Captures the Settings row and enabled-switch artwork inside the caller-owned preference slot. */
    @Test
    fun captureSettingsGallery() {
        val account = sourceArtwork("settings_account")
        val toggle = sourceArtwork("notification_switch_on")
        capture("settings") {
            Column(Modifier.width(393.dp)) {
                CenaSettingsNavigationRow("Account Settings", account, {}, Modifier.testTag("settings"))
                CenaNotificationPreferenceRow("Schedule reminders", "Receive reminders for upcoming assignments", Modifier.testTag("preference")) {
                    Image(toggle, "Enabled switch artwork", Modifier.size(38.dp, 22.dp).testTag("preference-control"))
                }
            }
        }
        compose.onNodeWithTag("settings").assertHeightIsEqualTo(56.dp)
        compose.onNodeWithTag("preference").assertHeightIsEqualTo(64.dp)
        compose.onNodeWithTag("preference").assertWidthIsEqualTo(393.dp)
        compose.onNodeWithTag("preference-control").assertPositionInRootIsEqualTo(335.dp, 77.dp)
    }

    /** Verifies each row action invokes only its own callback and Schedule activation does not select a value. */
    @Test
    fun rowActionsRemainIndependentAndCallerOwned() {
        val counts = IntArray(6)
        val account = sourceArtwork("settings_account")
        compose.setContent {
            CenaTheme {
                Column(Modifier.width(393.dp)) {
                    CenaNextAssignmentCard("NEXT", "Sunday", "Front Entrance", "10:00–12:00", "Edmonton", "Confirmed", "View details", { counts[5]++ })
                    CenaUpcomingAssignmentRow("Jun 1", "10:00", "Upcoming", "10:00–12:00", "Edmonton", { counts[0]++ }, Modifier.testTag("upcoming"))
                    CenaScheduleAssignmentRow(CenaDateLabels("JUN", "1", "Sun"), "Schedule", "10:00–12:00", "Edmonton",
                        "Available", { counts[1]++ })
                    CenaEventListItem(CenaDateLabels("JUN", "1", "Sun"), "Event", "10:00–12:00", "Edmonton",
                        CenaEventPublication.Published, "Published", { counts[2]++ }, Modifier.testTag("event"))
                    CenaRoleSummaryRow("Leader", "2 members", { counts[3]++ }, Modifier.testTag("role"))
                    CenaSettingsNavigationRow("Account", account, { counts[4]++ }, Modifier.testTag("settings"))
                }
            }
        }
        listOf("upcoming", "event", "role", "settings").forEach { compose.onNodeWithTag(it).performClick() }
        compose.onNodeWithText("View details").performClick()
        compose.onNodeWithText("Available").performClick()
        compose.runOnIdle { assertEquals(listOf(1, 1, 1, 1, 1, 1), counts.toList()) }
        compose.onNodeWithText("Available").assertExists()
    }

    /** Verifies management controls suppress disabled activation and remain separate after enabling. */
    @Test
    fun managementControlsRespectCallerEnabledState() {
        val enabled = mutableStateOf(false)
        val counts = IntArray(3)
        compose.setContent {
            CenaTheme {
                Column(Modifier.width(393.dp)) {
                    CenaTeamMemberRow("abena@example.com", "Team Member", { counts[0]++ }, { counts[1]++ },
                        "Change role", "More actions", enabled = enabled.value)
                    CenaAssignmentSelectRow("Front", "Select member", { counts[2]++ }, "Select member", enabled = enabled.value)
                }
            }
        }
        compose.onNodeWithText("Team Member").assertIsNotEnabled().performClick()
        compose.onNodeWithContentDescription("More actions").assertIsNotEnabled().performClick()
        compose.onNodeWithText("Select member").assertIsNotEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(0, 0, 0), counts.toList()); enabled.value = true }
        compose.onNodeWithText("Team Member").performClick()
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText("Select member").performClick()
        compose.runOnIdle { assertEquals(listOf(1, 1, 1), counts.toList()) }
    }

    /** Verifies availability is announced without an edit action and null membership uses the supplied copy. */
    @Test
    fun assignmentSummariesRemainReadOnlyAndAccessible() {
        compose.setContent {
            CenaTheme {
                Column(Modifier.width(393.dp)) {
                    CenaAssignmentSummaryRow("Front", "Daniel", "Vacant", availability = CenaAssignmentAvailability.Available, availabilityLabel = "Available for assignment")
                    CenaAssignmentSummaryRow("Rear", null, "Vacant", Modifier.testTag("unassigned"))
                }
            }
        }
        compose.onNodeWithContentDescription("Available for assignment").assertHasNoClickAction()
        compose.onNodeWithText("Vacant").assertExists()
        compose.onNodeWithTag("unassigned").assertHasNoClickAction()
    }

    /** Verifies long localized event content at double font scale grows instead of retaining a clipped 104dp box. */
    @Test
    fun largeEventTextCanGrowBeyondSourceBaseline() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                CenaTheme {
                    CenaEventListItem(CenaDateLabels("JUN", "15", "Sun"), "Community thanksgiving and volunteer service",
                        "10:00 AM – 12:00 PM", "11815 118 Ave NW, Edmonton", CenaEventPublication.Published,
                        "Published", {}, Modifier.width(320.dp).testTag("large"))
                }
            }
        }
        compose.onNodeWithTag("large").assertHeightIsAtLeast(150.dp)
    }

    /**
     * Loads a test-only source portrait before composition; production components never embed sample people.
     * @param name Fixture file inside the instrumentation APK's chu27 assets directory.
     * @return Painter retaining the original downloaded bitmap.
     * @throws IllegalArgumentException if the fixture cannot be decoded.
     */
    private fun portrait(name: String): Painter {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val bitmap = assets.open("chu27/$name").use { requireNotNull(BitmapFactory.decodeStream(it)) }
        return BitmapPainter(bitmap.asImageBitmap())
    }

    /**
     * Loads original source artwork from the installed application assets without exposing internal Res APIs.
     * @param name Logical chu27 resource suffix, without an extension.
     * @return Painter retaining the packaged Figma PNG for a caller-owned icon/control slot.
     * @throws IllegalArgumentException if the packaged image cannot be decoded.
     */
    private fun sourceArtwork(name: String): Painter {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val bitmap = assets.open("composeResources/org.cenanaec.ui.resources/drawable/chu27_$name.png")
            .use { requireNotNull(BitmapFactory.decodeStream(it)) }
        return BitmapPainter(bitmap.asImageBitmap())
    }

    /**
     * Renders one source-sized gallery on white and writes its real-device image for visual comparison.
     * @param name File suffix identifying the gallery, without filesystem separators.
     * @param content Gallery composed from live reusable components and caller-owned fixtures.
     */
    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { CenaTheme { Surface(content = content) } }
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-27-$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
