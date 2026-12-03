package com.edgehybrid.agent

import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.edgehybrid.agent.di.AgentInfrastructureModule
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

/** Offline TLS regression; the self-signed key exists only in the androidTest APK. */
@RunWith(AndroidJUnit4::class)
class NetworkTlsInstrumentedTest {
    private val assets get() = InstrumentationRegistry.getInstrumentation().context.assets
    private val cert: X509Certificate get() = assets.open("tls/loopback-cert.pem").use {
        CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
    }

    @Test fun networkPolicyKeepsLoopbackExceptionWithoutAllowingGlobalCleartext() {
        val policy = NetworkSecurityPolicy.getInstance()
        assertTrue(policy.isCleartextTrafficPermitted("127.0.0.1"))
        assertFalse(policy.isCleartextTrafficPermitted("example.com"))
    }

    @Test fun androidRejectsHostnameBlindTrustChecksWithDomainConfig() {
        val manager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }.trustManagers.filterIsInstance<X509TrustManager>().single()
        val failure = runCatching { manager.checkServerTrusted(arrayOf(cert), "RSA") }.exceptionOrNull()
        assertTrue("Expected the Android hostname-aware trust restriction", failure is CertificateException &&
            failure.message.orEmpty().contains("hostname aware"))
    }

    @Test fun productionHttpClientStreamsWithTrustedTlsAndRejectsBadCertificatesAndHostnames() = runBlocking {
        val previous = HttpsURLConnection.getDefaultSSLSocketFactory()
        val client = AgentInfrastructureModule.provideHttpClient(AgentInfrastructureModule.provideJson())
        try {
            // Default system trust must reject our test-only self-signed certificate.
            val untrusted = withServer { port -> runCatching { client.get("https://localhost:$port/").bodyAsText() } }
            assertTrue("Self-signed certificate should not be trusted by default", untrusted.isFailure)

            // Inject trust for this test certificate only; production configuration is unchanged.
            val trustStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null); setCertificateEntry("test-only", cert)
            }
            val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trustStore) }
            val testContext = SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
            HttpsURLConnection.setDefaultSSLSocketFactory(testContext.socketFactory)
            val success = withServer { port -> client.get("https://localhost:$port/").bodyAsText() }
            assertEquals("data: hello\n\ndata: [DONE]\n\n", success)
            // The same trusted certificate is valid for localhost, not 127.0.0.1.
            val wrongHost = withServer { port -> runCatching { client.get("https://127.0.0.1:$port/").bodyAsText() } }
            assertTrue("Hostname verification must remain enabled", wrongHost.isFailure)
        } finally {
            HttpsURLConnection.setDefaultSSLSocketFactory(previous)
            client.close()
        }
    }

    private suspend fun <T> withServer(block: suspend (Int) -> T): T {
        val keys = KeyStore.getInstance("PKCS12").apply {
            assets.open("tls/loopback-test.p12").use { load(it, "edge-test".toCharArray()) }
        }
        val keyManager = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keys, "edge-test".toCharArray())
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(keyManager.keyManagers, null, null) }
        val server = ssl.serverSocketFactory.createServerSocket(0, 1, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        server.soTimeout = 10_000
        val worker = thread(isDaemon = true, name = "local-tls-test") {
            runCatching {
                server.accept().use { socket ->
                    socket.soTimeout = 5_000
                    val reader = socket.getInputStream().bufferedReader()
                    while (true) { val line = reader.readLine() ?: break; if (line.isEmpty()) break }
                    val body = "data: hello\n\ndata: [DONE]\n\n"
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n" + body).toByteArray())
                }
            }
        }
        return try { block(server.localPort) } finally { server.close(); worker.join(6_000) }
    }
}
