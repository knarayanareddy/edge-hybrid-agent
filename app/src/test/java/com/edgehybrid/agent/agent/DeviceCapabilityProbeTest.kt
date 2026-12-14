package com.edgehybrid.agent.agent

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceCapabilityProbeTest {
    @Test
    fun `classifies reported total memory not marketing capacity`() {
        // The attached S23 Ultra reports ~6.9 GB even though it is sold as 8/12 GB.
        assertEquals(DeviceMemoryClass.EIGHT_GB, classifyMemory(6.9))
        assertEquals(DeviceMemoryClass.EIGHT_GB, classifyMemory(7.2))
        assertEquals(DeviceMemoryClass.TWELVE_GB, classifyMemory(11.0))
        assertEquals(DeviceMemoryClass.SMALL, classifyMemory(3.5))
    }
}
