package com.edgehybrid.agent.agent

import java.security.cert.CertificateException
import java.security.cert.CertPathValidatorException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CertificateFailureTest {
    @Test fun recognizesWrappedCertificateFailuresWithoutExposingTheirMessages() {
        val handshake = SSLHandshakeException("sensitive request details").apply {
            initCause(CertificateException("sensitive provider data"))
        }
        assertTrue(CertificateFailure.detected(AgentDisconnectedException("", handshake)))
        assertTrue(CertificateFailure.detected(CertPathValidatorException("details")))
        assertFalse(CertificateFailure.USER_MESSAGE.contains("sensitive"))
    }
    @Test fun ordinaryNetworkErrorsAreNotCertificateFailures() {
        assertFalse(CertificateFailure.detected(java.io.IOException("offline")))
    }
}
