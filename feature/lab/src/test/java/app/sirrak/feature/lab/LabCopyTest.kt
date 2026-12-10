package app.sirrak.feature.lab

import app.sirrak.core.lab.LabTasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every registered Lab task must resolve its three copy resources, and the Lab may only list real ids. */
class LabCopyTest {

    @Test
    fun everyRegisteredTaskHasItsOwnCopyResources() {
        LabTasks.ordered.forEach { task ->
            val title = LabCopy.title(task.id)
            val summary = LabCopy.summary(task.id)
            val limits = LabCopy.limits(task.id)
            assertNotEquals("title id for " + task.id, 0, title)
            assertNotEquals("summary id for " + task.id, 0, summary)
            assertNotEquals("limits id for " + task.id, 0, limits)
            assertEquals("the three rows must not share a resource", 3, setOf(title, summary, limits).size)
        }
    }

    @Test
    fun theImplementedTaskListOnlyNamesRegisteredTasks() {
        assertTrue(LabImplementedTasks.isNotEmpty())
        LabImplementedTasks.forEach { id ->
            assertTrue("Lab lists unregistered task " + id, LabTasks.byId(id) != null)
        }
        assertEquals(LabImplementedTasks.size, LabImplementedTasks.toSet().size)
    }
}
