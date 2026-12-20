package com.frostysys.ui.tv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Zero-dependency ISO/IEC 18004 QR Code Matrix Encoder (Byte Mode, Error Correction Level M, Versions 1..10).
 * Designed for RNA. TV's local Web Companion URL QR pairing (`http://<ip>:49215/?pin=1234`) without inflating APK size.
 */
object RnaQrCodeGenerator {

    data class QrMatrix(
        val size: Int,
        val modules: BooleanArray
    ) {
        fun get(x: Int, y: Int): Boolean = modules[y * size + x]
    }

    private data class VersionEccSpec(
        val version: Int,
        val totalCodewords: Int,
        val eccPerBlock: Int,
        val g1Blocks: Int,
        val g1Data: Int,
        val g2Blocks: Int,
        val g2Data: Int,
        val alignCenters: IntArray
    ) {
        val totalDataCodewords: Int get() = g1Blocks * g1Data + g2Blocks * g2Data
        val matrixSize: Int get() = version * 4 + 17
    }

    // Standard ISO/IEC 18004 Error Correction Level M tables for Versions 1..10
    private val SPECS_M = arrayOf(
        VersionEccSpec(1, 26, 10, 1, 16, 0, 0, intArrayOf()),
        VersionEccSpec(2, 44, 16, 1, 28, 0, 0, intArrayOf(6, 18)),
        VersionEccSpec(3, 70, 26, 1, 44, 0, 0, intArrayOf(6, 22)),
        VersionEccSpec(4, 100, 18, 2, 32, 0, 0, intArrayOf(6, 26)),
        VersionEccSpec(5, 134, 24, 2, 43, 0, 0, intArrayOf(6, 30)),
        VersionEccSpec(6, 172, 16, 4, 27, 0, 0, intArrayOf(6, 34)),
        VersionEccSpec(7, 196, 18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
        VersionEccSpec(8, 242, 22, 2, 38, 2, 39, intArrayOf(6, 24, 42)),
        VersionEccSpec(9, 292, 22, 3, 36, 2, 37, intArrayOf(6, 26, 46)),
        VersionEccSpec(10, 346, 26, 4, 43, 1, 44, intArrayOf(6, 28, 50))
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) {
                x = x xor 0x11D
            }
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun buildRsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun computeEcc(data: ByteArray, eccCount: Int): ByteArray {
        val gen = buildRsGeneratorPoly(eccCount)
        val reg = IntArray(eccCount)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor reg[0]
            System.arraycopy(reg, 1, reg, 0, eccCount - 1)
            reg[eccCount - 1] = 0
            if (factor != 0) {
                for (i in 0 until eccCount) {
                    reg[i] = reg[i] xor gfMul(gen[i + 1], factor)
                }
            }
        }
        return ByteArray(eccCount) { reg[it].toByte() }
    }

