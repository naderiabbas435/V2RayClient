package com.rayclient.v2ray.parser

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.InflaterInputStream
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed class NpvDecryptOutcome {
    data class Success(
        val links: List<String>,
        val rawBlocks: List<String> = emptyList(),
        val creatorMessage: String = ""
    ) : NpvDecryptOutcome()

    data class NeedsPassword(val creatorMessage: String = "") : NpvDecryptOutcome()
    data class Failure(val reason: String) : NpvDecryptOutcome()
}

object NpvWhiteBoxDecryptor {

    private val SHIFT_ORDER = intArrayOf(0, 5, 10, 15, 4, 9, 14, 3, 8, 13, 2, 7, 12, 1, 6, 11)
    private const val SENTINEL_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=_-"

    private class WhiteBoxTables(
        val ty: LongArray,
        val mbl: LongArray,
        val xt: IntArray,
        val tblLast: IntArray,
        val tblLastV1: IntArray?
    )

    @Volatile
    private var cachedTables: WhiteBoxTables? = null

    @Volatile
    private var cachedGen2Tables: ByteArray? = null

    private fun getTables(context: Context): WhiteBoxTables {
        cachedTables?.let { return it }
        synchronized(this) {
            cachedTables?.let { return it }
            val jsonStr = context.assets.open("npv/npv_tables.json").bufferedReader(StandardCharsets.UTF_8).use {
                it.readText()
            }
            val root = JSONObject(jsonStr)
            val ty = jsonArrayToLongArray(root.getJSONObject("tyBoxes").getJSONArray("data"))
            val mbl = jsonArrayToLongArray(root.getJSONObject("mbl").getJSONArray("data"))
            val xt = jsonArrayToIntArray(root.getJSONObject("xorTable").getJSONArray("data"))
            val tblLast = jsonArrayToIntArray(root.getJSONObject("tboxesLast").getJSONArray("data"))
            val tblLastV1 = if (root.has("tboxesLastV1")) {
                jsonArrayToIntArray(root.getJSONObject("tboxesLastV1").getJSONArray("data"))
            } else {
                try {
                    val b = context.assets.open("npv/tboxes_last_v1.bin").use { it.readBytes() }
                    IntArray(b.size) { idx -> b[idx].toInt() and 0xFF }
                } catch (_: Exception) {
                    null
                }
            }
            return WhiteBoxTables(ty, mbl, xt, tblLast, tblLastV1).also { cachedTables = it }
        }
    }

    private fun getGen2Tables(context: Context): ByteArray {
        cachedGen2Tables?.let { return it }
        synchronized(this) {
            cachedGen2Tables?.let { return it }
            val decompressed = InflaterInputStream(context.assets.open("npv/gen2_tables.bin.z")).use {
                it.readBytes()
            }
            val expected = 13 * 57344 + 4096
            require(decompressed.size == expected) {
                "Invalid gen2 tables size: ${decompressed.size} != $expected"
            }
            cachedGen2Tables = decompressed
            return decompressed
        }
    }

    private fun jsonArrayToLongArray(arr: JSONArray): LongArray {
        val out = LongArray(arr.length())
        for (i in 0 until arr.length()) {
            out[i] = arr.getLong(i) and 0xFFFFFFFFL
        }
        return out
    }

    private fun jsonArrayToIntArray(arr: JSONArray): IntArray {
        val out = IntArray(arr.length())
        for (i in 0 until arr.length()) {
            out[i] = arr.getInt(i)
        }
        return out
    }

    fun decrypt(context: Context, bytes: ByteArray, password: String = ""): NpvDecryptOutcome {
        val (normBytes, textRepr) = normalizeInput(bytes)

        // 1. NPVS Gen-2 (v5)
        if (normBytes.size >= 9 &&
            normBytes[0] == 'N'.code.toByte() &&
            normBytes[1] == 'P'.code.toByte() &&
            normBytes[2] == 'V'.code.toByte() &&
            normBytes[3] == 'S'.code.toByte()
        ) {
            val ver = normBytes[4].toInt() and 0xFF
            return if (ver == 5) {
                decryptNpvsGen2(context, normBytes, password)
            } else if (ver <= 1) {
                decryptNpvsV1(context, normBytes, password)
            } else {
                NpvDecryptOutcome.Failure("Unsupported NPVS version: $ver")
            }
        }

        val rawText = textRepr ?: bytes.toString(StandardCharsets.UTF_8)
        val trimmed = rawText.removePrefix("\uFEFF").trim()

        // 2. NPVO1 open container
        if (trimmed.startsWith("NPVO1")) {
            return decryptOpenNpvo1(trimmed)
        }

        // 3. NPVT1 / NPVTSUB1 white-box AES-CTR
        if (trimmed.contains("NPVT1") || trimmed.contains("NPVTSUB1")) {
            val tables = getTables(context)
            val blocks = decryptNpvtTokens(trimmed, tables)
            if (blocks.isEmpty()) {
                return NpvDecryptOutcome.Failure("Could not decode NPVT1 white-box payload.")
            }
            val allLinks = mutableListOf<String>()
            val allRaw = mutableListOf<String>()
            for (blk in blocks) {
                // Nested NPVS or NPVO1 inside NPVT1
                if (blk.size >= 9 && blk[0] == 'N'.code.toByte() && blk[1] == 'P'.code.toByte() &&
                    blk[2] == 'V'.code.toByte() && blk[3] == 'S'.code.toByte()
                ) {
                    when (val nested = decrypt(context, blk, password)) {
                        is NpvDecryptOutcome.Success -> {
                            allLinks.addAll(nested.links)
                            allRaw.addAll(nested.rawBlocks)
                        }
                        is NpvDecryptOutcome.NeedsPassword -> return nested
                        is NpvDecryptOutcome.Failure -> Unit
                    }
                    continue
                }
                val blkText = decodeSentinels(blk.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trim())
                if (blkText.startsWith("NPVO1")) {
                    val openRes = decryptOpenNpvo1(blkText)
                    if (openRes is NpvDecryptOutcome.Success) {
                        allLinks.addAll(openRes.links)
                        allRaw.addAll(openRes.rawBlocks)
                        continue
                    }
                }
                val extracted = extractLinksFromAnyText(blkText)
                if (extracted.isNotEmpty()) {
                    allLinks.addAll(extracted)
                } else if (blkText.isNotBlank()) {
                    allRaw.add(blkText)
                }
            }
            return if (allLinks.isNotEmpty() || allRaw.isNotEmpty()) {
                NpvDecryptOutcome.Success(allLinks.distinct(), allRaw)
            } else {
                NpvDecryptOutcome.Failure("Decrypted NPVT1 file contained no supported servers.")
            }
        }

        return NpvDecryptOutcome.Failure("Not an NPVT1/NPVS white-box container.")
    }

