package com.edgehybrid.agent.agent

import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException

/** Never expose provider exception messages: they may contain request details or credentials. */
internal object CertificateFailure {
    fun detected(error: Throwable): Boolean {
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        var current: Throwable? = error
        while (current != null && seen.add(current)) {
            if (current is CertificateException || current is CertPathValidatorException) return true
            current = current.cause
        }
        return false
    }

    const val USER_MESSAGE = "The secure connection's certificate could not be verified. Check the phone's date and time, network, and configured cloud endpoint, then retry."
}
