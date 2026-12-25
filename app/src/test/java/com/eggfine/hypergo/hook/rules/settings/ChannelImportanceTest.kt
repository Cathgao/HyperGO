package com.eggfine.hypergo.hook.rules.settings

import org.junit.Assert.*
import org.junit.Test

class ChannelImportanceTest {
    private data class Channel(var value: Int)
    private var saved = 2
    private var writes = 0

    private fun submit(current: Int, requested: Int, allow: Boolean = true) =
        saveChannelImportance(current, requested, { Channel(saved) }, { it.value }) { channel, level ->
            channel.value = level
            writes++
            if (allow) saved = channel.value
        }

    @Test fun blockedOrStaleChannelIsNeverEnabledByAnImportanceChange() {
        assertNull(submit(0, 4))
        saved = 0
        assertNull(submit(2, 4))
        assertEquals(0, writes)
    }

    @Test fun failedReadOrSilentlyRejectedWriteDoesNotUpdateTheSelection() {
        assertNull(saveChannelImportance<Channel>(2, 3, { null }, { it.value }) { _, _ -> fail() })
        assertNull(submit(2, 4, allow = false))
        assertEquals(2, saved)
    }

    @Test fun onlyAConfirmedLevelIsPublished() {
        assertNull(submit(2, 0))
        assertNull(submit(2, 5))
        assertEquals(Channel(4), submit(2, 4))
        assertEquals(Channel(4), submit(4, 4))
        assertEquals(1, writes)
    }
}
