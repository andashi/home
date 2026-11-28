package de.mm20.launcher2.search

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import de.mm20.launcher2.data.customattrs.CustomAttributesRepository
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.profiles.ProfileManager
import de.mm20.launcher2.searchactions.SearchActionService
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.lang.reflect.Proxy

/**
 * When a search's results answer its own query (#269).
 *
 * The flow starts from the previous query's results so the screen does not
 * blank between keystrokes, and each category replaces its part when it
 * answers. Until every category has, an empty list may be the previous
 * query's, and "nothing on this device matches" said on it named the new
 * query before its search had run.
 */
@RunWith(RobolectricTestRunner::class)
class SearchCompleteTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** A category that answers only when the test says so. */
    private class HeldRepository<T : Searchable> : SearchableRepository<T> {
        val answers = MutableSharedFlow<List<T>>(replay = 1)
        override fun search(query: String): Flow<List<T>> = answers
    }

    private inline fun <reified T : Any> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, m, _ ->
            error("${m.name} is not part of a search")
        } as T

    private val attributes: CustomAttributesRepository =
        Proxy.newProxyInstance(
            CustomAttributesRepository::class.java.classLoader,
            arrayOf(CustomAttributesRepository::class.java),
        ) { _, m, _ ->
            when (m.name) {
                "search" -> flowOf(persistentListOf<Any>())
                "getCustomLabels" -> flowOf(emptyList<Any>())
                else -> error("${m.name} is not part of a search")
            }
        } as CustomAttributesRepository

    private val actions = object : SearchActionService by unused() {
        override suspend fun search(query: String) = flowOf(persistentListOf<de.mm20.launcher2.searchactions.actions.SearchAction>())
    }

    private val permissions = object : PermissionsManager {
        override fun hasPermission(permissionGroup: PermissionGroup): Flow<Boolean> = flowOf(false)
        override fun requestPermission(context: AppCompatActivity, permissionGroup: PermissionGroup) = Unit
        override fun checkPermissionOnce(permissionGroup: PermissionGroup) = false
        override fun checkEnabledInSystem(permissionGroup: PermissionGroup) = false
        override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) = Unit
        override fun reportNotificationListenerState(running: Boolean) = Unit
        override fun reportAccessibilityServiceState(running: Boolean) = Unit
    }

    private val apps = HeldRepository<Application>()
    private val shortcuts = HeldRepository<AppShortcut>()
    private val contacts = HeldRepository<Contact>()

    private fun service() = SearchServiceImpl(
        apps, shortcuts, contacts, actions, attributes, ProfileManager(context, permissions),
    )

    /** The previous query matched nothing: every list empty, and answered. */
    private val previousNothing = SearchResults(
        apps = emptyList(), shortcuts = emptyList(), contacts = emptyList(), complete = true,
    )

    @Test
    fun `the previous query's empty answer is not this query's`() = runTest {
        val seen = mutableListOf<SearchResults>()
        val job = launch { service().search("zzqq", SearchFilters(), previousNothing).collect { seen += it } }
        advanceUntilIdle()

        // The seed: the previous answer, every list empty - the state the
        // banner fired on. It must not claim to answer "zzqq".
        assertTrue("something was emitted", seen.isNotEmpty())
        assertFalse("the seed is not complete", seen.last().complete)

        apps.answers.emit(emptyList()); advanceUntilIdle()
        shortcuts.answers.emit(emptyList()); advanceUntilIdle()
        assertFalse("contacts have not answered yet", seen.last().complete)

        contacts.answers.emit(emptyList()); advanceUntilIdle()
        assertTrue("every category has answered", seen.last().complete)
        job.cancel()
    }

    @Test
    fun `a category left out by the filters is not waited for`() = runTest {
        // With only apps searched, apps answering is the whole answer. A
        // search that waited for categories it never asked passes the case
        // above - which stays green under that break - and never shows the
        // banner; this case and the next one go red on it.
        val seen = mutableListOf<SearchResults>()
        val filters = SearchFilters(apps = true, shortcuts = false, contacts = false)
        val job = launch { service().search("zzqq", filters, previousNothing).collect { seen += it } }
        advanceUntilIdle()
        assertFalse(seen.last().complete)

        apps.answers.emit(emptyList()); advanceUntilIdle()
        assertTrue(seen.last().complete)
        job.cancel()
    }

    @Test
    fun `a search with no category is complete at once`() = runTest {
        val seen = mutableListOf<SearchResults>()
        val filters = SearchFilters(apps = false, shortcuts = false, contacts = false)
        val job = launch { service().search("zzqq", filters, previousNothing).collect { seen += it } }
        advanceUntilIdle()
        assertEquals(true, seen.lastOrNull()?.complete)
        job.cancel()
    }

    @Test
    fun `complete never arrives without every category's answer, even concurrently`() = runBlocking {
        // The three categories answer on a multi-threaded dispatcher at the
        // same moment. With no previous results a category that has not
        // answered is null, so "complete" with a null list is exactly the
        // race this guards: one category declaring the search complete
        // between another's bookkeeping and its results. Results and
        // answers move in one update, so it cannot happen by construction;
        // marking every category answered on the first answer breaks that
        // and reddens this case.
        repeat(200) { round ->
            val apps = HeldRepository<Application>()
            val shortcuts = HeldRepository<AppShortcut>()
            val contacts = HeldRepository<Contact>()
            val service = SearchServiceImpl(
                apps, shortcuts, contacts, actions, attributes, ProfileManager(context, permissions),
            )
            val bad = mutableListOf<SearchResults>()
            withContext(Dispatchers.Default) {
                val job = launch {
                    service.search("q", SearchFilters(), null).collect {
                        if (it.complete && (it.apps == null || it.shortcuts == null || it.contacts == null)) bad += it
                        if (it.complete) cancel()
                    }
                }
                delay(5)
                listOf(
                    launch { apps.answers.emit(emptyList()) },
                    launch { shortcuts.answers.emit(emptyList()) },
                    launch { contacts.answers.emit(emptyList()) },
                ).joinAll()
                withTimeout(5_000) { job.join() }
            }
            assertEquals("round $round: complete without every answer", emptyList<SearchResults>(), bad)
        }
    }
}
