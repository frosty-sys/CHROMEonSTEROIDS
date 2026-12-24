package com.frostysys.ui.tv

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket

/**
 * Pure-Kotlin implementation of Android 11+ Wireless Debugging (`adb pair`) cryptographic protocol:
 * - TLS keying material export (`"adb-label\u0000"`, 64 bytes) via platform Conscrypt
 * - BoringSSL-compatible SPAKE2 over Ed25519 (SHA-512 transcript with uint64-LE length prefixes)
 * - HKDF-SHA256 derivation of the AES-128-GCM key (`"adb pairing_auth aes-128-gcm key"`)
 * - PairingPacketHeader framing + AES-128-GCM encrypted PeerInfo exchange
 */
internal object RnaAdbSpake2 {

    private const val PROTOCOL_VERSION: Byte = 1
    private const val TYPE_SPAKE2_MSG: Byte = 0
    private const val TYPE_PEER_INFO: Byte = 1
    private const val PEER_INFO_TYPE_RSA_PUB_KEY: Byte = 0
    private const val PEER_INFO_SIZE = 8192
    private const val EXPORTED_KEY_LENGTH = 64
    private const val GCM_TAG_BITS = 128

    private val CLIENT_NAME = "adb pair client\u0000".toByteArray(StandardCharsets.US_ASCII)
    private val SERVER_NAME = "adb pair server\u0000".toByteArray(StandardCharsets.US_ASCII)
    private val EXPORT_LABEL = "adb-label\u0000"
    private val HKDF_INFO = "adb pairing_auth aes-128-gcm key".toByteArray(StandardCharsets.US_ASCII)

    // Ed25519 parameters
    private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val L: BigInteger = BigInteger.ONE.shiftLeft(252).add(
        BigInteger("27742317777372353535851937790883648493")
    )
    private val D: BigInteger = BigInteger.valueOf(-121665)
        .multiply(BigInteger.valueOf(121666).modInverse(P))
        .mod(P)
    private val TWO_D: BigInteger = D.multiply(BigInteger.valueOf(2)).mod(P)
    private val SQRT_M1: BigInteger = BigInteger.valueOf(2).modPow(P.subtract(BigInteger.ONE).divide(BigInteger.valueOf(4)), P)
    private val P_PLUS_3_DIV_8: BigInteger = P.add(BigInteger.valueOf(3)).divide(BigInteger.valueOf(8))

    // BoringSSL spake25519.c compressed generator points M and N
    private val POINT_M_BYTES = hexToBytes("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")
    private val POINT_N_BYTES = hexToBytes("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778")

    private val IDENTITY = ExtPoint(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

    private val BASE_POINT: ExtPoint by lazy {
        val y = BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(P)).mod(P)
        val x = recoverX(y, 0) ?: error("Invalid Ed25519 base point")
        ExtPoint(x, y, BigInteger.ONE, x.multiply(y).mod(P))
    }

    private val POINT_M: ExtPoint by lazy {
        decodePoint(POINT_M_BYTES) ?: error("Invalid SPAKE2 M point")
    }

    private val POINT_N: ExtPoint by lazy {
        decodePoint(POINT_N_BYTES) ?: error("Invalid SPAKE2 N point")
    }

    private data class ExtPoint(
        val x: BigInteger,
        val y: BigInteger,
        val z: BigInteger,
        val t: BigInteger
    )

