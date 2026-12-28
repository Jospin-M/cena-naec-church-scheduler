package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.TimeZone
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.model.Team
import org.cenanaec.shared.model.TeamMembership
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.platform.FixedClientEnvironment
import org.cenanaec.shared.repository.EventAddressLookup
import org.cenanaec.shared.repository.EventAddressSuggestion
import org.cenanaec.shared.repository.EventRepository
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.local.DemoRepositoryData
import org.cenanaec.ui.App
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Exercises the role-specific Schedule tab through the shared application navigation. */
class CenaEventsTest {
    @get:Rule val compose = createComposeRule()

    /** Shows loading only while autocomplete or place details are pending, then fills the selected address. */
    @Test
    fun leaderCanChooseAnAutocompleteAddress() {
        val demo = ClientDependencies.appDemo()
        val suggestionsReady = CompletableDeferred<Unit>()
        val addressReady = CompletableDeferred<Unit>()
        val lookup = object : EventAddressLookup {
            /**
             * Waits for the test to release the request, then returns six suggestions to exercise the display limit.
             * @param input Search text received from the editor.
             * @param sessionToken Lookup session identifier.
             * @return Six fixture rows.
             */
            override suspend fun suggest(input: String, sessionToken: String): RepositoryResult<List<EventAddressSuggestion>> {
                suggestionsReady.await()
                return RepositoryResult.Success(List(6) { EventAddressSuggestion("place_$it", "Main Street $it") })
            }

            /**
             * Keeps place details pending until the test verifies the field's loading state.
             * @param placeId Selected fixture identifier.
             * @param sessionToken Lookup session identifier.
             * @return Formatted fixture address.
             */
            override suspend fun resolve(placeId: String, sessionToken: String): RepositoryResult<String> {
                addressReady.await()
                return RepositoryResult.Success("123 Main Street, Edmonton")
            }
        }
        val dependencies = ClientDependencies(demo.users, demo.teams, demo.events, demo.availability,
            demo.positions, demo.assignments, demo.environment, lookup)
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        val location = compose.onNodeWithContentDescription("Location")
        val spinner = compose.onNodeWithContentDescription("Looking up address", useUnmergedTree = true)
        location.performClick().performTextInput("123456")
        compose.mainClock.advanceTimeBy(350)
        compose.onNodeWithText("Main Street 0").assertDoesNotExist()
        spinner.assertDoesNotExist()
        location.performTextInput("7")
        compose.mainClock.advanceTimeBy(350)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription("Looking up address", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        spinner.assertIsDisplayed()
        suggestionsReady.complete(Unit)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Main Street 4").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Main Street 5").assertDoesNotExist()
        spinner.assertDoesNotExist()
        compose.onNodeWithText("Main Street 0").performScrollTo().performClick()
        spinner.assertIsDisplayed()
        addressReady.complete(Unit)
        location.assertTextEquals("123 Main Street, Edmonton")
        spinner.assertDoesNotExist()
        compose.onNodeWithText("Main Street 0").assertDoesNotExist()
    }

