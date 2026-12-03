package com.edgehybrid.agent.ui

import com.edgehybrid.agent.ui.phone.validPort
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneSetupPortTest {
    @Test fun acceptsOnlyValidTcpPorts() {
        listOf("1", "5555", "65535").forEach { assertTrue(it, validPort(it)) }
        listOf("", "0", "65536", "-1", "not-a-port").forEach { assertFalse(it, validPort(it)) }
    }
}