    /**
     * Executes the complete Android 11+ wireless debugging pairing handshake over an already
     * handshaked TLS socket using the user's 6-digit pairing code and our ADB RSA public key payload.
     */
    fun performPairingHandshake(
        sslSocket: SSLSocket,
        pairingCode: String,
        rsaPublicKeyPayload: ByteArray
    ) {
        val exported = exportKeyingMaterial(sslSocket, EXPORT_LABEL, EXPORTED_KEY_LENGTH)
        val codeBytes = pairingCode.toByteArray(StandardCharsets.UTF_8)
        val password = ByteArray(codeBytes.size + exported.size)
        var passwordHash: ByteArray? = null
        var privBytes: ByteArray? = null
        var spake2Key: ByteArray? = null
        var aesKey: ByteArray? = null
        var serverPeerInfo: ByteArray? = null
        try {
            System.arraycopy(codeBytes, 0, password, 0, codeBytes.size)
            System.arraycopy(exported, 0, password, codeBytes.size, exported.size)

            val sha512 = MessageDigest.getInstance("SHA-512")
            val hash = sha512.digest(password)
            passwordHash = hash
            val passwordScalar = fromLittleEndian(hash).mod(L)

            // Generate clamped Alice ephemeral scalar (kills small-subgroup torsion)
            val priv = ByteArray(32)
            privBytes = priv
            SecureRandom().nextBytes(priv)
            priv[0] = (priv[0].toInt() and 248).toByte()
            priv[31] = ((priv[31].toInt() and 63) or 64).toByte()
            val x = fromLittleEndian(priv)

            // Alice message: X = x*B + w*M
            val alicePoint = pointAdd(scalarMul(x, BASE_POINT), scalarMul(passwordScalar, POINT_M))
            val aliceMsg = encodePoint(alicePoint)

            val output = sslSocket.outputStream
            val input = DataInputStream(sslSocket.inputStream)

            // 1. Send SPAKE2_MSG
            writePairingPacket(output, TYPE_SPAKE2_MSG, aliceMsg)

            // 2. Receive server SPAKE2_MSG
            val (peerType, bobMsg) = readPairingPacket(input)
            if (peerType != TYPE_SPAKE2_MSG || bobMsg.size != 32) {
                throw IllegalStateException("Unexpected pairing response from TV (type=$peerType, len=${bobMsg.size})")
            }
            val bobPoint = decodePoint(bobMsg)
                ?: throw IllegalStateException("Invalid SPAKE2 point received from TV")

            // 3. Compute shared secret K = x * (Y - w*N)
            val wn = scalarMul(passwordScalar, POINT_N)
            val unblinded = pointAdd(bobPoint, pointNegate(wn))
            val sharedPoint = scalarMul(x, unblinded)
            val sharedBytes = encodePoint(sharedPoint)

            // 4. Compute BoringSSL SPAKE2 transcript hash (SHA-512 with uint64-LE length prefixes)
            val transcript = MessageDigest.getInstance("SHA-512")
            updateWithLengthPrefix(transcript, CLIENT_NAME)
            updateWithLengthPrefix(transcript, SERVER_NAME)
            updateWithLengthPrefix(transcript, aliceMsg)
            updateWithLengthPrefix(transcript, bobMsg)
            updateWithLengthPrefix(transcript, sharedBytes)
            updateWithLengthPrefix(transcript, hash)
            val sKey = transcript.digest()
            spake2Key = sKey

            // 5. Derive AES-128-GCM session key via HKDF-SHA256
            val aKey = hkdfSha256(ikm = sKey, salt = ByteArray(0), info = HKDF_INFO, outLen = 16)
            aesKey = aKey
            val secretKey = SecretKeySpec(aKey, "AES")

            // 6. Encrypt and send our RSA public key PeerInfo (8192 bytes)
            val myPeerInfo = ByteArray(PEER_INFO_SIZE)
            myPeerInfo[0] = PEER_INFO_TYPE_RSA_PUB_KEY
            val copyLen = minOf(rsaPublicKeyPayload.size, PEER_INFO_SIZE - 1)
            System.arraycopy(rsaPublicKeyPayload, 0, myPeerInfo, 1, copyLen)

            val encCipher = Cipher.getInstance("AES/GCM/NoPadding")
            encCipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, nonceForSequence(0L)))
            val encPeerInfo = encCipher.doFinal(myPeerInfo)
            writePairingPacket(output, TYPE_PEER_INFO, encPeerInfo)

