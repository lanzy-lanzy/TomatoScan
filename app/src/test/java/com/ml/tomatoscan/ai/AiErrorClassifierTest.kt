package com.ml.tomatoscan.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class AiErrorClassifierTest {

    @Test
    fun authenticationError_isNotFallbackEligible_andNotRetryable() {
        val fakeKey = "AIzaSyLeakedTestKeyInException1234567"
        val ex = RuntimeException("HTTP 403 API_KEY_INVALID for key=$fakeKey")

        val classified = AiErrorClassifier.classify(ex, knownSecret = fakeKey)

        assertEquals(AiErrorCategory.AUTHENTICATION, classified.category)
        assertFalse("Auth errors must NOT be silently treated as fallback-eligible connectivity failures", classified.isFallbackEligible)
        assertFalse("Auth errors must NOT be retried", AiErrorClassifier.isRetryable(classified))
        assertFalse("Sanitized detail must never leak API key", classified.sanitizedDetail?.contains(fakeKey) == true)
    }

    @Test
    fun connectivityError_isFallbackEligible_andRetryable() {
        val classified = AiErrorClassifier.classify(UnknownHostException("generativelanguage.googleapis.com"))

        assertEquals(AiErrorCategory.CONNECTIVITY, classified.category)
        assertTrue(classified.isFallbackEligible)
        assertTrue(AiErrorClassifier.isRetryable(classified))
    }

    @Test
    fun connectException_isClassifiedAsConnectivity() {
        val classified = AiErrorClassifier.classify(ConnectException("Failed to connect"))

        assertEquals(AiErrorCategory.CONNECTIVITY, classified.category)
        assertTrue(classified.isFallbackEligible)
    }

    @Test
    fun timeoutError_isFallbackEligible_andRetryable() {
        val classified = AiErrorClassifier.classify(SocketTimeoutException("Read timed out"))

        assertEquals(AiErrorCategory.TIMEOUT, classified.category)
        assertTrue(classified.isFallbackEligible)
        assertTrue(AiErrorClassifier.isRetryable(classified))
    }

    @Test
    fun rateLimitError_isFallbackEligible_andNotRetryable() {
        val classified = AiErrorClassifier.classify(RuntimeException("HTTP 429 RESOURCE_EXHAUSTED quota exceeded"))

        assertEquals(AiErrorCategory.RATE_LIMIT, classified.category)
        assertTrue(classified.isFallbackEligible)
        assertFalse(AiErrorClassifier.isRetryable(classified))
    }

    @Test
    fun sslError_isTreatedAsSecurityAuthFailure_notOrdinaryConnectivity() {
        val classified = AiErrorClassifier.classify(SSLHandshakeException("Certificate pinning failed"))

        assertEquals(AiErrorCategory.AUTHENTICATION, classified.category)
        assertFalse(classified.isFallbackEligible)
    }

    @Test
    fun httpStatusClassification_maps401And403ToAuthentication() {
        val err401 = AiErrorClassifier.classifyHttpStatus(401, "Unauthorized")
        val err403 = AiErrorClassifier.classifyHttpStatus(403, "Forbidden")
        val err503 = AiErrorClassifier.classifyHttpStatus(503, "Service Unavailable")

        assertEquals(AiErrorCategory.AUTHENTICATION, err401.category)
        assertFalse(err401.isFallbackEligible)
        assertEquals(AiErrorCategory.AUTHENTICATION, err403.category)
        assertFalse(err403.isFallbackEligible)
        assertEquals(AiErrorCategory.SERVER_ERROR, err503.category)
        assertTrue(err503.isFallbackEligible)
    }
}