    fun encode(text: String): QrMatrix {
        val payload = text.toByteArray(Charsets.UTF_8)
        val spec = SPECS_M.firstOrNull { candidate ->
            val charCountBits = if (candidate.version <= 9) 8 else 16
            val capacityBytes = (candidate.totalDataCodewords * 8 - 4 - charCountBits) / 8
            payload.size <= capacityBytes
        } ?: SPECS_M.last()

        val charCountBits = if (spec.version <= 9) 8 else 16
        val maxPayloadBytes = (spec.totalDataCodewords * 8 - 4 - charCountBits) / 8
        val clippedPayload = if (payload.size <= maxPayloadBytes) payload else payload.copyOf(maxPayloadBytes)

        // 1. Build bit buffer: Mode(0100) + Length + Data + Terminator + ZeroPad + EC/11 Pad
        val bits = ArrayList<Boolean>(spec.totalDataCodewords * 8)
        fun appendBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) {
                bits.add(((value ushr i) and 1) != 0)
            }
        }
        appendBits(0b0100, 4) // Byte mode
        appendBits(clippedPayload.size, charCountBits)
        for (b in clippedPayload) {
            appendBits(b.toInt() and 0xFF, 8)
        }
        val dataBitCap = spec.totalDataCodewords * 8
        val terminatorLen = minOf(4, dataBitCap - bits.size)
        repeat(terminatorLen) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)
        var padIndex = 0
        while (bits.size < dataBitCap) {
            appendBits(if (padIndex % 2 == 0) 0xEC else 0x11, 8)
            padIndex++
        }

        val dataCodewords = ByteArray(spec.totalDataCodewords) { byteIdx ->
            var v = 0
            for (bit in 0 until 8) {
                if (bits[byteIdx * 8 + bit]) v = v or (1 shl (7 - bit))
            }
            v.toByte()
        }

        // 2. Split into EC blocks & interleave
        val blocksData = ArrayList<ByteArray>(spec.g1Blocks + spec.g2Blocks)
        val blocksEcc = ArrayList<ByteArray>(spec.g1Blocks + spec.g2Blocks)
        var offset = 0
        repeat(spec.g1Blocks) {
            val blk = dataCodewords.copyOfRange(offset, offset + spec.g1Data)
            offset += spec.g1Data
            blocksData.add(blk)
            blocksEcc.add(computeEcc(blk, spec.eccPerBlock))
        }
        repeat(spec.g2Blocks) {
            val blk = dataCodewords.copyOfRange(offset, offset + spec.g2Data)
            offset += spec.g2Data
            blocksData.add(blk)
            blocksEcc.add(computeEcc(blk, spec.eccPerBlock))
        }

        val finalBits = ArrayList<Boolean>(spec.totalCodewords * 8 + 7)
        val maxDataLen = maxOf(spec.g1Data, spec.g2Data)
        for (i in 0 until maxDataLen) {
            for (blk in blocksData) {
                if (i < blk.size) {
                    val v = blk[i].toInt() and 0xFF
                    for (b in 7 downTo 0) finalBits.add(((v ushr b) and 1) != 0)
                }
            }
        }
        for (i in 0 until spec.eccPerBlock) {
            for (ecc in blocksEcc) {
                val v = ecc[i].toInt() and 0xFF
                for (b in 7 downTo 0) finalBits.add(((v ushr b) and 1) != 0)
            }
        }
        val remainderBits = when (spec.version) {
            in 2..6 -> 7
            else -> 0
        }
        repeat(remainderBits) { finalBits.add(false) }

        // 3. Place function patterns into matrix
        val n = spec.matrixSize
        val baseModules = BooleanArray(n * n)
        val isFunction = BooleanArray(n * n)

        fun setFn(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until n && y in 0 until n) {
                val idx = y * n + x
                baseModules[idx] = dark
                isFunction[idx] = true
            }
        }

        fun drawFinder(topX: Int, topY: Int) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val xx = topX + dx
                    val yy = topY + dy
                    if (xx !in 0 until n || yy !in 0 until n) continue
                    val dist = maxOf(kotlin.math.abs(dx - 3), kotlin.math.abs(dy - 3))
                    val dark = dist != 2 && dist != 4
                    setFn(xx, yy, dark)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(n - 7, 0)
        drawFinder(0, n - 7)

        // Timing patterns
        for (i in 8 until n - 8) {
            val dark = (i % 2 == 0)
            setFn(i, 6, dark)
            setFn(6, i, dark)
        }

        // Alignment patterns
        val centers = spec.alignCenters
        for (cy in centers) {
            for (cx in centers) {
                if (isFunction[cy * n + cx]) continue // Skip corners occupied by finder patterns
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFn(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Reserve format info cells
        for (i in 0..8) {
            if (i != 6) {
                setFn(8, i, false)
                setFn(i, 8, false)
            }
        }
        for (i in n - 8 until n) {
            setFn(i, 8, false)
            if (i != n - 8) setFn(8, i, false)
        }

        // Dark module (must remain dark after format reservation)
        setFn(8, n - 8, true)

        // Reserve & write Version Info (Version >= 7)
        if (spec.version >= 7) {
            val verBits = computeVersionInfoBits(spec.version)
            for (i in 0 until 18) {
                val bit = ((verBits ushr i) and 1) != 0
                val a = n - 11 + (i % 3)
                val b = i / 3
                setFn(a, b, bit)
                setFn(b, a, bit)
            }
        }

        // 4. Write data bits in canonical alternating upward/downward 2-column zig-zag
        var bitIdx = 0
        var rightCol = n - 1
        var upward = true
        while (rightCol >= 1) {
            if (rightCol == 6) rightCol-- // Skip vertical timing strip
            for (vertStep in 0 until n) {
                val y = if (upward) n - 1 - vertStep else vertStep
                for (dx in 0..1) {
                    val x = rightCol - dx
                    val idx = y * n + x
                    if (!isFunction[idx]) {
                        val dark = if (bitIdx < finalBits.size) finalBits[bitIdx] else false
                        baseModules[idx] = dark
                        bitIdx++
                    }
                }
            }
            upward = !upward
            rightCol -= 2
        }

        // 5. Evaluate all 8 mask patterns and choose minimum penalty
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestModules = baseModules

        for (mask in 0 until 8) {
            val candidate = baseModules.copyOf()
            for (y in 0 until n) {
                for (x in 0 until n) {
                    val idx = y * n + x
                    if (!isFunction[idx] && isMaskInverted(mask, x, y)) {
                        candidate[idx] = !candidate[idx]
                    }
                }
            }
            drawFormatBits(candidate, n, mask)
            val penalty = computePenaltyScore(candidate, n)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestModules = candidate
            }
        }

        return QrMatrix(size = n, modules = bestModules)
    }

    private fun isMaskInverted(mask: Int, x: Int, y: Int): Boolean = when (mask) {
        0 -> (x + y) % 2 == 0
        1 -> y % 2 == 0
        2 -> x % 3 == 0
        3 -> (x + y) % 3 == 0
        4 -> ((y / 2) + (x / 3)) % 2 == 0
        5 -> ((x * y) % 2 + (x * y) % 3) == 0
        6 -> (((x * y) % 2 + (x * y) % 3) % 2) == 0
        else -> (((x + y) % 2 + (x * y) % 3) % 2) == 0
    }

    private fun computeFormatInfoBits(mask: Int): Int {
        // Error Correction Level M = 00
        val data = (0b00 shl 3) or (mask and 0x7)
        var rem = data shl 10
        val poly = 0x537
        for (bit in 14 downTo 10) {
            if (((rem ushr bit) and 1) != 0) {
                rem = rem xor (poly shl (bit - 10))
            }
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    private fun computeVersionInfoBits(version: Int): Int {
        var rem = version shl 12
        val poly = 0x1F25
        for (bit in 17 downTo 12) {
            if (((rem ushr bit) and 1) != 0) {
                rem = rem xor (poly shl (bit - 12))
            }
        }
        return (version shl 12) or rem
    }

    private fun drawFormatBits(modules: BooleanArray, n: Int, mask: Int) {
        val bits = computeFormatInfoBits(mask)
        for (i in 0..5) {
            val b = ((bits ushr i) and 1) != 0
            modules[i * n + 8] = b
        }
        modules[7 * n + 8] = ((bits ushr 6) and 1) != 0
        modules[8 * n + 8] = ((bits ushr 7) and 1) != 0
        modules[8 * n + 7] = ((bits ushr 8) and 1) != 0
        for (i in 9..14) {
            val b = ((bits ushr i) and 1) != 0
            modules[8 * n + (14 - i)] = b
        }

        for (i in 0..7) {
            val b = ((bits ushr i) and 1) != 0
            modules[8 * n + (n - 1 - i)] = b
        }
        for (i in 8..14) {
            val b = ((bits ushr i) and 1) != 0
            modules[(n - 15 + i) * n + 8] = b
        }
    }

    private fun computePenaltyScore(m: BooleanArray, n: Int): Int {
        var penalty = 0
        // Rule 1: 5+ consecutive same-color modules in rows & cols
        for (y in 0 until n) {
            var runColor = m[y * n]
            var runLen = 1
            for (x in 1 until n) {
                val c = m[y * n + x]
                if (c == runColor) {
                    runLen++
                    if (runLen == 5) penalty += 3 else if (runLen > 5) penalty += 1
                } else {
                    runColor = c
                    runLen = 1
                }
            }
        }
        for (x in 0 until n) {
            var runColor = m[x]
            var runLen = 1
            for (y in 1 until n) {
                val c = m[y * n + x]
                if (c == runColor) {
                    runLen++
                    if (runLen == 5) penalty += 3 else if (runLen > 5) penalty += 1
                } else {
                    runColor = c
                    runLen = 1
                }
            }
        }
        // Rule 2: 2x2 blocks of same color
        for (y in 0 until n - 1) {
            for (x in 0 until n - 1) {
                val c = m[y * n + x]
                if (m[y * n + x + 1] == c && m[(y + 1) * n + x] == c && m[(y + 1) * n + x + 1] == c) {
                    penalty += 3
                }
            }
        }
        // Rule 3: 1:1:3:1:1 finder-like ratio with 4 light modules on either side
        fun hasFinderRatio(line: BooleanArray): Int {
            var count = 0
            for (i in 0..line.size - 11) {
                val a = line[i] && !line[i + 1] && line[i + 2] && line[i + 3] && line[i + 4] &&
                    !line[i + 5] && line[i + 6] && !line[i + 7] && !line[i + 8] && !line[i + 9] && !line[i + 10]
                val b = !line[i] && !line[i + 1] && !line[i + 2] && !line[i + 3] && line[i + 4] &&
                    !line[i + 5] && line[i + 6] && line[i + 7] && line[i + 8] && !line[i + 9] && line[i + 10]
                if (a || b) count += 40
            }
            return count
        }
        val rowBuf = BooleanArray(n)
        for (y in 0 until n) {
            for (x in 0 until n) rowBuf[x] = m[y * n + x]
            penalty += hasFinderRatio(rowBuf)
        }
        for (x in 0 until n) {
            for (y in 0 until n) rowBuf[y] = m[y * n + x]
            penalty += hasFinderRatio(rowBuf)
        }
        // Rule 4: Balance of dark modules
        var darkCount = 0
        for (b in m) if (b) darkCount++
        val total = n * n
        val fivePctDiff = kotlin.math.abs((darkCount * 20) / total - 10)
        penalty += fivePctDiff * 10
        return penalty
    }
}

@Composable
fun RnaQrCodeView(
    payload: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    quietZonePadding: Dp = 8.dp
) {
    val qr = remember(payload) { RnaQrCodeGenerator.encode(payload) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color.White)
            .padding(quietZonePadding)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val moduleW = size.width / qr.size
            val moduleH = size.height / qr.size
            val cellSize = Size(moduleW + 0.35f, moduleH + 0.35f)
            for (y in 0 until qr.size) {
                for (x in 0 until qr.size) {
                    if (qr.get(x, y)) {
                        drawRect(
                            color = Color(0xFF0A0D14),
                            topLeft = Offset(x * moduleW, y * moduleH),
                            size = cellSize
                        )
                    }
                }
            }
        }
    }
}