            // 7. Read and decrypt server PeerInfo (proves server derived the same pairing code key!)
            val (infoType, encServerInfo) = readPairingPacket(input)
            if (infoType != TYPE_PEER_INFO || encServerInfo.size < 16) {
                throw IllegalStateException("Pairing rejected by TV — verify the 6-digit pairing code and port.")
            }
            val decCipher = Cipher.getInstance("AES/GCM/NoPadding")
            decCipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, nonceForSequence(0L)))
            val decrypted = try {
                decCipher.doFinal(encServerInfo)
            } catch (_: Exception) {
                throw IllegalStateException("Wrong 6-digit pairing code or expired pairing dialog.")
            }
            serverPeerInfo = decrypted
            if (decrypted.size != PEER_INFO_SIZE) {
                throw IllegalStateException("Invalid peer info length received from TV (${decrypted.size}).")
            }
            if (decrypted[0] != PEER_INFO_TYPE_RSA_PUB_KEY) {
                throw IllegalStateException("Unexpected server PeerInfo type (${decrypted[0]}).")
            }
        } finally {
            java.util.Arrays.fill(codeBytes, 0.toByte())
            java.util.Arrays.fill(exported, 0.toByte())
            java.util.Arrays.fill(password, 0.toByte())
            passwordHash?.let { java.util.Arrays.fill(it, 0.toByte()) }
            privBytes?.let { java.util.Arrays.fill(it, 0.toByte()) }
            spake2Key?.let { java.util.Arrays.fill(it, 0.toByte()) }
            aesKey?.let { java.util.Arrays.fill(it, 0.toByte()) }
            serverPeerInfo?.let { java.util.Arrays.fill(it, 0.toByte()) }
        }
    }

    private fun exportKeyingMaterial(sslSocket: SSLSocket, label: String, length: Int): ByteArray {
        val candidates = listOf(
            "com.android.org.conscrypt.Conscrypt",
            "org.conscrypt.Conscrypt"
        )
        var lastError: Throwable? = null
        for (className in candidates) {
            try {
                val cls = Class.forName(className)
                val method = cls.getMethod(
                    "exportKeyingMaterial",
                    SSLSocket::class.java,
                    String::class.java,
                    ByteArray::class.java,
                    Int::class.javaPrimitiveType
                )
                val result = method.invoke(null, sslSocket, label, null, length) as? ByteArray
                if (result != null && result.size == length) {
                    return result
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw IllegalStateException(
            "Android 11+ wireless pairing requires Conscrypt TLS keying material export (${lastError?.javaClass?.simpleName ?: "unavailable"})."
        )
    }

    private fun writePairingPacket(output: OutputStream, type: Byte, payload: ByteArray) {
        val header = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
        header.put(PROTOCOL_VERSION)
        header.put(type)
        header.putInt(payload.size)
        output.write(header.array())
        output.write(payload)
        output.flush()
    }

    private fun readPairingPacket(input: DataInputStream): Pair<Byte, ByteArray> {
        val headerBytes = ByteArray(6)
        input.readFully(headerBytes)
        val buf = ByteBuffer.wrap(headerBytes).order(ByteOrder.BIG_ENDIAN)
        val version = buf.get()
        val type = buf.get()
        val size = buf.int
        if (version != PROTOCOL_VERSION) {
            throw IllegalStateException("Unsupported ADB pairing protocol version: $version")
        }
        if (size < 0 || size > 16_384) {
            throw IllegalStateException("Invalid ADB pairing packet size: $size")
        }
        val payload = ByteArray(size)
        if (size > 0) input.readFully(payload)
        return type to payload
    }

    private fun nonceForSequence(seq: Long): ByteArray {
        val nonce = ByteArray(12)
        ByteBuffer.wrap(nonce).order(ByteOrder.LITTLE_ENDIAN).putLong(seq)
        return nonce
    }

    private fun updateWithLengthPrefix(md: MessageDigest, data: ByteArray) {
        val lenBuf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        lenBuf.putLong(data.size.toLong())
        md.update(lenBuf.array())
        md.update(data)
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, outLen: Int): ByteArray {
        val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prkMac = Mac.getInstance("HmacSHA256")
        prkMac.init(SecretKeySpec(effectiveSalt, "HmacSHA256"))
        val prk = prkMac.doFinal(ikm)

        val out = ByteArrayOutputStream()
        var prev = ByteArray(0)
        var counter = 1
        while (out.size() < outLen) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(prev)
            mac.update(info)
            mac.update(counter.toByte())
            prev = mac.doFinal()
            out.write(prev)
            counter++
        }
        return out.toByteArray().copyOf(outLen)
    }

    // ── Twisted Edwards curve arithmetic (Ed25519) ──

    private fun pointNegate(pt: ExtPoint): ExtPoint {
        return ExtPoint(P.subtract(pt.x).mod(P), pt.y, pt.z, P.subtract(pt.t).mod(P))
    }

    private fun pointAdd(p1: ExtPoint, p2: ExtPoint): ExtPoint {
        val a = p1.y.subtract(p1.x).multiply(p2.y.subtract(p2.x)).mod(P)
        val b = p1.y.add(p1.x).multiply(p2.y.add(p2.x)).mod(P)
        val c = p1.t.multiply(TWO_D).multiply(p2.t).mod(P)
        val d = p1.z.multiply(BigInteger.valueOf(2)).multiply(p2.z).mod(P)
        val e = b.subtract(a).mod(P)
        val f = d.subtract(c).mod(P)
        val g = d.add(c).mod(P)
        val h = b.add(a).mod(P)
        return ExtPoint(
            x = e.multiply(f).mod(P),
            y = g.multiply(h).mod(P),
            z = f.multiply(g).mod(P),
            t = e.multiply(h).mod(P)
        )
    }

    private fun scalarMul(scalar: BigInteger, point: ExtPoint): ExtPoint {
        var result = IDENTITY
        var addend = point
        var k = scalar
        while (k.signum() > 0) {
            if (k.testBit(0)) {
                result = pointAdd(result, addend)
            }
            addend = pointAdd(addend, addend)
            k = k.shiftRight(1)
        }
        return result
    }

    private fun encodePoint(pt: ExtPoint): ByteArray {
        val zInv = pt.z.modInverse(P)
        val x = pt.x.multiply(zInv).mod(P)
        val y = pt.y.multiply(zInv).mod(P)
        val out = toLittleEndian32(y)
        if (x.testBit(0)) {
            out[31] = (out[31].toInt() or 0x80).toByte()
        }
        return out
    }

    private fun decodePoint(bytes: ByteArray): ExtPoint? {
        if (bytes.size != 32) return null
        val sign = (bytes[31].toInt() ushr 7) and 1
        val copy = bytes.copyOf()
        copy[31] = (copy[31].toInt() and 0x7F).toByte()
        val y = fromLittleEndian(copy)
        if (y >= P) return null
        val x = recoverX(y, sign) ?: return null
        return ExtPoint(x, y, BigInteger.ONE, x.multiply(y).mod(P))
    }

    private fun recoverX(y: BigInteger, sign: Int): BigInteger? {
        val y2 = y.multiply(y).mod(P)
        val num = y2.subtract(BigInteger.ONE).mod(P)
        val den = D.multiply(y2).add(BigInteger.ONE).mod(P)
        val x2 = num.multiply(den.modInverse(P)).mod(P)
        if (x2.signum() == 0) {
            return if (sign == 0) BigInteger.ZERO else null
        }
        var x = x2.modPow(P_PLUS_3_DIV_8, P)
        if (x.multiply(x).subtract(x2).mod(P).signum() != 0) {
            x = x.multiply(SQRT_M1).mod(P)
        }
        if (x.multiply(x).subtract(x2).mod(P).signum() != 0) {
            return null
        }
        if ((if (x.testBit(0)) 1 else 0) != sign) {
            x = P.subtract(x)
        }
        return x
    }

    private fun fromLittleEndian(bytes: ByteArray): BigInteger {
        val be = ByteArray(bytes.size)
        for (i in bytes.indices) {
            be[i] = bytes[bytes.size - 1 - i]
        }
        return BigInteger(1, be)
    }

    private fun toLittleEndian32(v: BigInteger): ByteArray {
        val be = v.toByteArray()
        val out = ByteArray(32)
        for (i in 0 until minOf(be.size, 32)) {
            out[i] = be[be.size - 1 - i]
        }
        return out
    }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        var i = 0
        while (i < hex.length) {
            out[i / 2] = hex.substring(i, i + 2).toInt(16).toByte()
            i += 2
        }
        return out
    }
}
