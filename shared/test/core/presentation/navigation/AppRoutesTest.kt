package de.franzsw.ststutor.core.presentation.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppRoutesTest {

    @Test
    fun defaultStartRouteIsLiveTutor() {
        val backStack = NavBackStack<NavKey>(LiveTutorRoute)
        assertEquals(listOf<NavKey>(LiveTutorRoute), backStack.toList())
    }

    @Test
    fun tabSwitchingInstallsSelectedRoute() {
        val backStack = NavBackStack<NavKey>(LiveTutorRoute)

        val switchedToChat = selectTopLevelRoute(backStack, ChatRoute)
        assertTrue(switchedToChat)
        assertEquals(listOf<NavKey>(ChatRoute), backStack.toList())

        val switchedToVocabulary = selectTopLevelRoute(backStack, VocabularyRoute)
        assertTrue(switchedToVocabulary)
        assertEquals(listOf<NavKey>(VocabularyRoute), backStack.toList())

        val switchedToSettings = selectTopLevelRoute(backStack, SettingsRoute)
        assertTrue(switchedToSettings)
        assertEquals(listOf<NavKey>(SettingsRoute), backStack.toList())
    }

    @Test
    fun reselectingActiveRouteIsNoOp() {
        val backStack = NavBackStack<NavKey>(LiveTutorRoute)

        val changed = selectTopLevelRoute(backStack, LiveTutorRoute)
        assertFalse(changed)
        assertEquals(listOf<NavKey>(LiveTutorRoute), backStack.toList())
    }

    @Test
    fun coroutinesTestRunnerWorks() = runTest {
        val backStack = NavBackStack<NavKey>(LiveTutorRoute)
        selectTopLevelRoute(backStack, SettingsRoute)
        assertEquals(SettingsRoute, backStack.lastOrNull())
    }

    @Test
    fun isSettingsDestinationCoversRootAndSubRoutes() {
        assertTrue(isSettingsDestination(SettingsRoute))
        assertTrue(isSettingsDestination(SettingsSetupRoute))
        assertTrue(isSettingsDestination(SettingsPromptRoute))
        assertTrue(isSettingsDestination(SettingsStatsRoute))
        assertFalse(isSettingsDestination(LiveTutorRoute))
        assertFalse(isSettingsDestination(ChatRoute))
        assertFalse(isSettingsDestination(VocabularyRoute))
        assertFalse(isSettingsDestination(null))
    }

    @Test
    fun selectingSettingsFromSubRouteResetsStackToRoot() {
        val backStack = NavBackStack<NavKey>(SettingsRoute, SettingsSetupRoute)

        val changed = selectTopLevelRoute(backStack, SettingsRoute)

        assertTrue(changed)
        assertEquals(listOf<NavKey>(SettingsRoute), backStack.toList())
    }
}
