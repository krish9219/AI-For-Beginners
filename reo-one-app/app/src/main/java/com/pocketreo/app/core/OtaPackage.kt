package com.pocketreo.app.core

import java.math.BigInteger
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.security.AlgorithmParameters
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec

/**
 * A Pocket Reo update package: manifest(52) + signature(64) + firmware (tools/ota_sign.py).
 * The pet re-checks everything; the app checks it first so the user gets a clear answer before anything is sent.
 */
class OtaPackage private constructor(val bytes: ByteArray, val manifest: Manifest) {
    data class Manifest(val hw: Int, val keyId: Int, val version: FwVersion, val minFrom: FwVersion, val size: Long, val sha256: ByteArray)

    val beginFrame: ByteArray get() = bytes.copyOfRange(0, BEGIN_LEN)
    val firmware: ByteArray get() = bytes.copyOfRange(BEGIN_LEN, bytes.size)
    val firmwareSize: Int get() = bytes.size - BEGIN_LEN

    /** ECDSA-P256 over SHA-256(manifest), raw r||s, against the given 65-byte uncompressed public key. */
    fun signatureValid(pub65: ByteArray): Boolean = runCatching {
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initVerify(publicKey(pub65))
        sig.update(bytes, 0, MANIFEST_LEN)
        sig.verify(rawToDer(bytes.copyOfRange(MANIFEST_LEN, BEGIN_LEN)))
    }.getOrDefault(false)

    fun firmwareHashValid(): Boolean =
        MessageDigest.getInstance("SHA-256").digest(firmware).contentEquals(manifest.sha256) && firmwareSize.toLong() == manifest.size

    /** Mirror of Ota::checkManifest on the pet. */
    fun check(current: FwVersion, maxSize: Long, devMode: Boolean, devKey: Boolean): Ota.Err = with(manifest) {
        when {
            hw != Ota.HW_REV -> Ota.Err.WrongHardware
            size < 4096 || size > maxSize -> Ota.Err.TooBig
            keyId > 1 -> Ota.Err.KeyNotAllowed
            keyId == 1 && !(devMode && devKey) -> Ota.Err.KeyNotAllowed
            !devMode && version <= current -> Ota.Err.Downgrade
            !devMode && current < minFrom -> Ota.Err.TooOldToUpdate
            else -> Ota.Err.Ok
        }
    }

    companion object {
        const val MANIFEST_LEN = 52
        const val BEGIN_LEN = 116

        fun parse(bytes: ByteArray): OtaPackage? {
            if (bytes.size <= BEGIN_LEN || String(bytes, 0, 6, Charsets.US_ASCII) != "REOFW1") return null
            val m = Manifest(bytes.u8(6), bytes.u8(7), FwVersion(bytes.u32(8)), FwVersion(bytes.u32(12)), bytes.u32(16),
                bytes.copyOfRange(20, 52))
            return OtaPackage(bytes, m)
        }

        fun sha256Hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

        private val p256: ECParameterSpec by lazy {
            AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
                .getParameterSpec(ECParameterSpec::class.java)
        }

        fun publicKey(pub65: ByteArray): java.security.PublicKey {
            require(pub65.size == 65 && pub65[0].toInt() == 4)
            val x = BigInteger(1, pub65.copyOfRange(1, 33)); val y = BigInteger(1, pub65.copyOfRange(33, 65))
            return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), p256))
        }

        fun rawToDer(rs: ByteArray): ByteArray {
            fun int(b: ByteArray): ByteArray {
                var v = b.dropWhile { it.toInt() == 0 }.toByteArray()
                if (v.isEmpty()) v = byteArrayOf(0)
                if (v[0].toInt() and 0x80 != 0) v = byteArrayOf(0) + v
                return byteArrayOf(0x02, v.size.toByte()) + v
            }
            val body = int(rs.copyOfRange(0, 32)) + int(rs.copyOfRange(32, 64))
            return byteArrayOf(0x30, body.size.toByte()) + body
        }

        /** The vendor key compiled into firmware 3.2 (src/ota_pubkey.h). Replace together with the firmware key before selling. */
        val VENDOR_PUBKEY: ByteArray = intArrayOf(0x04,0x3e,0x5e,0x9b,0x28,0xac,0xe4,0x04,0x27,0x22,0xf6,0xff,0x59,0x14,0x52,0x01,0xf1,
            0xa9,0x2c,0x5b,0x6d,0x12,0x0a,0x03,0x53,0x8e,0xf5,0xdd,0x93,0x0d,0xfd,0x0a,0xb2,0x9b,0xe1,0x4b,0x04,0x8a,0x94,0x68,0x50,
            0x3a,0xf7,0x6e,0x7b,0x69,0x54,0x30,0x3e,0x71,0xc5,0xd5,0x82,0xee,0x8d,0x5e,0xa4,0xf8,0x07,0xaa,0xd5,0xeb,0x6e,0x7c,0x0d)
            .map { it.toByte() }.toByteArray()
    }
}
