package com.example.tsuki.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DataSyncIdSanitizationTest {

    private val client = TSukiInnerTubeClient.getInstance()

    @Test
    fun stripsDoublePipeSuffixFromDataSyncId() {
        assertEquals("115098765432109876543", client.sanitizeDataSyncId("115098765432109876543||0"))
        assertEquals("115098765432109876543", client.sanitizeDataSyncId("115098765432109876543||"))
    }

    @Test
    fun preservesCleanDataSyncId() {
        assertEquals("115098765432109876543", client.sanitizeDataSyncId("115098765432109876543"))
    }

    @Test
    fun returnsNullForBlankOrOnlySuffix() {
        assertNull(client.sanitizeDataSyncId(null))
        assertNull(client.sanitizeDataSyncId(""))
        assertNull(client.sanitizeDataSyncId("   "))
        assertNull(client.sanitizeDataSyncId("||0"))
        assertNull(client.sanitizeDataSyncId("||"))
    }
}
