package com.frostysys.ui.tv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ApkEditTarget(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val sourceApkPath: String,
    val iconBitmap: ImageBitmap? = null
)

data class ApkEditRequest(
    val sourceApkPath: String,
    val originalPackageName: String,
    val originalAppName: String,
    val newAppName: String,
    val newPackageName: String,
    val newVersionName: String,
    val newVersionCode: Long,
    val customLogoPath: String? = null
)

data class ApkEditBuildResult(
    val success: Boolean,
    val outputFile: File? = null,
    val message: String
)

/**
 * Pure-Kotlin APK Editor, Binary AXML AndroidManifest.xml Patcher, Icon Replacer,
 * and v1 JAR APK Signer (`MANIFEST.MF`, `CERT.SF`, `CERT.RSA`).
 *
 * Produces genuinely modified, validly signed, installable `.apk` files saved to
 * `Downloads/RNA_Edited_APKs/`.
 */
object RnaApkEditorEngine {

    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_TYPE = 0x0003
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102

    private const val ATTR_ID_LABEL = 0x01010001
    private const val ATTR_ID_VERSION_CODE = 0x0101021B
    private const val ATTR_ID_VERSION_NAME = 0x0101021C

    private const val TYPE_STRING = 0x03
    private const val TYPE_INT_DEC = 0x10

