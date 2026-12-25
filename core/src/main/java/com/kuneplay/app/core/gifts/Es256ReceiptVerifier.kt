package com.kuneplay.app.core.gifts

import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

sealed class ReceiptVerificationResult {
    data class Verified(val receipt: SignedGiftReceipt) : ReceiptVerificationResult()
    data class Rejected(val reason: String) : ReceiptVerificationResult()
}

class Es256ReceiptVerifier(
    private val publicKeySpkiBase64: String,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    },
) {
    private val parsedPublicKey: PublicKey? by lazy {
        val clean = publicKeySpkiBase64.trim()
        if (clean.isEmpty()) return@lazy null
        runCatching {
            val der = Base64.getDecoder().decode(clean)
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(der))
        }.getOrNull()
    }

    fun verify(
        envelope: MintGiftReceiptEnvelope,
        expectedUserId: String,
        nowMs: Long,
        clockSkewToleranceMs: Long = MAX_CLOCK_SKEW_MS,
    ): ReceiptVerificationResult {
        val pubKey = parsedPublicKey
            ?: return ReceiptVerificationResult.Rejected("PUBLIC_KEY_MISSING")

        if (expectedUserId.isBlank()) {
            return ReceiptVerificationResult.Rejected("MISSING_USER_ID")
        }

        val payloadB64 = envelope.payloadB64.trim()
        val sigB64 = envelope.signatureB64.trim()
        if (payloadB64.isEmpty() || sigB64.isEmpty()) {
            return ReceiptVerificationResult.Rejected("EMPTY_RECEIPT")
        }

        val rawSig = runCatching { Base64.getUrlDecoder().decode(sigB64) }.getOrNull()
            ?: return ReceiptVerificationResult.Rejected("INVALID_SIGNATURE_ENCODING")

        val derSig = if (rawSig.size == 64) {
            p1363ToDer(rawSig)
        } else {
            rawSig
        }

        val sigOk = runCatching {
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(pubKey)
                update(payloadB64.toByteArray(Charsets.US_ASCII))
                verify(derSig)
            }
        }.getOrDefault(false)

        if (!sigOk) {
            return ReceiptVerificationResult.Rejected("BAD_SIGNATURE")
        }

        val receipt = runCatching {
            val decoded = String(Base64.getUrlDecoder().decode(payloadB64), Charsets.UTF_8)
            json.decodeFromString<SignedGiftReceipt>(decoded)
        }.getOrNull() ?: return ReceiptVerificationResult.Rejected("MALFORMED_PAYLOAD")

        if (receipt.v != 1 || receipt.aud != "euthopiar") {
            return ReceiptVerificationResult.Rejected("UNSUPPORTED_CLAIMS")
        }
        if (receipt.sub != expectedUserId) {
            return ReceiptVerificationResult.Rejected("USER_MISMATCH")
        }
        if (receipt.iatMs > nowMs + clockSkewToleranceMs) {
            return ReceiptVerificationResult.Rejected("ISSUED_IN_FUTURE")
        }
        if (receipt.expMs <= nowMs) {
            return ReceiptVerificationResult.Rejected("RECEIPT_EXPIRED")
        }

        return ReceiptVerificationResult.Verified(receipt)
    }

    companion object {
        const val MAX_CLOCK_SKEW_MS = 5 * 60 * 1000L

        /**
         * Converts WebCrypto / JWS IEEE P1363 raw 64-byte (r || s) ECDSA P-256 signature
         * into ASN.1 DER sequence bytes expected by `SHA256withECDSA`.
         */
        fun p1363ToDer(raw: ByteArray): ByteArray {
            require(raw.size == 64) { "Expected 64-byte P1363 P-256 signature, got ${raw.size}" }
            val r = toDerPositiveInt(raw.copyOfRange(0, 32))
            val s = toDerPositiveInt(raw.copyOfRange(32, 64))
            val contentLen = 2 + r.size + 2 + s.size
            val out = ByteArrayOutputStream(2 + contentLen)
            out.write(0x30)
            out.write(contentLen)
            out.write(0x02)
            out.write(r.size)
            out.write(r)
            out.write(0x02)
            out.write(s.size)
            out.write(s)
            return out.toByteArray()
        }

        private fun toDerPositiveInt(bytes: ByteArray): ByteArray {
            var offset = 0
            while (offset < bytes.size - 1 && bytes[offset] == 0.toByte()) {
                offset++
            }
            val needsLeadingZero = (bytes[offset].toInt() and 0x80) != 0
            val slicedLen = bytes.size - offset
            val out = ByteArray(if (needsLeadingZero) slicedLen + 1 else slicedLen)
            System.arraycopy(bytes, offset, out, if (needsLeadingZero) 1 else 0, slicedLen)
            return out
        }
    }
}