    /** Holds a save open to verify one write, then confirms the preview displays the persisted edit. */
    @Test
    fun editDisablesSaveUntilTheUpdatedPreviewOpens() {
        val demo = ClientDependencies.appDemo()
        val allowSave = CompletableDeferred<Unit>()
        val writes = AtomicInteger()
        val events = object : EventRepository by demo.events {
            /**
             * Pauses the write after it starts to exercise the pending state.
             * @param expected Baseline displayed when editing began.
             * @param event Replacement to persist after the test releases the write.
             * @return The repository's actual write result.
             */
            override suspend fun updateEvent(expected: Event, event: Event): RepositoryResult<Event> {
                writes.incrementAndGet()
                allowSave.await()
                return demo.events.updateEvent(expected, event)
            }
        }
        val dependencies = ClientDependencies(demo.users, demo.teams, events, demo.availability,
            demo.positions, demo.assignments, demo.environment)
        compose.setContent { App(dependencies, session = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Notes").performScrollTo().performTextReplacement("Updated preview notes")
        compose.onNodeWithText("Save").assertIsEnabled().performClick().assertIsNotEnabled().performClick()
        compose.onNodeWithText("Edit Event").assertIsDisplayed()
        assertEquals(1, writes.get())

        allowSave.complete(Unit)
        compose.onNodeWithText("Edit Event").assertDoesNotExist()
        compose.onNodeWithText("Updated preview notes").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Seminar").assertIsDisplayed()
        assertEquals(1, writes.get())
    }

    /** Verifies that a cancelled event stays visible to the leader with its editing and publication actions hidden. */
    @Test
    fun cancelledEventIsReadOnlyForItsLeader() {
        val seed = DemoRepositoryData.create()
        val cancelled = seed.events.first().copy(title = "Cancelled service", status = EventStatus.CANCELLED)
        val dependencies = ClientDependencies.local(
            seed.copy(events = listOf(cancelled) + seed.events.drop(1)),
            FixedClientEnvironment(cancelled.startsAt, cancelled.timeZone),
        )
        compose.setContent { App(dependencies, session = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNode(hasText("Cancelled service") and hasText("Cancelled")).performScrollTo().performClick()
        compose.onNodeWithText("Cancelled event").assertIsDisplayed()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.onNodeWithText("Publish").assertDoesNotExist()
        compose.onNodeWithText("Unpublish").assertDoesNotExist()
        compose.onNodeWithText("Delete").assertDoesNotExist()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "cancelled-event-details.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Members see assignments and the Past empty state without leader controls or a second calendar tab. */
    @Test
    fun memberSeesAssignmentsAndPastEmptyState() {
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies) }
        compose.onNodeWithText("Schedule").performClick().assertIsSelected()
        compose.onNodeWithText("Events").assertDoesNotExist()
        compose.onNodeWithText("Upcoming").assertIsSelected()
        compose.onNodeWithText("Prayer Service").assertIsDisplayed()
        compose.onNodeWithText("Seminar").assertDoesNotExist()
        compose.onNodeWithText("+ New Event").assertDoesNotExist()
        compose.onNodeWithText("Past").performClick().assertIsSelected()
        compose.onNodeWithText("Prayer Service").assertDoesNotExist()
        compose.onNodeWithText("No past assignments").assertIsDisplayed()
        compose.onNodeWithText("Your previous assignments will appear here.").assertIsDisplayed()
    }

    /** Gives both periods distinct guidance when a member has no assignments. */
    @Test
    fun memberScheduleExplainsBothEmptyPeriods() {
        val dependencies = ClientDependencies.local(DemoRepositoryData.create().copy(assignments = emptyList()))
        compose.setContent { App(dependencies) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("No upcoming assignments").assertIsDisplayed()
        compose.onNodeWithText("When you’re scheduled for an event, it will appear here.").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "schedule-empty-upcoming.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Past").performClick()
        compose.onNodeWithText("No past assignments").assertIsDisplayed()
        File(context.getExternalFilesDir(null), "schedule-empty-past.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Publishes a draft and returns it to draft, updating the available action and event list. */
    @Test
    fun leaderCanPublishAndUnpublishAnEvent() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "schedule-leader.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Unpublish").assertIsNotEnabled()
        compose.onNodeWithText("Publish").performScrollTo().performClick()
        compose.onNodeWithText("Publish").assertIsNotEnabled()
        compose.onNodeWithText("Unpublish").assertIsEnabled()
        File(context.getExternalFilesDir(null), "chu-43-event-publication.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Draft").assertDoesNotExist()
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Unpublish").performScrollTo().performClick()
        compose.onNodeWithText("Publish").assertIsEnabled()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Draft").assertIsDisplayed()
    }

    /** Requires confirmation before removing an upcoming event and returning to the schedule. */
    @Test
    fun leaderCanCancelAndConfirmUpcomingEventDeletion() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Delete").performScrollTo().performClick()
        compose.onNodeWithText("Delete event?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Seminar").assertIsDisplayed()
        compose.onNodeWithText("Delete").performClick()
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Upcoming").assertIsSelected()
        compose.onNodeWithText("Seminar").assertDoesNotExist()
    }

    /** Leaders can open drafts and reach the guarded editor route from the list. */
    @Test
    fun leaderSeesDraftsAndCanOpenNewEvent() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Draft").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-37-events.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Seminar").assertIsDisplayed()
        compose.onNodeWithText("No assignments").assertIsDisplayed()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Edit Event").assertIsDisplayed()
        compose.onNodeWithText("Seminar").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Seminar").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("Create Event").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Upcoming").assertIsSelected()
    }

    /** A Worship leader can save Practice, and the dropdown excludes the Pastoral event type. */
    @Test
    fun worshipLeaderCanCreatePractice() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("Save").assertIsEnabled()
        compose.onNodeWithText("Church Service").performClick()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onNodeWithText("Practice").assertIsDisplayed()
        compose.onNodeWithText("Thursday of Transformation").assertDoesNotExist()
        File(context.getExternalFilesDir(null), "worship-practice-dropdown.png").outputStream().use {
            compose.onNode(isPopup()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Practice").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Practice").assertIsDisplayed()
    }

    /** A leader in another team sees the ordinary choices without either restricted event type. */
    @Test
    fun otherTeamLeaderDoesNotSeePractice() {
        val seed = DemoRepositoryData.create()
        val team = Team("welcome", "Welcome")
        val leader = FakeNavigationSession("leader-1", team.id, TeamRole.LEADER)
        val dependencies = ClientDependencies.local(seed.copy(
            teams = seed.teams + team,
            memberships = seed.memberships + TeamMembership(leader.userId, team.id, TeamRole.LEADER),
        ))
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("Church Service").performClick()
        compose.onNodeWithText("Tuesday of Impact").assertIsDisplayed()
        compose.onNodeWithText("Thursday of Transformation").assertDoesNotExist()
        compose.onNodeWithText("Practice").assertDoesNotExist()
    }

    /** A stored Pastoral leader can choose and save Thursday of Transformation without selecting assignees. */
    @Test
    fun pastoralLeaderCanCreateThursdayOfTransformation() {
        val seed = DemoRepositoryData.create()
        val team = Team("pastoral", "Pastoral")
        val leader = FakeNavigationSession("leader-1", team.id, TeamRole.LEADER)
        val dependencies = ClientDependencies.local(seed.copy(
            teams = seed.teams + team,
            memberships = seed.memberships + TeamMembership(leader.userId, team.id, TeamRole.LEADER),
        ))
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("Save").assertIsEnabled()
        compose.onNodeWithText("Church Service").performClick()
        compose.onNodeWithText("Practice").assertDoesNotExist()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "pastoral-event-type-dropdown.png").outputStream().use {
            compose.onNode(isPopup()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Thursday of Transformation").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Thursday of Transformation").assertIsDisplayed()
    }

    /** Saves edits to a published event and discards pending details and assignment changes on Cancel. */
    @Test
    fun leaderEditsPublishedEventAndCanCancelFurtherChanges() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onAllNodesWithText("Church Service").onFirst().performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Church Service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Location").assertTextEquals("Example Community Hall")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-40-edit-event.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Location").performTextReplacement("Main hall")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Main hall").assertIsDisplayed()
        compose.onNodeWithText("Sam Member").assertIsDisplayed()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Location").assertTextEquals("Main hall")
        compose.onNodeWithText("Sam Member").performScrollTo().performClick()
        compose.onNodeWithText("Unassigned").performClick()
        compose.onNodeWithContentDescription("Location").performTextReplacement("Side hall")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Main hall").assertIsDisplayed()
        compose.onNodeWithText("Side hall").assertDoesNotExist()
        compose.onNodeWithText("Sam Member").assertIsDisplayed()
    }

    /** Creates an event today and reschedules it with date wheels that skip all earlier dates. */
    @Test
    fun dateWheelsOfferTodayOrLaterWhenCreatingAndRescheduling() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val environment = FixedClientEnvironment(Instant.parse("2032-02-28T10:00:00Z"), TimeZone.of("America/Edmonton"))
        compose.setContent { App(ClientDependencies.appDemo(environment), session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("Church Service").performClick()
        compose.onNodeWithText("Tuesday of Impact").performClick()
        compose.onNodeWithText("Feb 29, 2032").performClick()
        compose.onNodeWithContentDescription("Month").performScrollToIndex(0)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Feb"))
        compose.onNodeWithContentDescription("Day").performScrollToIndex(0)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "28"))
        compose.onNode(hasText("27") and hasAnyAncestor(isDialog())).assertDoesNotExist()
        compose.onNodeWithContentDescription("Year").performScrollToIndex(0)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2032"))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "event-date-picker.png").outputStream().use {
            compose.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Done").assertIsEnabled().performClick()
        compose.onNodeWithText("Feb 28, 2032").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()

        compose.onNodeWithText("Tuesday of Impact").performScrollTo().performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Feb 28, 2032").performClick()
        compose.onNodeWithContentDescription("Month").performScrollToIndex(1)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Mar"))
        compose.onNodeWithContentDescription("Day").performScrollToIndex(0)
        compose.onNodeWithText("Done").assertIsEnabled().performClick()
        compose.onNodeWithText("Mar 1, 2032").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Edit Event").assertDoesNotExist()
        compose.onNodeWithText("Monday, March 1, 2032").assertIsDisplayed()
    }

    /** Scrolls the time wheels, blocks reversed or equal times, and saves the valid draft. */
    @Test
    fun leaderCreatesDraftAfterCorrectingEventTimes() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onAllNodesWithText("Select member").onFirst().performScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog()))
            .performScrollToNode(hasText("Alex Leader"))
        compose.onNodeWithText("Alex Leader").performClick()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-41-assign-members.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Church Service").performClick()
        compose.onNode(hasText("Church Service") and hasAnyAncestor(isPopup())).assertIsDisplayed()
        compose.onNodeWithText("Tuesday of Impact").assertIsDisplayed()
        File(context.getExternalFilesDir(null), "event-type-dropdown.png").outputStream().use {
            compose.onNode(isPopup()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Tuesday of Impact").performClick()
        compose.onNodeWithText("10:00 AM").performClick()
        compose.onNodeWithContentDescription("AM/PM").performTouchInput { swipeUp() }
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "PM"))
        compose.onNodeWithText("Done").assertIsNotEnabled()
        compose.onNode(hasText("Cancel") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("12:00 PM").performClick()
        File(context.getExternalFilesDir(null), "event-time-picker.png").outputStream().use {
            compose.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("AM/PM").performScrollToIndex(0)
        compose.onNodeWithText("Done").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Hour").performScrollToIndex(9)
        compose.onNodeWithText("Done").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Hour").performScrollToIndex(10)
        compose.onNodeWithContentDescription("Minute").performScrollToIndex(30)
        compose.onNodeWithText("Done").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Location").performTextInput("Choir room")
        compose.onNodeWithContentDescription("Notes").performTextInput("Bring sheet music")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Tuesday of Impact").performClick()
        compose.onNodeWithText("Choir room").assertIsDisplayed()
        compose.onNodeWithText("Bring sheet music").assertIsDisplayed()
        compose.onNodeWithText("10:00 AM – 11:30 AM").assertIsDisplayed()
        compose.onNodeWithText("Front Entrance").assertIsDisplayed()
        compose.onNodeWithText("Alex Leader").assertIsDisplayed()
        compose.onNodeWithContentDescription("Confirmed").assertIsDisplayed()
        compose.onNodeWithText("Pending").assertDoesNotExist()
    }

    /** Shows the leader a published occurrence's notes, assigned members and open positions. */
    @Test
    fun leaderDetailsShowPublishedEventAndAssignments() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onAllNodesWithText("Church Service").onFirst().performClick()
        compose.onNodeWithText("Example Community Hall").assertIsDisplayed()
        compose.onNodeWithText("Assignments").assertIsDisplayed()
        compose.onNodeWithText("Sam Member").assertIsDisplayed()
        compose.onNodeWithText("Unassigned").assertIsDisplayed()
        compose.onNodeWithText("Notes").assertIsDisplayed()
        compose.onNodeWithText("Edit").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-38-event-details.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