    suspend fun buildEditedApk(
        context: Context,
        request: ApkEditRequest,
        onStage: (String, Float) -> Unit
    ): ApkEditBuildResult = withContext(Dispatchers.IO) {
        val srcFile = File(request.sourceApkPath)
        if (!srcFile.exists() || !srcFile.canRead()) {
            return@withContext ApkEditBuildResult(false, null, "Cannot read source APK at ${request.sourceApkPath}")
        }

        try {
            onStage("Reading APK package structure...", 0.12f)
            val customBitmap = request.customLogoPath?.takeIf { it.isNotBlank() }?.let { path ->
                runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
            }

            val outDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(context.filesDir, "edited_apks"),
                "RNA_Edited_APKs"
            ).apply { mkdirs() }

            val safeName = request.newAppName.ifBlank { request.originalAppName }
                .replace("[^a-zA-Z0-9._-]".toRegex(), "_")
                .take(40)
            val safeVer = request.newVersionName.ifBlank { "1.0" }
                .replace("[^a-zA-Z0-9._-]".toRegex(), "_")
            val outApk = File(outDir, "${safeName}_v${safeVer}_edited.apk")

            val sha256 = MessageDigest.getInstance("SHA-256")
            val manifestEntries = LinkedHashMap<String, String>()

            onStage("Patching AndroidManifest.xml & resources...", 0.35f)
            ZipFile(srcFile).use { zipIn ->
                val entriesList = zipIn.entries().toList()
                val totalEntries = entriesList.size.coerceAtLeast(1)

                ZipOutputStream(FileOutputStream(outApk)).use { zipOut ->
                    entriesList.forEachIndexed { idx, entry ->
                        val name = entry.name
                        if (entry.isDirectory) return@forEachIndexed
                        // Strip previous APK v1 signatures so our fresh signature validates cleanly
                        if (name.startsWith("META-INF/", ignoreCase = true) && (
                                name.equals("META-INF/MANIFEST.MF", ignoreCase = true) ||
                                    name.endsWith(".SF", ignoreCase = true) ||
                                    name.endsWith(".RSA", ignoreCase = true) ||
                                    name.endsWith(".DSA", ignoreCase = true) ||
                                    name.endsWith(".EC", ignoreCase = true)
                                )
                        ) {
                            return@forEachIndexed
                        }

                        val rawBytes = zipIn.getInputStream(entry).use { it.readBytes() }
                        val finalBytes = when {
                            name == "AndroidManifest.xml" -> {
                                patchBinaryAndroidManifest(
                                    originalBytes = rawBytes,
                                    oldPackageName = request.originalPackageName,
                                    newPackageName = request.newPackageName.trim().ifBlank { request.originalPackageName },
                                    newAppName = request.newAppName.trim().ifBlank { request.originalAppName },
                                    newVersionName = request.newVersionName.trim(),
                                    newVersionCode = request.newVersionCode
                                )
                            }
                            customBitmap != null && isLauncherIconPngEntry(name) -> {
                                encodeScaledPngForEntry(customBitmap, name) ?: rawBytes
                            }
                            else -> rawBytes
                        }

                        val keepStored = entry.method == ZipEntry.STORED ||
                            name.equals("resources.arsc", ignoreCase = true) ||
                            name.endsWith(".so", ignoreCase = true)

                        writeZipEntry(zipOut, name, finalBytes, keepStored)

                        sha256.reset()
                        val digestB64 = Base64.encodeToString(sha256.digest(finalBytes), Base64.NO_WRAP)
                        manifestEntries[name] = digestB64

                        if (idx % 25 == 0) {
                            val pct = 0.35f + (0.45f * idx.toFloat() / totalEntries.toFloat())
                            onStage("Repackaging APK entries ($idx/$totalEntries)...", pct)
                        }
                    }

                    // Sign APK with v1 JAR Signature (MANIFEST.MF + CERT.SF + CERT.RSA)
                    onStage("Signing APK with SHA-256 RSA certificate...", 0.88f)
                    val keyPair = getOrCreateApkSignerKeyPair(context)
                    val cert = RnaX509CertGenerator.generateSelfSignedCert(keyPair, "CN=RNA-TV-APK-Editor")

                    val mfBuilder = StringBuilder()
                    mfBuilder.append("Manifest-Version: 1.0\r\n")
                    mfBuilder.append("Created-By: RNA. TV APK Editor\r\n\r\n")
                    val sfSectionDigests = LinkedHashMap<String, String>()
                    for ((entryName, digestB64) in manifestEntries) {
                        val section = "Name: $entryName\r\nSHA-256-Digest: $digestB64\r\n\r\n"
                        mfBuilder.append(section)
                        sha256.reset()
                        sfSectionDigests[entryName] = Base64.encodeToString(
                            sha256.digest(section.toByteArray(StandardCharsets.UTF_8)),
                            Base64.NO_WRAP
                        )
                    }
                    val mfBytes = mfBuilder.toString().toByteArray(StandardCharsets.UTF_8)
                    sha256.reset()
                    val mfWholeDigest = Base64.encodeToString(sha256.digest(mfBytes), Base64.NO_WRAP)

                    val sfBuilder = StringBuilder()
                    sfBuilder.append("Signature-Version: 1.0\r\n")
                    sfBuilder.append("Created-By: RNA. TV APK Editor\r\n")
                    sfBuilder.append("SHA-256-Digest-Manifest: $mfWholeDigest\r\n\r\n")
                    for ((entryName, secDigest) in sfSectionDigests) {
                        sfBuilder.append("Name: $entryName\r\n")
                        sfBuilder.append("SHA-256-Digest: $secDigest\r\n\r\n")
                    }
                    val sfBytes = sfBuilder.toString().toByteArray(StandardCharsets.UTF_8)
                    val rsaBytes = RnaX509CertGenerator.buildPkcs7SignedData(cert, keyPair.private, sfBytes)

                    writeZipEntry(zipOut, "META-INF/MANIFEST.MF", mfBytes, stored = false)
                    writeZipEntry(zipOut, "META-INF/CERT.SF", sfBytes, stored = false)
                    writeZipEntry(zipOut, "META-INF/CERT.RSA", rsaBytes, stored = false)
                }
            }

            customBitmap?.recycle()
            onStage("Done! Saved to Downloads/RNA_Edited_APKs", 1f)
            ApkEditBuildResult(
                success = true,
                outputFile = outApk,
                message = "Saved signed APK: Downloads/RNA_Edited_APKs/${outApk.name}"
            )
        } catch (e: Exception) {
            ApkEditBuildResult(false, null, "APK build failed: ${e.message}")
        }
    }

    private fun isLauncherIconPngEntry(entryName: String): Boolean {
        val lower = entryName.lowercase()
        if (!lower.endsWith(".png")) return false
        if (!lower.startsWith("res/")) return false
        val fileName = lower.substringAfterLast("/")
        return fileName.contains("ic_launcher") ||
            fileName.contains("app_icon") ||
            fileName.contains("ic_app") ||
            fileName == "icon.png" ||
            fileName.contains("tv_banner")
    }

    private fun encodeScaledPngForEntry(src: Bitmap, entryName: String): ByteArray? {
        return runCatching {
            val lower = entryName.lowercase()
            val (w, h) = when {
                lower.contains("banner") -> 320 to 180
                lower.contains("xxxhdpi") -> 192 to 192
                lower.contains("xxhdpi") -> 144 to 144
                lower.contains("xhdpi") -> 96 to 96
                lower.contains("hdpi") -> 72 to 72
                lower.contains("mdpi") -> 48 to 48
                else -> 128 to 128
            }
            val scaled = Bitmap.createScaledBitmap(src, w, h, true)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 95, baos)
            if (scaled !== src) scaled.recycle()
            baos.toByteArray()
        }.getOrNull()
    }

    private fun writeZipEntry(zipOut: ZipOutputStream, name: String, data: ByteArray, stored: Boolean) {
        val outEntry = ZipEntry(name)
        if (stored) {
            outEntry.method = ZipEntry.STORED
            outEntry.size = data.size.toLong()
            outEntry.compressedSize = data.size.toLong()
            val crc = CRC32().apply { update(data) }
            outEntry.crc = crc.value
        } else {
            outEntry.method = ZipEntry.DEFLATED
        }
        zipOut.putNextEntry(outEntry)
        zipOut.write(data)
        zipOut.closeEntry()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // PURE-KOTLIN BINARY ANDROIDMANIFEST.XML (AXML) PATCHER
    // ══════════════════════════════════════════════════════════════════════════

    private fun patchBinaryAndroidManifest(
        originalBytes: ByteArray,
        oldPackageName: String,
        newPackageName: String,
        newAppName: String,
        newVersionName: String,
        newVersionCode: Long
    ): ByteArray {
        return runCatching {
            val bb = ByteBuffer.wrap(originalBytes).order(ByteOrder.LITTLE_ENDIAN)
            val fileType = bb.short.toInt() and 0xFFFF
            val fileHeaderSize = bb.short.toInt() and 0xFFFF
            val fileSize = bb.int
            if (fileType != RES_XML_TYPE || fileHeaderSize != 8 || fileSize > originalBytes.size + 16) {
                return originalBytes
            }

            // Locate StringPool chunk (always first chunk right at offset 8)
            val spOffset = fileHeaderSize
            val spType = bb.getShort(spOffset).toInt() and 0xFFFF
            val spHeaderSize = bb.getShort(spOffset + 2).toInt() and 0xFFFF
            val spChunkSize = bb.getInt(spOffset + 4)
            if (spType != RES_STRING_POOL_TYPE || spChunkSize <= spHeaderSize) {
                return originalBytes
            }

            val stringCount = bb.getInt(spOffset + 8)
            val styleCount = bb.getInt(spOffset + 12)
            val flags = bb.getInt(spOffset + 16)
            val stringsStart = bb.getInt(spOffset + 20)
            val stylesStart = bb.getInt(spOffset + 24)
            val isUtf8 = (flags and (1 shl 8)) != 0

            val strings = ArrayList<String>(stringCount + 6)
            val offsetsBase = spOffset + spHeaderSize
            val dataBase = spOffset + stringsStart

            for (i in 0 until stringCount) {
                val strOff = bb.getInt(offsetsBase + i * 4)
                val pos = dataBase + strOff
                strings.add(if (isUtf8) readAxmlUtf8(originalBytes, pos) else readAxmlUtf16(originalBytes, pos))
            }

            val rawStylesBytes = if (styleCount > 0 && stylesStart > 0 && stylesStart < spChunkSize) {
                originalBytes.copyOfRange(spOffset + stylesStart, spOffset + spChunkSize)
            } else {
                ByteArray(0)
            }
            val rawStyleOffsetsBytes = if (styleCount > 0) {
                originalBytes.copyOfRange(
                    offsetsBase + stringCount * 4,
                    offsetsBase + (stringCount + styleCount) * 4
                )
            } else {
                ByteArray(0)
            }

            // Copy the rest of the XML body (everything after StringPool) into a mutable buffer
            val bodyStart = spOffset + spChunkSize
            val bodyBytes = originalBytes.copyOfRange(bodyStart, originalBytes.size)
            val bodyBb = ByteBuffer.wrap(bodyBytes).order(ByteOrder.LITTLE_ENDIAN)

            // Parse Resource Map (maps string pool indices -> Android framework attr resource IDs)
            var resourceIds = IntArray(0)
            var scan = 0
            while (scan + 8 <= bodyBytes.size) {
                val cType = bodyBb.getShort(scan).toInt() and 0xFFFF
                val cHead = bodyBb.getShort(scan + 2).toInt() and 0xFFFF
                val cSize = bodyBb.getInt(scan + 4)
                if (cSize <= 0 || scan + cSize > bodyBytes.size) break
                if (cType == RES_XML_RESOURCE_MAP_TYPE) {
                    val count = (cSize - cHead) / 4
                    resourceIds = IntArray(count) { i -> bodyBb.getInt(scan + cHead + i * 4) }
                    break
                }
                scan += cSize
            }

            // Append new string entries as needed (never shift existing indices!)
            fun addPoolString(value: String): Int {
                val existing = strings.indexOf(value)
                if (existing >= 0) return existing
                strings.add(value)
                return strings.lastIndex
            }

            val pkgChanged = newPackageName.isNotBlank() && newPackageName != oldPackageName
            if (pkgChanged && oldPackageName.isNotBlank()) {
                // Rewrite provider authorities containing the old package name so cloned APKs don't conflict
                for (i in strings.indices) {
                    val s = strings[i]
                    if (s == oldPackageName) {
                        strings[i] = newPackageName
                    } else if (s.startsWith("$oldPackageName.") && (
                            s.contains("provider", ignoreCase = true) ||
                                s.contains("fileprovider", ignoreCase = true) ||
                                s.contains("androidx-startup", ignoreCase = true) ||
                                s.contains("workmanager", ignoreCase = true)
                            )
                    ) {
                        strings[i] = newPackageName + s.removePrefix(oldPackageName)
                    }
                }
            }

            val newPkgIdx = if (pkgChanged) addPoolString(newPackageName) else -1
            val newLabelIdx = if (newAppName.isNotBlank()) addPoolString(newAppName) else -1
            val newVerNameIdx = if (newVersionName.isNotBlank()) addPoolString(newVersionName) else -1

            // Walk all START_ELEMENT chunks in bodyBytes and patch <manifest> & <application> attributes
            var cursor = 0
            while (cursor + 36 <= bodyBytes.size) {
                val cType = bodyBb.getShort(cursor).toInt() and 0xFFFF
                val cHead = bodyBb.getShort(cursor + 2).toInt() and 0xFFFF
                val cSize = bodyBb.getInt(cursor + 4)
                if (cSize <= 0 || cursor + cSize > bodyBytes.size) break

                if (cType == RES_XML_START_ELEMENT_TYPE && cHead >= 16) {
                    val extStart = cursor + cHead
                    val elemNameIdx = bodyBb.getInt(extStart + 4)
                    val attrStart = bodyBb.getShort(extStart + 8).toInt() and 0xFFFF
                    val attrSize = bodyBb.getShort(extStart + 10).toInt() and 0xFFFF
                    val attrCount = bodyBb.getShort(extStart + 12).toInt() and 0xFFFF
                    val elemName = strings.getOrNull(elemNameIdx).orEmpty()

                    if (attrSize >= 20 && (elemName == "manifest" || elemName == "application")) {
                        val attrsBase = extStart + attrStart
                        for (a in 0 until attrCount) {
                            val aOff = attrsBase + a * attrSize
                            if (aOff + 20 > cursor + cSize) break
                            val attrNameIdx = bodyBb.getInt(aOff + 4)
                            val attrName = strings.getOrNull(attrNameIdx).orEmpty()
                            val attrResId = if (attrNameIdx in resourceIds.indices) resourceIds[attrNameIdx] else 0

                            when {
                                elemName == "manifest" && attrName == "package" && newPkgIdx >= 0 -> {
                                    bodyBb.putInt(aOff + 8, newPkgIdx) // rawValue
                                    bodyBb.put(aOff + 15, TYPE_STRING.toByte())
                                    bodyBb.putInt(aOff + 16, newPkgIdx)
                                }
                                elemName == "manifest" && (attrResId == ATTR_ID_VERSION_NAME || attrName == "versionName") && newVerNameIdx >= 0 -> {
                                    bodyBb.putInt(aOff + 8, newVerNameIdx)
                                    bodyBb.put(aOff + 15, TYPE_STRING.toByte())
                                    bodyBb.putInt(aOff + 16, newVerNameIdx)
                                }
                                elemName == "manifest" && (attrResId == ATTR_ID_VERSION_CODE || attrName == "versionCode") && newVersionCode > 0L -> {
                                    bodyBb.putInt(aOff + 8, -1) // no raw string
                                    bodyBb.put(aOff + 15, TYPE_INT_DEC.toByte())
                                    bodyBb.putInt(aOff + 16, newVersionCode.toInt())
                                }
                                elemName == "application" && (attrResId == ATTR_ID_LABEL || attrName == "label") && newLabelIdx >= 0 -> {
                                    bodyBb.putInt(aOff + 8, newLabelIdx)
                                    bodyBb.put(aOff + 15, TYPE_STRING.toByte())
                                    bodyBb.putInt(aOff + 16, newLabelIdx)
                                }
                            }
                        }
                    }
                }
                cursor += cSize
            }

            // Rebuild StringPool chunk in UTF-16LE (always safe, supports all Unicode & emojis cleanly)
            val newStringPool = buildUtf16StringPoolChunk(
                strings = strings,
                styleCount = styleCount,
                rawStyleOffsets = rawStyleOffsetsBytes,
                rawStylesData = rawStylesBytes
            )

            val totalNewSize = 8 + newStringPool.size + bodyBytes.size
            val outBb = ByteBuffer.allocate(totalNewSize).order(ByteOrder.LITTLE_ENDIAN)
            outBb.putShort(RES_XML_TYPE.toShort())
            outBb.putShort(8.toShort())
            outBb.putInt(totalNewSize)
            outBb.put(newStringPool)
            outBb.put(bodyBytes)
            outBb.array()
        }.getOrDefault(originalBytes)
    }

    private fun readAxmlUtf16(bytes: ByteArray, offset: Int): String {
        if (offset + 2 > bytes.size) return ""
        var pos = offset
        var len = ((bytes[pos + 1].toInt() and 0xFF) shl 8) or (bytes[pos].toInt() and 0xFF)
        pos += 2
        if ((len and 0x8000) != 0 && pos + 2 <= bytes.size) {
            val low = ((bytes[pos + 1].toInt() and 0xFF) shl 8) or (bytes[pos].toInt() and 0xFF)
            len = ((len and 0x7FFF) shl 16) or low
            pos += 2
        }
        val byteLen = (len * 2).coerceAtMost((bytes.size - pos).coerceAtLeast(0))
        return String(bytes, pos, byteLen, StandardCharsets.UTF_16LE)
    }

    private fun readAxmlUtf8(bytes: ByteArray, offset: Int): String {
        if (offset >= bytes.size) return ""
        var pos = offset
        val u16LenFirst = bytes[pos++].toInt() and 0xFF
        if ((u16LenFirst and 0x80) != 0 && pos < bytes.size) pos++
        if (pos >= bytes.size) return ""
        var u8Len = bytes[pos++].toInt() and 0xFF
        if ((u8Len and 0x80) != 0 && pos < bytes.size) {
            u8Len = ((u8Len and 0x7F) shl 8) or (bytes[pos++].toInt() and 0xFF)
        }
        val clamped = u8Len.coerceAtMost((bytes.size - pos).coerceAtLeast(0))
        return String(bytes, pos, clamped, StandardCharsets.UTF_8)
    }

    private fun buildUtf16StringPoolChunk(
        strings: List<String>,
        styleCount: Int,
        rawStyleOffsets: ByteArray,
        rawStylesData: ByteArray
    ): ByteArray {
        val headerSize = 28
        val offsetsTableSize = (strings.size * 4) + rawStyleOffsets.size
        val stringsStart = headerSize + offsetsTableSize

        val strOffsets = IntArray(strings.size)
        val strData = ByteArrayOutputStream()
        for (i in strings.indices) {
            strOffsets[i] = strData.size()
            val s = strings[i]
            val charLen = s.length
            if (charLen > 0x7FFF) {
                val hi = ((charLen ushr 16) and 0x7FFF) or 0x8000
                val lo = charLen and 0xFFFF
                strData.write(hi and 0xFF); strData.write((hi ushr 8) and 0xFF)
                strData.write(lo and 0xFF); strData.write((lo ushr 8) and 0xFF)
            } else {
                strData.write(charLen and 0xFF); strData.write((charLen ushr 8) and 0xFF)
            }
            strData.write(s.toByteArray(StandardCharsets.UTF_16LE))
            strData.write(0); strData.write(0)
        }
        // Pad string data to 4-byte boundary
        while (strData.size() % 4 != 0) strData.write(0)

        val strBytes = strData.toByteArray()
        val stylesStart = if (styleCount > 0 && rawStylesData.isNotEmpty()) stringsStart + strBytes.size else 0
        val rawTotal = stringsStart + strBytes.size + rawStylesData.size
        val paddedTotal = (rawTotal + 3) and -4

        val bb = ByteBuffer.allocate(paddedTotal).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(RES_STRING_POOL_TYPE.toShort())
        bb.putShort(headerSize.toShort())
        bb.putInt(paddedTotal)
        bb.putInt(strings.size)
        bb.putInt(styleCount)
        bb.putInt(0) // flags = 0 (UTF-16LE, unsorted)
        bb.putInt(stringsStart)
        bb.putInt(stylesStart)
        strOffsets.forEach { bb.putInt(it) }
        if (rawStyleOffsets.isNotEmpty()) bb.put(rawStyleOffsets)
        bb.put(strBytes)
        if (rawStylesData.isNotEmpty()) bb.put(rawStylesData)
        return bb.array()
    }

    private fun getOrCreateApkSignerKeyPair(context: Context): KeyPair {
        val dir = File(context.filesDir, "rna_apk_signer").apply { mkdirs() }
        val privFile = File(dir, "signer.pk8")
        val pubFile = File(dir, "signer.x509")
        if (privFile.exists() && pubFile.exists()) {
            runCatching {
                val kf = KeyFactory.getInstance("RSA")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(privFile.readBytes()))
                val pub = kf.generatePublic(X509EncodedKeySpec(pubFile.readBytes()))
                return KeyPair(pub, priv)
            }
        }
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val kp = kpg.generateKeyPair()
        runCatching {
            privFile.writeBytes(kp.private.encoded)
            pubFile.writeBytes(kp.public.encoded)
        }
        return kp
    }
}

