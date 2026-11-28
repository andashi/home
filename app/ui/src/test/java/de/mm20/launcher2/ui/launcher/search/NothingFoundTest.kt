package de.mm20.launcher2.ui.launcher.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * When search says it found nothing.
 *
 * Before this there was no such state: a query that matched nothing emitted
 * no items, so the results area looked exactly as it does before anyone
 * types. The two are different answers and looked the same.
 */
class NothingFoundTest {

    /** Every category empty, as the arguments are named in [nothingFound]. */
    private fun call(
        answered: Boolean = true,
        searchEmpty: Boolean = false,
        apps: Collection<*> = emptyList<Any>(),
        workApps: Collection<*> = emptyList<Any>(),
        privateApps: Collection<*> = emptyList<Any>(),
        shortcuts: Collection<*> = emptyList<Any>(),
        contacts: Collection<*> = emptyList<Any>(),
        hidden: Collection<*> = emptyList<Any>(),
    ) = nothingFound(answered, searchEmpty, apps, workApps, privateApps, shortcuts, contacts, hidden)

    @Test
    fun `a query that matched nothing has found nothing`() {
        assertTrue(call())
    }

    @Test
    fun `an empty query has not found nothing, it has not searched`() {
        // The state this exists to be distinguishable from. Before a query
        // the launcher shows the apps it always shows; saying "nothing
        // matches" there would be a lie about a search nobody ran.
        assertFalse(call(searchEmpty = true))
    }

    /**
     * One case per category, so a category dropped from the condition is
     * named by the test that fails rather than by a blank screen. The
     * production call site passes the same six.
     */
    @Test
    fun nothingFoundOverEveryCategory() {
        val one = listOf("a match")
        assertFalse("apps", call(apps = one))
        assertFalse("work apps", call(workApps = one))
        assertFalse("private apps", call(privateApps = one))
        assertFalse("shortcuts", call(shortcuts = one))
        assertFalse("contacts", call(contacts = one))
        // Hidden results are behind a button, but they are a match: the
        // launcher found something and offers to show it.
        assertFalse("hidden", call(hidden = one))
    }

    @Test
    fun `an empty query with results has still not found nothing`() {
        // Control: both halves of the condition must hold. With all apps
        // listed before a query, the categories are not empty either, and
        // neither reason alone may flip the answer.
        assertFalse(call(searchEmpty = true, apps = listOf("every app")))
    }

    @Test
    fun `a query whose search has not delivered has not found nothing yet`() {
        // Type "zzq" (nothing), then "zzqq": the new query is on screen at
        // once, the lists still hold "zzq"'s empty answer, and before this
        // the banner said "nothing matches zzqq" while that search was still
        // running. Every list empty, query not blank - only the readiness
        // tells the two apart.
        assertFalse(call(answered = false))
    }
}
