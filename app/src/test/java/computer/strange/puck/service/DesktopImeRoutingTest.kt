package computer.strange.puck.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopImeRoutingTest {
    @Test
    fun recordsPolicyBeforeChangingItAndRestoresThePreviousDisplayOnSwitch() {
        val fake = ImePolicies(
            mutableMapOf(3 to DISPLAY_IME_POLICY_LOCAL, 4 to DISPLAY_IME_POLICY_LOCAL),
        )
        val displays = mapOf(3 to "monitor-a", 4 to "monitor-b")
        val routing = fake.routing()

        routing.reconcile(displays, 3)
        routing.reconcile(displays, 4)

        assertEquals(
            listOf(
                "save {monitor-a=0}",
                "set 3=1",
                "set 3=0",
                "save {}",
                "save {monitor-b=0}",
                "set 4=1",
            ),
            fake.operations,
        )
        assertEquals(mapOf(3 to DISPLAY_IME_POLICY_LOCAL, 4 to DISPLAY_IME_POLICY_FALLBACK_DISPLAY), fake.live)
    }

    @Test
    fun recoversAfterRestartWhenTheSameMonitorReappearsWithAnotherDisplayId() {
        val fake = ImePolicies(mutableMapOf(3 to DISPLAY_IME_POLICY_LOCAL))
        fake.routing().reconcile(mapOf(3 to "monitor-a"), 3)

        val restarted = fake.routing()
        fake.live[3] = DISPLAY_IME_POLICY_FALLBACK_DISPLAY
        restarted.reconcile(mapOf(3 to "different-monitor"), null)
        assertEquals(mapOf("monitor-a" to DISPLAY_IME_POLICY_LOCAL), fake.saved)
        assertEquals(DISPLAY_IME_POLICY_FALLBACK_DISPLAY, fake.live[3])

        fake.live[8] = DISPLAY_IME_POLICY_FALLBACK_DISPLAY
        restarted.reconcile(mapOf(8 to "monitor-a"), null)
        assertEquals(DISPLAY_IME_POLICY_LOCAL, fake.live[8])
        assertTrue(fake.saved.isEmpty())
    }

    @Test
    fun preservesAnExistingFallbackPolicy() {
        val fake = ImePolicies(mutableMapOf(3 to DISPLAY_IME_POLICY_FALLBACK_DISPLAY))
        val routing = fake.routing()
        routing.reconcile(mapOf(3 to "monitor-a"), 3)
        routing.reconcile(mapOf(3 to "monitor-a"), null)
        assertTrue(fake.operations.isEmpty())
    }

    @Test
    fun doesNotChangePolicyWhenTheJournalCannotBeSaved() {
        val fake = ImePolicies(mutableMapOf(3 to DISPLAY_IME_POLICY_LOCAL))
        fake.journalWritable = false
        fake.routing().reconcile(mapOf(3 to "monitor-a"), 3)
        assertEquals(DISPLAY_IME_POLICY_LOCAL, fake.live[3])
        assertEquals(listOf("save {monitor-a=0}"), fake.operations)
    }

    @Test
    fun retriesRestoringAfterThePolicyServiceRecovers() {
        val fake = ImePolicies(mutableMapOf(3 to DISPLAY_IME_POLICY_LOCAL))
        val routing = fake.routing()
        routing.reconcile(mapOf(3 to "monitor-a"), 3)

        fake.policyWritable = false
        routing.reconcile(mapOf(3 to "monitor-a"), null)
        assertEquals(DISPLAY_IME_POLICY_FALLBACK_DISPLAY, fake.live[3])
        assertEquals(mapOf("monitor-a" to DISPLAY_IME_POLICY_LOCAL), fake.saved)

        fake.policyWritable = true
        routing.reconcile(mapOf(3 to "monitor-a"), null)
        assertEquals(DISPLAY_IME_POLICY_LOCAL, fake.live[3])
        assertTrue(fake.saved.isEmpty())
    }

    @Test
    fun restoresPreviousPolicyWhenAndroidForcesLocalImeDespiteTheFallbackWrite() {
        val fake = ImePolicies(mutableMapOf(3 to DISPLAY_IME_POLICY_LOCAL))
        fake.forceLocal = true
        fake.routing().reconcile(mapOf(3 to "monitor-a"), 3)
        assertEquals(listOf("save {monitor-a=0}", "set 3=1", "set 3=0", "save {}"), fake.operations)
        assertEquals(DISPLAY_IME_POLICY_LOCAL, fake.live[3])
        assertTrue(fake.saved.isEmpty())
    }

    private class ImePolicies(val live: MutableMap<Int, Int>) {
        var saved = emptyMap<String, Int>()
        var journalWritable = true
        var policyWritable = true
        var forceLocal = false
        val operations = mutableListOf<String>()

        fun routing() = DesktopImeRouting(
            loadPolicies = { saved },
            savePolicies = {
                operations.add("save $it")
                if (journalWritable) saved = it
                journalWritable
            },
            getPolicy = { if (forceLocal) DISPLAY_IME_POLICY_LOCAL else live[it] },
            setPolicy = { displayId, policy ->
                operations.add("set $displayId=$policy")
                if (policyWritable) live[displayId] = policy
                policyWritable
            },
        )
    }
}