private enum class ApkEditPopupField {
    NAME,
    LOGO,
    PACKAGE,
    VERSION
}

/**
 * Shared sleek TV-first APK Editor Dialog used in both ADB Tools → Apps AND File Explorer → Apps.
 * Displays a clean 2x2 grid of selectable fields (App Name, App Logo, Package Name, Version).
 * Clicking any field opens a focused pop-up dialog for editing just that attribute.
 */
@Composable
fun RnaApkEditorDialog(
    target: ApkEditTarget,
    onDismiss: () -> Unit,
    onCompleted: (File) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var newAppName by remember(target.packageName) { mutableStateOf(target.appName) }
    var newPackageName by remember(target.packageName) { mutableStateOf(target.packageName) }
    var newVersionName by remember(target.packageName) { mutableStateOf(target.versionName.ifBlank { "1.0" }) }
    var newVersionCodeText by remember(target.packageName) { mutableStateOf(target.versionCode.coerceAtLeast(1L).toString()) }
    var selectedLogoFile by remember(target.packageName) { mutableStateOf<File?>(null) }

    var activePopup by remember { mutableStateOf<ApkEditPopupField?>(null) }
    var localImageFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var isScanningImages by remember { mutableStateOf(false) }

    var isBuilding by remember { mutableStateOf(false) }
    var buildStageText by remember { mutableStateOf("") }
    var buildProgress by remember { mutableFloatStateOf(0f) }
    var builtApkFile by remember { mutableStateOf<File?>(null) }
    var buildError by remember { mutableStateOf<String?>(null) }

    val firstTileFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstTileFocus.requestFocus() }
    }

    val selectedLogoBitmap = remember(selectedLogoFile?.absolutePath) {
        selectedLogoFile?.let { f ->
            runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
        }
    }

    LaunchedEffect(activePopup) {
        if (activePopup == ApkEditPopupField.LOGO && localImageFiles.isEmpty()) {
            isScanningImages = true
            localImageFiles = withContext(Dispatchers.IO) {
                val roots = listOfNotNull(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    Environment.getExternalStorageDirectory()
                ).distinctBy { it.absolutePath }
                val found = mutableListOf<File>()
                val exts = setOf("png", "jpg", "jpeg", "webp")
                for (root in roots) {
                    if (!root.exists() || !root.canRead()) continue
                    runCatching {
                        root.walkTopDown().maxDepth(3).forEach { f ->
                            if (found.size < 40 && f.isFile && f.extension.lowercase() in exts && f.length() in 512L..(15L * 1024L * 1024L)) {
                                if (found.none { it.absolutePath == f.absolutePath }) found.add(f)
                            }
                        }
                    }
                }
                found
            }
            isScanningImages = false
        }
    }

    val isNameEdited = newAppName.trim() != target.appName
    val isLogoEdited = selectedLogoFile != null
    val isPkgEdited = newPackageName.trim() != target.packageName
    val isVersionEdited = newVersionName.trim() != target.versionName.ifBlank { "1.0" } ||
        newVersionCodeText.trim() != target.versionCode.coerceAtLeast(1L).toString()
    val editedCount = listOf(isNameEdited, isLogoEdited, isPkgEdited, isVersionEdited).count { it }

    Dialog(
        onDismissRequest = { if (!isBuilding) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF0A0F1C),
            border = BorderStroke(1.2.dp, Color(0x3838BDF8)),
            modifier = Modifier
                .widthIn(min = 360.dp, max = 660.dp)
                .fillMaxWidth(0.92f)
                .testTag("apk_editor_root_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Sleek Live App Preview Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF141E33))
                            .border(
                                width = 1.2.dp,
                                color = if (isLogoEdited) EmeraldSuccess else Color(0x3338BDF8),
                                shape = RoundedCornerShape(16.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val previewBmp = selectedLogoBitmap ?: target.iconBitmap
                        if (previewBmp != null) {
                            Image(
                                bitmap = previewBmp,
                                contentDescription = newAppName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Android,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = newAppName.ifBlank { target.appName },
                                color = Color.White,
                                fontFamily = DisplayFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (editedCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldSuccess.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = "$editedCount edited",
                                        color = EmeraldSuccess,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${newPackageName.ifBlank { target.packageName }}  •  v${newVersionName.ifBlank { "1.0" }} (${newVersionCodeText.ifBlank { "1" }})",
                            color = Color(0xFF94A3B8),
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                val outFile = builtApkFile
                if (outFile != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF064E3B).copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldSuccess)
                                Text(
                                    text = "Signed APK Ready",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                            Text(
                                text = "Downloads/RNA_Edited_APKs/${outFile.name}",
                                color = Color(0xFFA7F3D0),
                                fontFamily = MonoFontFamily,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ApkEditorActionButton(
                            label = if (RnaAdbEngine.isConnected) "Install via ADB" else "Install APK",
                            icon = Icons.Default.InstallMobile,
                            accent = EmeraldSuccess,
                            modifier = Modifier.weight(1f),
                            testTag = "apk_editor_install_btn"
                        ) {
                            if (RnaAdbEngine.isConnected) {
                                scope.launch {
                                    isBuilding = true
                                    buildStageText = "Installing via ADB..."
                                    buildProgress = 0.5f
                                    val res = RnaAdbEngine.installApkFile(outFile) { p -> buildProgress = p }
                                    isBuilding = false
                                    Toast.makeText(
                                        context,
                                        if (res.success) "Installed $newAppName via ADB" else "ADB install: ${res.error}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            } else {
                                promptInstallApkFile(context, outFile)
                            }
                        }
                        ApkEditorActionButton(
                            label = "Done",
                            icon = Icons.Default.Check,
                            accent = CyanPrimary,
                            modifier = Modifier.weight(0.7f),
                            testTag = "apk_editor_done_btn"
                        ) {
                            onDismiss()
                        }
                    }
                } else {
                    // Sleek 2x2 Field Selector Grid (click any tile to open its focused pop-up)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ApkEditorSelectorTile(
                                title = "App Name",
                                value = newAppName.ifBlank { target.appName },
                                icon = Icons.Default.Edit,
                                accent = CyanPrimary,
                                edited = isNameEdited,
                                testTag = "apk_editor_tile_name",
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(firstTileFocus),
                                onClick = { if (!isBuilding) activePopup = ApkEditPopupField.NAME }
                            )
                            ApkEditorSelectorTile(
                                title = "App Logo",
                                value = selectedLogoFile?.name ?: "Original Icon",
                                icon = Icons.Default.Image,
                                accent = Color(0xFFA78BFA),
                                edited = isLogoEdited,
                                previewBitmap = selectedLogoBitmap ?: target.iconBitmap,
                                testTag = "apk_editor_tile_logo",
                                modifier = Modifier.weight(1f),
                                onClick = { if (!isBuilding) activePopup = ApkEditPopupField.LOGO }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ApkEditorSelectorTile(
                                title = "Package Name",
                                value = newPackageName.ifBlank { target.packageName },
                                icon = Icons.Default.Apps,
                                accent = Color(0xFFFBBF24),
                                edited = isPkgEdited,
                                monoValue = true,
                                testTag = "apk_editor_tile_package",
                                modifier = Modifier.weight(1f),
                                onClick = { if (!isBuilding) activePopup = ApkEditPopupField.PACKAGE }
                            )
                            ApkEditorSelectorTile(
                                title = "Version",
                                value = "v${newVersionName.ifBlank { "1.0" }}  •  Code ${newVersionCodeText.ifBlank { "1" }}",
                                icon = Icons.Default.Tag,
                                accent = EmeraldSuccess,
                                edited = isVersionEdited,
                                monoValue = true,
                                testTag = "apk_editor_tile_version",
                                modifier = Modifier.weight(1f),
                                onClick = { if (!isBuilding) activePopup = ApkEditPopupField.VERSION }
                            )
                        }
                    }

                    if (isBuilding) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(buildStageText, color = CyanPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            LinearProgressIndicator(
                                progress = { buildProgress },
                                color = CyanPrimary,
                                trackColor = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }

                    if (!buildError.isNullOrBlank()) {
                        Text(buildError!!, color = Color(0xFFF87171), fontSize = 12.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ApkEditorActionButton(
                            label = if (isBuilding) "Building..." else "Build New APK",
                            icon = Icons.Default.Build,
                            accent = CyanPrimary,
                            enabled = !isBuilding,
                            modifier = Modifier.weight(1f),
                            testTag = "apk_editor_build_btn"
                        ) {
                            val vCode = newVersionCodeText.toLongOrNull()?.coerceAtLeast(1L) ?: target.versionCode
                            isBuilding = true
                            buildError = null
                            scope.launch {
                                val res = RnaApkEditorEngine.buildEditedApk(
                                    context = context,
                                    request = ApkEditRequest(
                                        sourceApkPath = target.sourceApkPath,
                                        originalPackageName = target.packageName,
                                        originalAppName = target.appName,
                                        newAppName = newAppName.trim().ifBlank { target.appName },
                                        newPackageName = newPackageName.trim().ifBlank { target.packageName },
                                        newVersionName = newVersionName.trim().ifBlank { target.versionName },
                                        newVersionCode = vCode,
                                        customLogoPath = selectedLogoFile?.absolutePath
                                    ),
                                    onStage = { stage, progress ->
                                        buildStageText = stage
                                        buildProgress = progress
                                    }
                                )
                                isBuilding = false
                                if (res.success && res.outputFile != null) {
                                    builtApkFile = res.outputFile
                                    onCompleted(res.outputFile)
                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                } else {
                                    buildError = res.message
                                }
                            }
                        }

                        ApkEditorActionButton(
                            label = "Cancel",
                            icon = Icons.Default.Close,
                            accent = Color(0xFF475569),
                            enabled = !isBuilding,
                            testTag = "apk_editor_cancel_btn"
                        ) {
                            onDismiss()
                        }
                    }
                }
            }
        }
    }

    // Focused Field Pop-up Dialogs
    when (activePopup) {
        ApkEditPopupField.NAME -> {
            var draft by remember(newAppName) { mutableStateOf(newAppName) }
            ApkEditorFieldPopupDialog(
                title = "Edit App Name",
                icon = Icons.Default.Edit,
                accent = CyanPrimary,
                onDismiss = { activePopup = null },
                onSave = {
                    newAppName = draft.trim().ifBlank { target.appName }
                    activePopup = null
                }
            ) { tfColors ->
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("App Name") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apk_editor_app_name_input")
                )
            }
        }

        ApkEditPopupField.PACKAGE -> {
            var draft by remember(newPackageName) { mutableStateOf(newPackageName) }
            ApkEditorFieldPopupDialog(
                title = "Edit Package Name",
                icon = Icons.Default.Apps,
                accent = Color(0xFFFBBF24),
                onDismiss = { activePopup = null },
                onSave = {
                    newPackageName = draft.trim().ifBlank { target.packageName }
                    activePopup = null
                }
            ) { tfColors ->
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.replace(" ", "") },
                    label = { Text("Package ID") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apk_editor_pkg_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ApkEditorActionButton(
                        label = "Clone ID (.clone)",
                        icon = Icons.Default.ContentCopy,
                        accent = Color(0xFF8B5CF6),
                        modifier = Modifier.weight(1f),
                        testTag = "apk_editor_clone_pkg_btn"
                    ) {
                        if (!draft.endsWith(".clone")) {
                            draft = "${target.packageName}.clone"
                        }
                    }
                    ApkEditorActionButton(
                        label = "Reset",
                        icon = Icons.Default.RestartAlt,
                        accent = Color(0xFF64748B),
                        testTag = "apk_editor_reset_pkg_btn"
                    ) {
                        draft = target.packageName
                    }
                }
            }
        }

        ApkEditPopupField.VERSION -> {
            var draftVerName by remember(newVersionName) { mutableStateOf(newVersionName) }
            var draftVerCode by remember(newVersionCodeText) { mutableStateOf(newVersionCodeText) }
            ApkEditorFieldPopupDialog(
                title = "Edit Version",
                icon = Icons.Default.Tag,
                accent = EmeraldSuccess,
                onDismiss = { activePopup = null },
                onSave = {
                    newVersionName = draftVerName.trim().ifBlank { target.versionName.ifBlank { "1.0" } }
                    newVersionCodeText = draftVerCode.filter { it.isDigit() }.ifBlank { target.versionCode.coerceAtLeast(1L).toString() }
                    activePopup = null
                }
            ) { tfColors ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = draftVerName,
                        onValueChange = { draftVerName = it },
                        label = { Text("Version Name") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("apk_editor_ver_name_input")
                    )
                    OutlinedTextField(
                        value = draftVerCode,
                        onValueChange = { draftVerCode = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Version Code") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("apk_editor_ver_code_input")
                    )
                }
            }
        }

        ApkEditPopupField.LOGO -> {
            Dialog(
                onDismissRequest = { activePopup = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF0E1525),
                    border = BorderStroke(1.5.dp, Color(0x66A78BFA)),
                    modifier = Modifier
                        .widthIn(min = 340.dp, max = 580.dp)
                        .fillMaxWidth(0.88f)
                        .testTag("apk_editor_logo_popup")
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = Color(0xFFA78BFA), modifier = Modifier.size(22.dp))
                                Text(
                                    text = "Edit App Logo",
                                    color = Color.White,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (selectedLogoFile != null) {
                                ApkEditorActionButton(
                                    label = "Reset",
                                    icon = Icons.Default.RestartAlt,
                                    accent = Color(0xFF64748B),
                                    testTag = "apk_editor_reset_logo_btn"
                                ) {
                                    selectedLogoFile = null
                                    activePopup = null
                                }
                            }
                        }

                        when {
                            isScanningImages -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = Color(0xFFA78BFA), modifier = Modifier.size(28.dp))
                                }
                            }
                            localImageFiles.isEmpty() -> {
                                Text(
                                    text = "No PNG/JPG images found in Downloads or Pictures.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.sp
                                )
                            }
                            else -> {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(localImageFiles, key = { it.absolutePath }) { imgFile ->
                                        val thumb = remember(imgFile.absolutePath) {
                                            runCatching {
                                                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                                BitmapFactory.decodeFile(imgFile.absolutePath, opts)?.asImageBitmap()
                                            }.getOrNull()
                                        }
                                        val isChosen = selectedLogoFile?.absolutePath == imgFile.absolutePath
                                        val src = remember { MutableInteractionSource() }
                                        val focused by src.collectIsFocusedAsState()
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(86.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (focused || isChosen) Color(0xFF1E3A5F) else Color(0xFF141B2D))
                                                .border(
                                                    width = if (focused || isChosen) 2.dp else 1.dp,
                                                    color = if (focused) Color.White else if (isChosen) EmeraldSuccess else Color.White.copy(alpha = 0.12f),
                                                    shape = RoundedCornerShape(14.dp)
                                                )
                                                .clickable(interactionSource = src, indication = null) {
                                                    selectedLogoFile = imgFile
                                                    activePopup = null
                                                }
                                                .focusable(interactionSource = src)
                                                .padding(8.dp)
                                        ) {
                                            if (thumb != null) {
                                                Image(
                                                    bitmap = thumb,
                                                    contentDescription = imgFile.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = imgFile.name,
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ApkEditorActionButton(
                            label = "Close",
                            icon = Icons.Default.Close,
                            accent = Color(0xFF475569),
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "apk_editor_logo_close_btn"
                        ) { activePopup = null }
                    }
                }
            }
        }

        null -> Unit
    }
}

@Composable
private fun ApkEditorSelectorTile(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    edited: Boolean,
    monoValue: Boolean = false,
    previewBitmap: ImageBitmap? = null,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = when {
            focused -> Color.White
            edited -> accent.copy(alpha = 0.14f)
            else -> Color(0xFF121A2C)
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = when {
                focused -> Color.White
                edited -> accent.copy(alpha = 0.7f)
                else -> Color.White.copy(alpha = 0.12f)
            }
        ),
        modifier = modifier
            .heightIn(min = 94.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .focusable(interactionSource = src)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (focused) Color(0xFF0A0F1C) else accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = if (focused) Color.White else accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        color = if (focused) Color(0xFF0A0F1C) else Color.White,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = if (focused) Color(0xFF0A0F1C) else Color(0xFF64748B),
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = value,
                color = if (focused) Color(0xFF334155) else if (edited) Color.White else Color(0xFF94A3B8),
                fontFamily = if (monoValue) MonoFontFamily else DisplayFontFamily,
                fontWeight = if (edited) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = if (monoValue) 11.5.sp else 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ApkEditorFieldPopupDialog(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    content: @Composable ColumnScope.(TextFieldColors) -> Unit
) {
    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedLabelColor = accent,
        unfocusedLabelColor = Color(0xFF94A3B8)
    )
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        EnableSystemKeyboardInDialog()
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0E1525),
            border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier
                .widthIn(min = 340.dp, max = 500.dp)
                .fillMaxWidth(0.86f)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Text(
                        text = title,
                        color = Color.White,
                        fontFamily = DisplayFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                content(tfColors)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ApkEditorActionButton(
                        label = "Apply",
                        icon = Icons.Default.Check,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                        testTag = "apk_editor_popup_apply_btn",
                        onClick = onSave
                    )
                    ApkEditorActionButton(
                        label = "Cancel",
                        icon = Icons.Default.Close,
                        accent = Color(0xFF475569),
                        testTag = "apk_editor_popup_cancel_btn",
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun ApkEditorActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (focused) Color.White else accent.copy(alpha = if (enabled) 0.24f else 0.1f),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Color.White else accent.copy(alpha = 0.65f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, interactionSource = src, indication = null, onClick = onClick)
            .focusable(enabled = enabled, interactionSource = src)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) Color(0xFF0A0F1C) else Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0F1C) else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