    private fun normalizeInput(raw: ByteArray): Pair<ByteArray, String?> {
        val text = try {
            raw.toString(StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
        if (text != null) {
            val clean = text.replace(Regex("\\s+"), "")
            if (clean.startsWith("TlBWUw")) {
                try {
                    val decoded = Base64.decode(clean, Base64.DEFAULT)
                    if (decoded.size >= 4 &&
                        decoded[0] == 'N'.code.toByte() &&
                        decoded[1] == 'P'.code.toByte() &&
                        decoded[2] == 'V'.code.toByte() &&
                        decoded[3] == 'S'.code.toByte()
                    ) {
                        return Pair(decoded, text)
                    }
                } catch (_: Exception) {
                }
            }
        }
        return Pair(raw, text)
    }

    // ==================== White-Box AES-CTR (NPVT1 / NPVTSUB1) ====================

    private fun wbCore(block: ByteArray, t: WhiteBoxTables, tblOverride: IntArray? = null): ByteArray {
        val tbl = tblOverride ?: t.tblLast
        val buf = IntArray(16) { i -> block[SHIFT_ORDER[i]].toInt() and 0xFF }

        for (i11 in 0 until 4) {
            val i13 = i11 * 4
            val i14 = i13 + 1
            val i15 = i13 + 2
            val i16 = i13 + 3

            val iC = t.ty[i13 * 256 + buf[i13]]
            val iC2 = t.ty[i14 * 256 + buf[i14]]
            val iC3 = t.ty[i15 * 256 + buf[i15]]
            val iC4 = t.ty[i16 * 256 + buf[i16]]

            for (i17 in 0 until 4) {
                val i18 = (i11 * 24) + (i17 * 6)
                val i19 = i17 * 8
                val i20 = 28 - i19
                val i22 = 24 - i19

                val n1 = ((iC ushr i20) and 15L).toInt()
                val n2 = ((iC2 ushr i20) and 15L).toInt()
                val n3 = ((iC3 ushr i20) and 15L).toInt()
                val n4 = ((iC4 ushr i20) and 15L).toInt()
                val b10 = t.xt[(i18 * 16 + n1) * 16 + n2]
                val b11 = t.xt[(i18 * 16 + n3) * 16 + n4]

                val m1 = ((iC ushr i22) and 15L).toInt()
                val m2 = ((iC2 ushr i22) and 15L).toInt()
                val m3 = ((iC3 ushr i22) and 15L).toInt()
                val m4 = ((iC4 ushr i22) and 15L).toInt()
                val lo = t.xt[(i18 + 5) * 256 + t.xt[(i18 + 2) * 256 + m1 * 16 + m2] * 16 +
                    t.xt[(i18 + 3) * 256 + m3 * 16 + m4]]
                val hi = t.xt[(i18 + 4) * 256 + b10 * 16 + b11]

                buf[i13 + i17] = lo or (hi shl 4)
            }

            val iC5 = t.mbl[i13 * 256 + buf[i13]]
            val iC6 = t.mbl[i14 * 256 + buf[i14]]
            val iC7 = t.mbl[i15 * 256 + buf[i15]]
            val iC8 = t.mbl[i16 * 256 + buf[i16]]

            for (i27 in 0 until 4) {
                val i28 = (i11 * 24) + (i27 * 6)
                val i29 = i27 * 8
                val i30 = 28 - i29
                val i31 = 24 - i29

                val n1 = ((iC5 ushr i30) and 15L).toInt()
                val n2 = ((iC6 ushr i30) and 15L).toInt()
                val n3 = ((iC7 ushr i30) and 15L).toInt()
                val n4 = ((iC8 ushr i30) and 15L).toInt()
                val a1 = t.xt[(i28 * 16 + n1) * 16 + n2]
                val a2 = t.xt[(i28 * 16 + n3) * 16 + n4]
                val hi = t.xt[(i28 + 4) * 256 + a1 * 16 + a2]

                val m1 = ((iC5 ushr i31) and 15L).toInt()
                val m2 = ((iC6 ushr i31) and 15L).toInt()
                val m3 = ((iC7 ushr i31) and 15L).toInt()
                val m4 = ((iC8 ushr i31) and 15L).toInt()
                val b1 = t.xt[(i28 + 2) * 256 + m1 * 16 + m2]
                val b2 = t.xt[(i28 + 3) * 256 + m3 * 16 + m4]
                val lo = t.xt[(i28 + 5) * 256 + b1 * 16 + b2]

                buf[i13 + i27] = (hi shl 4) or lo
            }
        }

        val shifted = IntArray(16) { i -> buf[SHIFT_ORDER[i]] }
        return ByteArray(16) { i -> tbl[i * 256 + shifted[i]].toByte() }
    }

    private fun wbCtr(nonce: ByteArray, data: ByteArray, t: WhiteBoxTables, tblOverride: IntArray? = null): ByteArray {
        val counter = nonce.copyOf(16)
        val out = ByteArray(data.size)
        var off = 0
        while (off < data.size) {
            val ks = wbCore(counter, t, tblOverride)
            for (i in 15 downTo 0) {
                val next = ((counter[i].toInt() and 0xFF) + 1) and 0xFF
                counter[i] = next.toByte()
                if (next != 0) break
            }
            val blockLen = minOf(16, data.size - off)
            for (i in 0 until blockLen) {
                out[off + i] = ((data[off + i].toInt() and 0xFF) xor (ks[i].toInt() and 0xFF)).toByte()
            }
            off += 16
        }
        return out
    }

    private fun decryptNpvtTokens(rawText: String, t: WhiteBoxTables): List<ByteArray> {
        val out = mutableListOf<ByteArray>()
        val tokens = rawText.replace("NPVTSUB1", ",").replace("NPVT1", ",").split(",")
        for (rawTok in tokens) {
            val s = rawTok.replace(Regex("\\s+"), "")
            if (s.isEmpty()) continue
            val padLen = (4 - (s.length % 4)) % 4
            val padded = s + "=".repeat(padLen)
            val blob = try {
                Base64.decode(padded, Base64.DEFAULT)
            } catch (_: Exception) {
                continue
            }
            if (blob.size < 32) continue
            val pt = wbCtr(blob.copyOfRange(0, 16), blob.copyOfRange(16, blob.size), t)
            if (pt.isNotEmpty()) out.add(pt)
        }
        return out
    }

    // ==================== NPVO1 Open Format ====================

    private fun decryptOpenNpvo1(text: String): NpvDecryptOutcome {
        val body = text.replace("NPVO1\n", "").replace("NPVO1", "").trim()
        if (body.isEmpty()) return NpvDecryptOutcome.Failure("Empty NPVO1 file.")
        return try {
            val links = extractLinksFromAnyText(body)
            if (links.isNotEmpty()) {
                NpvDecryptOutcome.Success(links.distinct())
            } else {
                NpvDecryptOutcome.Success(emptyList(), listOf(body))
            }
        } catch (e: Exception) {
            NpvDecryptOutcome.Failure("Failed to parse NPVO1: ${e.message}")
        }
    }

    // ==================== NPVS Gen-1 (v0/v1) ====================

    private fun decryptNpvsV1(context: Context, data: ByteArray, password: String): NpvDecryptOutcome {
        if (data.size < 9) return NpvDecryptOutcome.Failure("Invalid NPVS v1 header")
        val hdrLen = readBe32(data, 5).toInt()
        if (hdrLen <= 0 || 9 + hdrLen > data.size) return NpvDecryptOutcome.Failure("Invalid NPVS header length")
        val hdrRaw = data.copyOfRange(9, 9 + hdrLen)
        val hdr = JSONObject(hdrRaw.toString(StandardCharsets.UTF_8))

        val off = 9 + hdrLen
        if (off + 16 > data.size) return NpvDecryptOutcome.Failure("Truncated NPVS v1 body")
        val nonce = data.copyOfRange(off, off + 12)
        val bodyLen = readBe32(data, off + 12).toInt()
        val bodyOff = off + 16
        if (bodyLen < 0 || bodyOff + bodyLen > data.size) return NpvDecryptOutcome.Failure("Invalid NPVS body length")
        val bodyCtTag = data.copyOfRange(bodyOff, bodyOff + bodyLen)

        val policy = hdr.optJSONObject("policy")
        val creatorMsg = listOfNotNull(
            policy?.optString("displayMessage", "")?.trim()?.takeIf { it.isNotEmpty() },
            policy?.optString("customServerMessage", "")?.trim()?.takeIf { it.isNotEmpty() }
        ).joinToString("\n")

        var dek: ByteArray? = null
        val appKey = hdr.optJSONObject("appKey")
        val passWrap = hdr.optJSONObject("passphrase")

        if (appKey != null) {
            val salt = b64UrlDecode(appKey.getString("salt"))
            val wrap = b64UrlDecode(appKey.getString("wrap"))
            if (wrap.size > 12) {
                val tables = getTables(context)
                val variants = listOfNotNull(tables.tblLastV1, tables.tblLast)
                val prefix = "npvtunnel/appkey/v1 ".toByteArray(StandardCharsets.UTF_8)
                val zeros16 = ByteArray(16)
                for (tbl in variants) {
                    val stream = wbCtr(salt.copyOfRange(0, minOf(16, salt.size)), zeros16, tables, tbl)
                    val kdk = sha256(prefix + stream)
                    dek = chacha20Poly1305Decrypt(kdk, wrap.copyOfRange(0, 12), wrap.copyOfRange(12, wrap.size), salt)
                    if (dek != null) break
                }
            }
        }

        if (dek == null && passWrap != null) {
            if (password.isBlank()) {
                return NpvDecryptOutcome.NeedsPassword(creatorMsg)
            }
            val salt = b64UrlDecode(passWrap.getString("salt"))
            val wrap = b64UrlDecode(passWrap.getString("wrap"))
            val iters = passWrap.optInt("iters", 600000)
            val derived = pbkdf2Sha256(password, salt, iters, 32)
            dek = chacha20Poly1305Decrypt(derived, wrap.copyOfRange(0, 12), wrap.copyOfRange(12, wrap.size), salt)
                ?: return NpvDecryptOutcome.Failure("Incorrect password for NPVS file.")
        }

        if (dek == null) {
            return if (passWrap != null) {
                NpvDecryptOutcome.NeedsPassword(creatorMsg)
            } else {
                NpvDecryptOutcome.Failure("Could not unwrap NPVS v1 decryption key.")
            }
        }

        val pt = chacha20Poly1305Decrypt(dek, nonce, bodyCtTag, hdrRaw)
            ?: return NpvDecryptOutcome.Failure("NPVS v1 payload decryption failed.")

        val ptText = decodeSentinels(pt.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trim())
        val links = extractLinksFromAnyText(ptText)
        return if (links.isNotEmpty()) {
            NpvDecryptOutcome.Success(links.distinct(), emptyList(), creatorMsg)
        } else {
            NpvDecryptOutcome.Success(emptyList(), listOf(ptText), creatorMsg)
        }
    }

    // ==================== NPVS Gen-2 (v5) ====================

    private fun decryptNpvsGen2(context: Context, data: ByteArray, password: String): NpvDecryptOutcome {
        if (data.size < 9) return NpvDecryptOutcome.Failure("Invalid NPVS Gen2 header")
        val hdrLen = readBe32(data, 5).toInt()
        if (hdrLen <= 53 || 9 + hdrLen > data.size) return NpvDecryptOutcome.Failure("Invalid NPVS Gen2 header length")

        val h = data.copyOfRange(9, 9 + hdrLen)
        if ((h[0].toInt() and 0xFF) != 1) {
            return NpvDecryptOutcome.Failure("Unsupported Gen2 header version: ${h[0].toInt() and 0xFF}")
        }

        val configId = h.copyOfRange(1, 17)
        val method = h[50].toInt() and 0xFF
        val recipients = readBe16(h, 51)
        var off = 53 + recipients * (32 + 0x5D)

        var iters = 0
        val salt: ByteArray
        val wrap: ByteArray
        if (method == 2) {
            if (off + 78 > h.size) return NpvDecryptOutcome.Failure("Truncated Gen2 AppKey header")
            salt = h.copyOfRange(off + 2, off + 18)
            wrap = h.copyOfRange(off + 18, off + 78)
            off += 78
        } else if (method == 1) {
            if (off + 80 > h.size) return NpvDecryptOutcome.Failure("Truncated Gen2 Passphrase header")
            iters = readBe32(h, off).toInt()
            salt = h.copyOfRange(off + 4, off + 20)
            wrap = h.copyOfRange(off + 20, off + 80)
            off += 80
        } else {
            return NpvDecryptOutcome.Failure("Unsupported Gen2 key method ($method): recipient private key required.")
        }

        if (off + 4 > h.size) return NpvDecryptOutcome.Failure("Truncated Gen2 metadata length")
        val metaLen = readBe32(h, off).toInt()
        val metaBlob = if (metaLen > 0 && off + 4 + metaLen <= h.size) {
            h.copyOfRange(off + 4, off + 4 + metaLen)
        } else {
            ByteArray(0)
        }
        val prefix = h.copyOfRange(0, off)

        val nonceOff = 9 + hdrLen
        if (nonceOff + 16 > data.size) return NpvDecryptOutcome.Failure("Truncated Gen2 body header")
        val nonce = data.copyOfRange(nonceOff, nonceOff + 12)
        val bodyLen = readBe32(data, nonceOff + 12).toInt()
        val bodyOff = nonceOff + 16
        if (bodyLen < 0 || bodyOff + bodyLen > data.size) return NpvDecryptOutcome.Failure("Invalid Gen2 body length")
        val body = data.copyOfRange(bodyOff, bodyOff + bodyLen)

        val kdk = if (method == 2) {
            val a16 = gen2A16(context, salt)
            sha256("npvtunnel/appkey/v2 ".toByteArray(StandardCharsets.UTF_8) + a16 + configId)
        } else {
            if (password.isBlank()) return NpvDecryptOutcome.NeedsPassword()
            pbkdf2Sha256(password, salt, iters, 32)
        }

        val dek = chacha20Poly1305Decrypt(kdk, wrap.copyOfRange(0, 12), wrap.copyOfRange(12, wrap.size), salt)
            ?: return if (method == 1) {
                NpvDecryptOutcome.Failure("Incorrect password for NPVS file.")
            } else {
                NpvDecryptOutcome.Failure("Gen2 AppKey DEK unwrap failed.")
            }

        var creatorMsg = ""
        if (metaBlob.isNotEmpty()) {
            try {
                val metaKey = hkdfSha256(dek, nonce, "NPVS-v5/metadata".toByteArray(StandardCharsets.UTF_8), 32)
                val metaBytes = chacha20Poly1305Decrypt(metaKey, nonce, metaBlob, prefix)
                if (metaBytes != null) {
                    val metaJson = JSONObject(metaBytes.toString(StandardCharsets.UTF_8))
                    val policy = metaJson.optJSONObject("policy")
                    creatorMsg = listOfNotNull(
                        policy?.optString("displayMessage", "")?.trim()?.takeIf { it.isNotEmpty() },
                        policy?.optString("customServerMessage", "")?.trim()?.takeIf { it.isNotEmpty() }
                    ).joinToString("\n")
                }
            } catch (_: Exception) {
            }
        }

        if (body.size < 38 ||
            body[0] != 'N'.code.toByte() ||
            body[1] != 'P'.code.toByte() ||
            body[2] != 'F'.code.toByte() ||
            (body[3].toInt() and 0xFF) != 1
        ) {
            return NpvDecryptOutcome.Failure("Invalid NPF body header.")
        }

        val contentId = body.copyOfRange(4, 36)
        val count = readBe16(body, 36)
        var bOff = 38
        val fields = HashMap<Int, ByteArray>()
        val zeroNonce12 = ByteArray(12)

        for (idx in 0 until count) {
            if (bOff + 6 > body.size) break
            val seq = readBe16(body, bOff)
            val blobLen = readBe16(body, bOff + 4)
            if (bOff + 6 + blobLen > body.size) break
            val blob = body.copyOfRange(bOff + 6, bOff + 6 + blobLen)
            bOff += 6 + blobLen

            val ptLen = blob.size - 16
            if (ptLen < 0) continue

            val seqBytes = byteArrayOf(((seq shr 8) and 0xFF).toByte(), (seq and 0xFF).toByte())
            val fieldKey = hkdfSha256(
                dek,
                contentId,
                "NPV-fields-v1/field/".toByteArray(StandardCharsets.UTF_8) + seqBytes,
                32
            )
            val ptLenBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(ptLen).array()
            val aad = "NPV-fields-v1/record/".toByteArray(StandardCharsets.UTF_8) + contentId + seqBytes + ptLenBytes

            chacha20Poly1305Decrypt(fieldKey, zeroNonce12, blob, aad)?.let { pt ->
                fields[seq] = pt
            }
        }

        val links = mutableListOf<String>()
        val specBytes = fields[0xFFFF]
        if (specBytes != null) {
            try {
                val spec = JSONObject(specBytes.toString(StandardCharsets.UTF_8))
                val cfgs = spec.optJSONArray("configs")
                if (cfgs != null) {
                    for (i in 0 until cfgs.length()) {
                        val subbed = gen2Substitute(cfgs.opt(i), fields)
                        if (subbed is JSONObject) {
                            configJsonToLink(subbed)?.let { links.add(it) }
                        } else if (subbed is String && subbed.contains("://")) {
                            links.add(subbed)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        return if (links.isNotEmpty()) {
            NpvDecryptOutcome.Success(links.distinct(), emptyList(), creatorMsg)
        } else {
            val rawFields = fields.entries
                .filter { it.key != 0xFFFF }
                .sortedBy { it.key }
                .joinToString("\n") { gen2FieldText(it.value) }
            val fallbackLinks = extractLinksFromAnyText(rawFields)
            if (fallbackLinks.isNotEmpty()) {
                NpvDecryptOutcome.Success(fallbackLinks.distinct(), emptyList(), creatorMsg)
            } else {
                NpvDecryptOutcome.Success(emptyList(), listOf(rawFields), creatorMsg)
            }
        }
    }

    private fun gen2A16(context: Context, salt: ByteArray): ByteArray {
        val tables = getGen2Tables(context)
        var state = IntArray(16) { i -> salt[i].toInt() and 0xFF }

        for (b in 0 until 13) {
            val blockOff = b * 57344
            state = IntArray(16) { i -> state[SHIFT_ORDER[i]] }
            for (j in 0 until 4) {
                gen2Group(state, tables, blockOff, j)
            }
        }

        val pageOff = 13 * 57344
        return ByteArray(16) { i ->
            tables[pageOff + 0x100 * i + state[SHIFT_ORDER[i]]]
        }
    }

    private fun gen2Be32(tables: ByteArray, absOff: Int): Long {
        return (((tables[absOff].toLong() and 0xFFL) shl 24) or
            ((tables[absOff + 1].toLong() and 0xFFL) shl 16) or
            ((tables[absOff + 2].toLong() and 0xFFL) shl 8) or
            (tables[absOff + 3].toLong() and 0xFFL)) and 0xFFFFFFFFL
    }

    private fun gen2Group(state: IntArray, tables: ByteArray, blockOff: Int, j: Int) {
        val s0 = state[4 * j]
        val s1 = state[4 * j + 1]
        val s2 = state[4 * j + 2]
        val s3 = state[4 * j + 3]

        val base1 = blockOff + 0x6000 + 0x1000 * j
        val w1 = gen2Sub7dc0(
            tables,
            blockOff,
            j.toLong(),
            gen2Be32(tables, base1 + 4 * s0),
            gen2Be32(tables, base1 + 0x400 + 4 * s1),
            gen2Be32(tables, base1 + 0x800 + 4 * s2),
            gen2Be32(tables, base1 + 0xC00 + 4 * s3)
        )

        val base2 = blockOff + 0xA000 + 0x1000 * j
        val w2 = gen2Sub7dc0(
            tables,
            blockOff,
            j.toLong(),
            gen2Be32(tables, base2 + 4 * w1[0]),
            gen2Be32(tables, base2 + 0x400 + 4 * w1[1]),
            gen2Be32(tables, base2 + 0x800 + 4 * w1[2]),
            gen2Be32(tables, base2 + 0xC00 + 4 * w1[3])
        )
        state[4 * j] = w2[0]
        state[4 * j + 1] = w2[1]
        state[4 * j + 2] = w2[2]
        state[4 * j + 3] = w2[3]
    }

    private fun gen2Sub7dc0(
        tables: ByteArray,
        blockOff: Int,
        i: Long,
        ix3: Long,
        ix4: Long,
        ix5: Long,
        ix6: Long
    ): IntArray {
        fun at(addr: Long): Long = (tables[blockOff + addr.toInt()].toLong() and 0xFFL)
        fun m32(v: Long): Long = v and 0xFFFFFFFFL

        val x2 = i
        var x3 = m32(ix3)
        var x4 = m32(ix4)
        var x5 = m32(ix5)
        var x6 = m32(ix6)

        var x8 = m32(x2 + m32(x2 shl 1))
        var x12 = m32(x3 shr 0x14)
        var x11 = m32(x3 shr 0x18)
        var x13 = (x4 shr 0x18) and 0xFL
        var x14 = m32(x5 shr 0x18)
        var x10 = x6
        var x9 = m32(x8 shl 3)
        x8 = x4
        x12 = x12 and 0xF0L
        x12 += x13
        x13 = m32(x5 shr 0x14)
        var x16 = x8 shr 0x1C
        x9 = x9 and 0xFFFFFFFFL
        x11 = x11 and 0xF0L
        x14 = x14 and 0xF0L
        var x15 = m32(x6 shr 0x18) and 0xFL
        x13 = x13 and 0xF0L
        var x17 = m32(x3 shr 0x10)
        x9 = x9 shl 8
        x8 = x8 and 0xFL
        x13 += x15
        x17 = x17 and 0xF0L
        x11 = x9 + x11
        x14 = x9 + x14
        x12 = x9 + x12
        x16 = at(x11 + x16)
        x14 += x10 shr 28
        x12 = at(x12 + 0x200L)
        x13 = x9 + x13
        var x0 = m32(x6 shr 0x14) and 0xFL
        x14 = at(x14 + 0x100L)
        x15 = x9 + (x16 shl 4)
        x13 = at(x13 + 0x300L)
        x12 = x9 + (x12 shl 4)
        x16 = m32(x4 shr 0x14) and 0xFL
        x10 = x10 and 0xFL
        x14 = x15 + x14
        x15 = m32(x5 shr 0x10)
        x12 += x13
        x13 = m32(x3 shr 0xC)
        x14 = at(x14 + 0x400L)
        x12 = at(x12 + 0x500L)
        x15 = x15 and 0xF0L
        x16 = x17 + x16
        x15 += x0
        x0 = m32(x4 shr 0x10) and 0xFL
        x17 = m32(x5 shr 0xC)
        x12 = x12 or (x14 shl 4)
        x13 = x13 and 0xF0L
        x14 = m32(x6 shr 0x10) and 0xFL
        x13 += x0
        x17 = x17 and 0xF0L
        x16 = x9 + x16
        val out0 = (x12 and 0xFFL).toInt()
        x13 = x9 + x13
        x12 = x17 + x14
        x14 = at(x16 + 0x600L)
        x13 = at(x13 + 0x800L)
        x15 = x9 + x15
        x12 = x9 + x12
        x15 = at(x15 + 0x700L)
        x16 = m32(x5 shr 8)
        x12 = at(x12 + 0x900L)
        x14 = x9 + (x14 shl 4)
        x13 = x9 + (x13 shl 4)
        x0 = m32(x6 shr 0xC) and 0xFL
        x17 = m32(x3 shr 8)
        x14 += x15
        x12 = x13 + x12
        x13 = x16 and 0xF0L
        x14 = at(x14 + 0xA00L)
        x12 = at(x12 + 0xB00L)
        x15 = m32(x3 shr 4)
        x13 += x0
        x0 = m32(x4 shr 8) and 0xFL
        x16 = m32(x4 shr 0xC) and 0xFL
        x12 = x12 or (x14 shl 4)
        x14 = x15 and 0xF0L
        x17 = x17 and 0xF0L
        x14 += x0
        x15 = x9 + 0xC00L
        x0 = m32(x5 shr 4)
        x17 = x15 + x17
        val out1 = (x12 and 0xFFL).toInt()
        x12 = m32(x6 shr 8) and 0xFL
        x16 = at(x17 + x16)
        x14 = x9 + x14
        x17 = x0 and 0xF0L
        x14 = at(x14 + 0xE00L)
        x12 = x17 + x12
        x13 = x15 + x13
        x12 = x9 + x12
        x13 = at(x13 + 0x100L)
        x15 = x9 + (x16 shl 4)
        x12 = at(x12 + 0xF00L)
        x14 = x9 + (x14 shl 4)
        x16 = 0x1000L
        x13 = x15 + x13
        x17 = m32(x6 shr 4) and 0xFL
        x0 = x5 and 0xF0L
        x12 = x14 + x12
        x14 = 0x1100L
        x13 = at(x13 + x16)
        x12 = at(x12 + x14)
        x14 = 0x1200L
        x15 = m32(x4 shr 4) and 0xFL
        x16 = x3 and 0xF0L
        x17 = x0 + x17
        x14 = x9 + x14
        x12 = x12 or (x13 shl 4)
        x13 = (x3 and 0xFL) shl 4
        x16 = x14 + x16
        val out2 = (x12 and 0xFFL).toInt()
        x8 = x13 + x8
        x12 = x14 + x17
        x14 = (x5 and 0xFL) shl 4
        x13 = at(x16 + x15)
        x8 = x9 + x8
        x15 = 0x1400L
        x12 = at(x12 + 0x100L)
        x8 = at(x8 + x15)
        x10 = x14 + x10
        x14 = 0x1500L
        x10 = x9 + x10
        x13 = x9 + (x13 shl 4)
        x10 = at(x10 + x14)
        x8 = x9 + (x8 shl 4)
        x9 = x13 + x12
        x12 = 0x1600L
        x8 += x10
        x10 = 0x1700L
        x9 = at(x9 + x12)
        x8 = at(x8 + x10)
        x8 = x8 or (x9 shl 4)
        val out3 = (x8 and 0xFFL).toInt()
        return intArrayOf(out0, out1, out2, out3)
    }

    private fun gen2Substitute(v: Any?, fields: Map<Int, ByteArray>): Any? {
        return when (v) {
            is Number -> {
                val raw = fields[v.toInt()] ?: ByteArray(0)
                decodeSentinels(gen2FieldText(raw))
            }
            is JSONObject -> {
                val out = JSONObject()
                val keys = v.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    out.put(k, gen2Substitute(v.opt(k), fields))
                }
                out
            }
            is JSONArray -> {
                val out = JSONArray()
                for (i in 0 until v.length()) {
                    out.put(gen2Substitute(v.opt(i), fields))
                }
                out
            }
            else -> v
        }
    }

    private fun gen2FieldText(raw: ByteArray): String {
        val s = raw.toString(StandardCharsets.UTF_8).trim()
        if (s.length >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return try {
                JSONArray("[$s]").getString(0)
            } catch (_: Exception) {
                s.substring(1, s.length - 1)
            }
        }
        return s
    }

    // ==================== Sentinel Decoder (npvs1:) ====================

    fun decodeSentinels(input: String): String {
        if (!input.contains("npvs1:")) return input
        var s = input
        val out = StringBuilder()
        while (s.contains("npvs1:")) {
            val idx = s.indexOf("npvs1:")
            out.append(s.substring(0, idx))
            s = s.substring(idx + "npvs1:".length)
            var j = 0
            while (j < s.length && SENTINEL_ALPHABET.indexOf(s[j]) >= 0) {
                j++
            }
            val tok = s.substring(0, j)
            s = s.substring(j)
            val dec = decodeSentinelToken(tok)
            if (dec != null) out.append(dec) else out.append("npvs1:").append(tok)
        }
        out.append(s)
        return out.toString()
    }

    private fun decodeSentinelToken(tok: String): String? {
        for (pad in arrayOf("", "=", "==", "===")) {
            val candidate = tok + pad
            for (flags in intArrayOf(Base64.DEFAULT, Base64.URL_SAFE)) {
                try {
                    val b = Base64.decode(candidate, flags)
                    return b.toString(StandardCharsets.UTF_8)
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    private fun walkDecodeSentinels(v: Any?): Any? {
        return when (v) {
            is String -> decodeSentinels(v)
            is JSONObject -> {
                val out = JSONObject()
                val keys = v.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    out.put(k, walkDecodeSentinels(v.opt(k)))
                }
                out
            }
            is JSONArray -> {
                val out = JSONArray()
                for (i in 0 until v.length()) {
                    out.put(walkDecodeSentinels(v.opt(i)))
                }
                out
            }
            else -> v
        }
    }

    // ==================== Link Extraction ====================

    fun extractLinksFromAnyText(rawText: String): List<String> {
        val text = decodeSentinels(rawText).trim()
        if (text.isEmpty()) return emptyList()

        val links = mutableListOf<String>()
        if (text.startsWith("{") || text.startsWith("[")) {
            try {
                if (text.startsWith("{")) {
                    val obj = walkDecodeSentinels(JSONObject(text)) as JSONObject
                    val configs = obj.optJSONArray("configs")
                    if (configs != null) {
                        for (i in 0 until configs.length()) {
                            val item = configs.opt(i)
                            if (item is JSONObject) {
                                configJsonToLink(item)?.let { links.add(it) }
                            } else if (item is String && item.contains("://")) {
                                links.add(item)
                            }
                        }
                    } else {
                        configJsonToLink(obj)?.let { links.add(it) }
                    }
                    if (links.isEmpty() && obj.has("outbounds")) {
                        val outbounds = obj.optJSONArray("outbounds")
                        val remark = obj.optString("remarks", obj.optString("remark", "NPV-Server"))
                        if (outbounds != null) {
                            for (i in 0 until outbounds.length()) {
                                outbounds.optJSONObject(i)?.let { ob ->
                                    outboundToLink(ob, remark)?.let { links.add(it) }
                                }
                            }
                        }
                        if (links.isEmpty()) {
                            // Full Xray JSON config can be imported directly
                            links.add(obj.toString())
                        }
                    }
                } else {
                    val arr = walkDecodeSentinels(JSONArray(text)) as JSONArray
                    for (i in 0 until arr.length()) {
                        val item = arr.opt(i)
                        if (item is JSONObject) {
                            configJsonToLink(item)?.let { links.add(it) }
                        } else if (item is String && item.contains("://")) {
                            links.add(item)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        if (links.isEmpty()) {
            val uriRegex = Regex("(vless|vmess|trojan|ss|socks5|socks)://[^\\s\"'<>]+", RegexOption.IGNORE_CASE)
            uriRegex.findAll(text).forEach { links.add(it.value) }
        }
        return links
    }

    private fun configJsonToLink(cfg: JSONObject): String? {
        val remarks = cfg.optString("name", "").ifBlank {
            cfg.optString("remarks", "").ifBlank { cfg.optString("remark", "NPV-Server") }
        }
        val address = cfg.optString("address", "")

        cfg.optJSONObject("v2rayProfile")?.let { vp ->
            v2rayProfileToLink(remarks, address, vp)?.let { return it }
        }
        for (kind in listOf("socksConfig", "socksProfile", "httpConfig", "httpProfile", "proxyConfig")) {
            cfg.optJSONObject(kind)?.let { p ->
                proxyConfigToLink(remarks, address, kind, p)?.let { return it }
            }
        }

        val v2rayJsonStr = cfg.optString("v2rayJson", "")
        if (v2rayJsonStr.isNotBlank()) {
            try {
                val vj = JSONObject(v2rayJsonStr)
                val obs = vj.optJSONArray("outbounds")
                if (obs != null) {
                    for (i in 0 until obs.length()) {
                        obs.optJSONObject(i)?.let { ob ->
                            outboundToLink(ob, remarks)?.let { return it }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        return legacyProfileToLink(cfg, remarks)
    }

    private fun v2rayProfileToLink(remarks: String, address: String, p: JSONObject): String? {
        val host = p.optString("server", "").ifBlank { address }
        val port = p.optString("serverPort", "").ifBlank { p.optString("port", "0") }.toIntOrNull() ?: 0
        val configType = p.optString("configType", "0").toIntOrNull() ?: 0
        val rem = p.optString("remarks", "").ifBlank { remarks }
        if (host.isBlank() || port <= 0) return null

        return when (configType) {
            1 -> buildVmessLink(host, port, rem, p)
            5 -> buildVlessLink(host, port, rem, p)
            6 -> buildTrojanLink(host, port, rem, p)
            3 -> buildShadowsocksLink(host, port, rem, p)
            else -> legacyProfileToLink(p, rem)
        }
    }

    private fun buildVlessLink(host: String, port: Int, remarks: String, p: JSONObject): String {
        val network = p.optString("network", "tcp").ifBlank { "tcp" }
        val security = p.optString("security", "none").ifBlank { "none" }
        val q = linkedMapOf("type" to network, "security" to security)

        when (network) {
            "ws" -> {
                p.optString("path", "").takeIf { it.isNotEmpty() }?.let { q["path"] = it }
                p.optString("host", "").takeIf { it.isNotEmpty() }?.let { q["host"] = it }
            }
            "grpc" -> {
                p.optString("serviceName", "").takeIf { it.isNotEmpty() }?.let { q["serviceName"] = it }
                q["mode"] = p.optString("mode", "").ifBlank { p.optString("xhttpMode", "gun") }.ifBlank { "gun" }
                p.optString("authority", "").takeIf { it.isNotEmpty() }?.let { q["authority"] = it }
            }
            "kcp" -> {
                p.optString("headerType", "").takeIf { it.isNotEmpty() }?.let { q["headerType"] = it }
                p.optString("seed", "").takeIf { it.isNotEmpty() }?.let { q["seed"] = it }
            }
            "xhttp", "httpupgrade" -> {
                p.optString("path", "").takeIf { it.isNotEmpty() }?.let { q["path"] = it }
                p.optString("host", "").takeIf { it.isNotEmpty() }?.let { q["host"] = it }
                p.optString("xhttpMode", "").ifBlank { p.optString("mode", "") }
                    .takeIf { it.isNotEmpty() }?.let { q["mode"] = it }
                p.optString("xhttpExtra", "").takeIf { it.isNotEmpty() }?.let { q["extra"] = it }
            }
            "tcp", "raw" -> {
                val ht = p.optString("headerType", "")
                if (ht.isNotEmpty() && ht != "none") {
                    q["headerType"] = ht
                    p.optString("host", "").takeIf { it.isNotEmpty() }?.let { q["host"] = it }
                    p.optString("path", "").takeIf { it.isNotEmpty() }?.let { q["path"] = it }
                }
            }
        }

        if (security == "tls") {
            p.optString("sni", "").takeIf { it.isNotEmpty() }?.let { q["sni"] = it }
            p.optString("fingerPrint", "").takeIf { it.isNotEmpty() }?.let { q["fp"] = it }
            p.optString("alpn", "").takeIf { it.isNotEmpty() }?.let { q["alpn"] = it }
            if (isTruthy(p, "tlsAllowInsecure") || isTruthy(p, "insecure")) q["allowInsecure"] = "1"
        } else if (security == "reality") {
            p.optString("sni", "").takeIf { it.isNotEmpty() }?.let { q["sni"] = it }
            p.optString("fingerPrint", "").takeIf { it.isNotEmpty() }?.let { q["fp"] = it }
            p.optString("publicKey", "").takeIf { it.isNotEmpty() }?.let { q["pbk"] = it }
            p.optString("shortId", "").takeIf { it.isNotEmpty() }?.let { q["sid"] = it }
            p.optString("spiderX", "").takeIf { it.isNotEmpty() }?.let { q["spx"] = it }
        }

        q["encryption"] = p.optString("method", "").trim().ifEmpty { "none" }
        p.optString("flow", "").takeIf { it.isNotEmpty() }?.let { q["flow"] = it }

        val pwd = p.optString("password", "").ifBlank { p.optString("uuid", "").ifBlank { p.optString("id", "") } }
        return "vless://$pwd@$host:$port?${encodeQuery(q)}#${urlEncode(remarks)}"
    }

    private fun buildTrojanLink(host: String, port: Int, remarks: String, p: JSONObject): String {
        val network = p.optString("network", "tcp").ifBlank { "tcp" }
        val security = p.optString("security", "none").ifBlank { "none" }
        val q = linkedMapOf("type" to network, "security" to security)

        if (network == "ws") {
            p.optString("path", "").takeIf { it.isNotEmpty() }?.let { q["path"] = it }
            p.optString("host", "").takeIf { it.isNotEmpty() }?.let { q["host"] = it }
        } else if (network == "grpc") {
            p.optString("serviceName", "").takeIf { it.isNotEmpty() }?.let { q["serviceName"] = it }
            q["mode"] = p.optString("mode", "gun").ifBlank { "gun" }
            p.optString("authority", "").takeIf { it.isNotEmpty() }?.let { q["authority"] = it }
        }
        if (security == "tls") {
            p.optString("sni", "").takeIf { it.isNotEmpty() }?.let { q["sni"] = it }
            p.optString("fingerPrint", "").takeIf { it.isNotEmpty() }?.let { q["fp"] = it }
            p.optString("alpn", "").takeIf { it.isNotEmpty() }?.let { q["alpn"] = it }
            if (isTruthy(p, "tlsAllowInsecure") || isTruthy(p, "insecure")) q["allowInsecure"] = "1"
        }
        p.optString("flow", "").takeIf { it.isNotEmpty() }?.let { q["flow"] = it }

        val pwd = urlEncode(p.optString("password", ""))
        return "trojan://$pwd@$host:$port?${encodeQuery(q)}#${urlEncode(remarks)}"
    }

    private fun buildVmessLink(host: String, port: Int, remarks: String, p: JSONObject): String {
        val network = p.optString("network", "tcp").ifBlank { "tcp" }
        var headerType = p.optString("headerType", "none").ifBlank { "none" }
        var hostHdr = p.optString("host", "")
        var path = p.optString("path", "")

        if (network == "kcp") {
            path = p.optString("path", "").ifBlank { p.optString("seed", "") }
        } else if (network == "grpc") {
            headerType = p.optString("mode", "")
            path = p.optString("path", "").ifBlank { p.optString("serviceName", "") }
            hostHdr = p.optString("host", "").ifBlank { p.optString("authority", "") }
        }

        val sec = p.optString("security", "")
        val tls = if (sec == "tls" || sec == "reality") "tls" else ""
        val insecure = if (sec == "tls") {
            if (isTruthy(p, "tlsAllowInsecure") || isTruthy(p, "insecure")) "1" else "0"
        } else ""

        val obj = JSONObject().apply {
            put("v", "2")
            put("ps", remarks)
            put("add", host)
            put("port", port.toString())
            put("id", p.optString("password", "").ifBlank { p.optString("uuid", "").ifBlank { p.optString("id", "") } })
            put("aid", (p.optString("alterId", "0").toIntOrNull() ?: 0).toString())
            put("scy", p.optString("method", "").ifBlank { "auto" })
            put("net", network)
            put("type", headerType)
            put("host", hostHdr)
            put("path", path)
            put("tls", tls)
            put("sni", p.optString("sni", ""))
            put("fp", p.optString("fingerPrint", ""))
            put("alpn", p.optString("alpn", ""))
            put("insecure", insecure)
        }
        val b64 = Base64.encodeToString(obj.toString().toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return "vmess://$b64"
    }

    private fun buildShadowsocksLink(host: String, port: Int, remarks: String, p: JSONObject): String {
        val method = p.optString("method", "aes-256-gcm").ifBlank { "aes-256-gcm" }
        val password = p.optString("password", "")
        val userInfo = Base64.encodeToString("$method:$password".toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return "ss://$userInfo@$host:$port#${urlEncode(remarks)}"
    }

    private fun proxyConfigToLink(remarks: String, address: String, kind: String, p: JSONObject): String? {
        val scheme = kind.replace("Config", "").replace("Profile", "").lowercase()
        if (scheme != "socks" && scheme != "socks5") return null
        val host = p.optString("server", "").ifBlank { p.optString("host", "").ifBlank { address } }
        val port = p.optString("serverPort", "").ifBlank { p.optString("port", "").ifBlank { p.optString("localPort", "") } }
        if (host.isBlank()) return null
        val target = if (port.isNotBlank()) "$host:$port" else host
        val user = p.optString("username", "")
        val pwd = p.optString("password", "")
        val auth = if (user.isNotEmpty() && pwd.isNotEmpty()) {
            "${urlEncode(user)}:${urlEncode(pwd)}@"
        } else if (pwd.isNotEmpty()) {
            "${urlEncode(pwd)}@"
        } else ""
        return "socks://$auth$target#${urlEncode(remarks)}"
    }

    private fun outboundToLink(outbound: JSONObject, remark: String): String? {
        val proto = outbound.optString("protocol", "").lowercase()
        val settings = outbound.optJSONObject("settings") ?: return null
        val stream = outbound.optJSONObject("streamSettings") ?: JSONObject()
        val network = stream.optString("network", "tcp").ifBlank { "tcp" }
        val security = stream.optString("security", "none").ifBlank { "none" }
        val q = linkedMapOf("type" to network, "security" to security)
        if (network == "ws") {
            stream.optJSONObject("wsSettings")?.let { ws ->
                ws.optString("path", "").takeIf { it.isNotEmpty() }?.let { q["path"] = it }
                ws.optJSONObject("headers")?.optString("Host", "")?.takeIf { it.isNotEmpty() }?.let { q["host"] = it }
            }
        }
        if (security == "tls") {
            stream.optJSONObject("tlsSettings")?.let { tls ->
                tls.optString("serverName", "").takeIf { it.isNotEmpty() }?.let { q["sni"] = it }
                tls.optString("fingerprint", "").takeIf { it.isNotEmpty() }?.let { q["fp"] = it }
                if (tls.optBoolean("allowInsecure", false)) q["allowInsecure"] = "1"
            }
        } else if (security == "reality") {
            stream.optJSONObject("realitySettings")?.let { r ->
                r.optString("serverName", "").takeIf { it.isNotEmpty() }?.let { q["sni"] = it }
                r.optString("fingerprint", "").takeIf { it.isNotEmpty() }?.let { q["fp"] = it }
                r.optString("publicKey", "").takeIf { it.isNotEmpty() }?.let { q["pbk"] = it }
                r.optString("shortId", "").takeIf { it.isNotEmpty() }?.let { q["sid"] = it }
            }
        }

        return when (proto) {
            "trojan" -> {
                val srv = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                val server = srv.optString("address", "")
                val port = srv.optInt("port", 0)
                if (server.isBlank() || port <= 0) return null
                "trojan://${urlEncode(srv.optString("password", ""))}@$server:$port?${encodeQuery(q)}#${urlEncode(remark)}"
            }
            "vless" -> {
                val vnext = settings.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                val server = vnext.optString("address", "")
                val port = vnext.optInt("port", 0)
                val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                if (server.isBlank() || port <= 0) return null
                user.optString("flow", "").takeIf { it.isNotEmpty() }?.let { q["flow"] = it }
                "vless://${user.optString("id", "")}@$server:$port?${encodeQuery(q)}#${urlEncode(remark)}"
            }
            "vmess" -> {
                val vnext = settings.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                val server = vnext.optString("address", "")
                val port = vnext.optInt("port", 0)
                val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                if (server.isBlank() || port <= 0) return null
                val obj = JSONObject().apply {
                    put("v", "2")
                    put("ps", remark)
                    put("add", server)
                    put("port", port.toString())
                    put("id", user.optString("id", ""))
                    put("aid", user.optInt("alterId", 0).toString())
                    put("scy", "auto")
                    put("net", network)
                    put("type", "none")
                    put("host", q["host"] ?: "")
                    put("path", q["path"] ?: "")
                    put("tls", security)
                    put("sni", q["sni"] ?: "")
                }
                val b64 = Base64.encodeToString(obj.toString().toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                "vmess://$b64"
            }
            else -> null
        }
    }

    private fun legacyProfileToLink(profile: JSONObject, remark: String): String? {
        val server = profile.optString("server", "").ifBlank {
            profile.optString("address", "").ifBlank {
                profile.optString("host", "").ifBlank { profile.optString("add", "") }
            }
        }
        val port = profile.optString("serverPort", "").ifBlank { profile.optString("port", "0") }.toIntOrNull() ?: 0
        if (server.isBlank() || port <= 0) return null

        val proto = profile.optString("protocol", "").ifBlank { profile.optString("type", "") }.lowercase()
        return when {
            proto.contains("ss") || proto.contains("shadowsocks") -> buildShadowsocksLink(server, port, remark, profile)
            proto.contains("trojan") || (profile.has("password") && !profile.has("uuid") && !profile.has("id")) ->
                buildTrojanLink(server, port, remark, profile)
            proto.contains("vless") || profile.has("uuid") || profile.has("flow") ->
                buildVlessLink(server, port, remark, profile)
            proto.contains("vmess") || profile.has("id") ->
                buildVmessLink(server, port, remark, profile)
            else -> null
        }
    }

    // ==================== Crypto Primitives (API 24+ Safe) ====================

    private fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prk = hmacSha256(actualSalt, ikm)
        val out = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val take = minOf(t.size, length - offset)
            System.arraycopy(t, 0, out, offset, take)
            offset += take
            counter++
        }
        return out
    }

    private fun pbkdf2Sha256(password: String, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, keyBytes * 8)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun chacha20Poly1305Decrypt(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextAndTag: ByteArray,
        aad: ByteArray
    ): ByteArray? {
        if (key.size != 32 || nonce.size != 12 || ciphertextAndTag.size < 16) return null
        val ctLen = ciphertextAndTag.size - 16
        val ct = ciphertextAndTag.copyOfRange(0, ctLen)
        val tag = ciphertextAndTag.copyOfRange(ctLen, ciphertextAndTag.size)

        val otk = chacha20Block(key, 0, nonce).copyOfRange(0, 32)
        val macData = buildPoly1305Input(aad, ct)
        val expectedTag = poly1305Mac(otk, macData)
        if (!MessageDigest.isEqual(expectedTag, tag)) return null

        val pt = ByteArray(ctLen)
        var counter = 1
        var off = 0
        while (off < ctLen) {
            val ks = chacha20Block(key, counter++, nonce)
            val take = minOf(64, ctLen - off)
            for (i in 0 until take) {
                pt[off + i] = ((ct[off + i].toInt() and 0xFF) xor (ks[i].toInt() and 0xFF)).toByte()
            }
            off += 64
        }
        return pt
    }

    private fun chacha20Block(key: ByteArray, counter: Int, nonce: ByteArray): ByteArray {
        val state = IntArray(16)
        state[0] = 0x61707865
        state[1] = 0x3320646e
        state[2] = 0x79622d32
        state[3] = 0x6b206574
        for (i in 0 until 8) state[4 + i] = readLe32(key, i * 4)
        state[12] = counter
        for (i in 0 until 3) state[13 + i] = readLe32(nonce, i * 4)

        val x = state.copyOf()
        for (r in 0 until 10) {
            qr(x, 0, 4, 8, 12)
            qr(x, 1, 5, 9, 13)
            qr(x, 2, 6, 10, 14)
            qr(x, 3, 7, 11, 15)
            qr(x, 0, 5, 10, 15)
            qr(x, 1, 6, 11, 12)
            qr(x, 2, 7, 8, 13)
            qr(x, 3, 4, 9, 14)
        }
        val out = ByteArray(64)
        for (i in 0 until 16) {
            writeLe32(out, i * 4, x[i] + state[i])
        }
        return out
    }

    private fun qr(x: IntArray, a: Int, b: Int, c: Int, d: Int) {
        x[a] += x[b]; x[d] = Integer.rotateLeft(x[d] xor x[a], 16)
        x[c] += x[d]; x[b] = Integer.rotateLeft(x[b] xor x[c], 12)
        x[a] += x[b]; x[d] = Integer.rotateLeft(x[d] xor x[a], 8)
        x[c] += x[d]; x[b] = Integer.rotateLeft(x[b] xor x[c], 7)
    }

    private fun buildPoly1305Input(aad: ByteArray, ct: ByteArray): ByteArray {
        val aadPad = (16 - (aad.size % 16)) % 16
        val ctPad = (16 - (ct.size % 16)) % 16
        val total = aad.size + aadPad + ct.size + ctPad + 16
        val out = ByteArray(total)
        var pos = 0
        System.arraycopy(aad, 0, out, pos, aad.size)
        pos += aad.size + aadPad
        System.arraycopy(ct, 0, out, pos, ct.size)
        pos += ct.size + ctPad
        writeLe64(out, pos, aad.size.toLong())
        writeLe64(out, pos + 8, ct.size.toLong())
        return out
    }

    private fun poly1305Mac(otk: ByteArray, msg: ByteArray): ByteArray {
        val rBytes = otk.copyOfRange(0, 16)
        rBytes[3] = (rBytes[3].toInt() and 15).toByte()
        rBytes[7] = (rBytes[7].toInt() and 15).toByte()
        rBytes[11] = (rBytes[11].toInt() and 15).toByte()
        rBytes[15] = (rBytes[15].toInt() and 15).toByte()
        rBytes[4] = (rBytes[4].toInt() and 252).toByte()
        rBytes[8] = (rBytes[8].toInt() and 252).toByte()
        rBytes[12] = (rBytes[12].toInt() and 252).toByte()

        val r = leBytesToBigInt(rBytes)
        val s = leBytesToBigInt(otk.copyOfRange(16, 32))
        val p = BigInteger.ONE.shiftLeft(130).subtract(BigInteger.valueOf(5))

        var acc = BigInteger.ZERO
        var off = 0
        while (off < msg.size) {
            val len = minOf(16, msg.size - off)
            val chunk = ByteArray(len + 1)
            System.arraycopy(msg, off, chunk, 0, len)
            chunk[len] = 1
            acc = acc.add(leBytesToBigInt(chunk)).multiply(r).mod(p)
            off += 16
        }
        val tagInt = acc.add(s)
        val out = ByteArray(16)
        val mag = tagInt.toByteArray()
        for (i in 0 until 16) {
            val idx = mag.size - 1 - i
            out[i] = if (idx >= 0) mag[idx] else 0
        }
        return out
    }

    private fun leBytesToBigInt(le: ByteArray): BigInteger {
        val be = ByteArray(le.size)
        for (i in le.indices) be[i] = le[le.size - 1 - i]
        return BigInteger(1, be)
    }

    private fun readLe32(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun writeLe32(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v ushr 8) and 0xFF).toByte()
        b[off + 2] = ((v ushr 16) and 0xFF).toByte()
        b[off + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    private fun writeLe64(b: ByteArray, off: Int, v: Long) {
        for (i in 0 until 8) {
            b[off + i] = ((v ushr (8 * i)) and 0xFFL).toByte()
        }
    }

    private fun readBe32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFFL) shl 24) or
            ((b[off + 1].toLong() and 0xFFL) shl 16) or
            ((b[off + 2].toLong() and 0xFFL) shl 8) or
            (b[off + 3].toLong() and 0xFFL)

    private fun readBe16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun b64UrlDecode(s: String): ByteArray {
        val clean = s.trim()
        val pad = (4 - (clean.length % 4)) % 4
        val padded = clean + "=".repeat(pad)
        return try {
            Base64.decode(padded, Base64.URL_SAFE)
        } catch (_: Exception) {
            Base64.decode(padded, Base64.DEFAULT)
        }
    }

    private fun isTruthy(obj: JSONObject, key: String): Boolean {
        val v = obj.opt(key)?.toString()?.lowercase() ?: return false
        return v == "true" || v == "1" || v == "yes"
    }

    private fun urlEncode(s: String): String =
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun encodeQuery(q: Map<String, String>): String =
        q.entries.sortedBy { it.key }.joinToString("&") { (k, v) ->
            "${urlEncode(k)}=${urlEncode(v)}"
        }
}
