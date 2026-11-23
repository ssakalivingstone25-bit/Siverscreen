package com.example.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil

object CloudflareR2Client {

    private const val REGION = "auto"
    private const val SERVICE = "s3"
    private const val MULTIPART_THRESHOLD_BYTES = 10L * 1024L * 1024L
    private const val PART_SIZE_BYTES = 8 * 1024 * 1024

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    suspend fun listObjects(config: R2Config): Result<List<R2BucketObject>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.isComplete) { "Complete all R2 fields including https:// public URL first." }
            val request = buildSignedRequest(
                config = config,
                method = "GET",
                objectKey = null,
                queryParams = listOf("list-type" to "2", "max-keys" to "250"),
                payloadBytes = ByteArray(0),
                contentType = null
            )
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException(extractS3ErrorMessage(response.code, bodyStr))
                }
                parseListObjectsXml(bodyStr, config)
            }
        }
    }

    suspend fun uploadStream(
        config: R2Config,
        objectKey: String,
        contentType: String,
        totalBytes: Long,
        openInputStream: () -> InputStream?,
        onProgress: (uploadedBytes: Long, totalBytes: Long, partNumber: Int, totalParts: Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            require(config.isComplete) { "Configure your Cloudflare R2 connection first." }
            val safeKey = objectKey.trimStart('/')
            require(!safeKey.contains("..")) { "Invalid object key." }

            if (totalBytes in 1..MULTIPART_THRESHOLD_BYTES) {
                val singleBytes = openInputStream()?.use { it.readBytes() }
                    ?: throw IOException("Unable to read selected file.")
                onProgress(0L, singleBytes.size.toLong(), 1, 1)
                val request = buildSignedRequest(
                    config = config,
                    method = "PUT",
                    objectKey = safeKey,
                    queryParams = emptyList(),
                    payloadBytes = singleBytes,
                    contentType = contentType
                )
                client.newCall(request).execute().use { response ->
                    val errBody = if (response.isSuccessful) "" else response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IOException(extractS3ErrorMessage(response.code, errBody))
                    }
                }
                onProgress(singleBytes.size.toLong(), singleBytes.size.toLong(), 1, 1)
                return@withContext Result.success(config.buildPublicUrl(safeKey))
            }

            // Large files (>10 MB, including 1 GB - 2+ GB movies): S3 Multipart Upload in 8 MiB parts
            val uploadId = initiateMultipartUpload(config, safeKey, contentType)
            val estTotalParts = if (totalBytes > 0L) {
                ceil(totalBytes.toDouble() / PART_SIZE_BYTES.toDouble()).toInt().coerceAtLeast(1)
            } else {
                1
            }

            val completedParts = mutableListOf<Pair<Int, String>>()
            var uploadedBytes = 0L
            var partNumber = 1

            try {
                openInputStream()?.use { input ->
                    val buffer = ByteArray(PART_SIZE_BYTES)
                    while (true) {
                        coroutineContext.ensureActive()
                        val bytesRead = readExactOrEof(input, buffer)
                        if (bytesRead <= 0) break

                        val partPayload = if (bytesRead == buffer.size) {
                            buffer
                        } else {
                            buffer.copyOf(bytesRead)
                        }

                        val eTag = uploadSinglePart(
                            config = config,
                            objectKey = safeKey,
                            uploadId = uploadId,
                            partNumber = partNumber,
                            payload = partPayload
                        )
                        completedParts.add(partNumber to eTag)
                        uploadedBytes += bytesRead.toLong()
                        val safeTotal = maxOf(totalBytes, uploadedBytes)
                        onProgress(uploadedBytes, safeTotal, partNumber, maxOf(estTotalParts, partNumber))
                        partNumber++
                    }
                } ?: throw IOException("Unable to open selected video file.")

                if (completedParts.isEmpty()) {
                    throw IOException("Selected file is empty (0 bytes).")
                }

                completeMultipartUpload(config, safeKey, uploadId, completedParts)
                Result.success(config.buildPublicUrl(safeKey))
            } catch (t: Throwable) {
                withContext(NonCancellable) {
                    runCatching { abortMultipartUpload(config, safeKey, uploadId) }
                }
                if (t is CancellationException) throw t
                Result.failure(t)
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Result.failure(t)
        }
    }

    private fun initiateMultipartUpload(
        config: R2Config,
        objectKey: String,
        contentType: String
    ): String {
        val request = buildSignedRequest(
            config = config,
            method = "POST",
            objectKey = objectKey,
            queryParams = listOf("uploads" to ""),
            payloadBytes = ByteArray(0),
            contentType = contentType
        )
        return client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(extractS3ErrorMessage(response.code, bodyStr))
            }
            parseUploadIdXml(bodyStr)
        }
    }

    private fun uploadSinglePart(
        config: R2Config,
        objectKey: String,
        uploadId: String,
        partNumber: Int,
        payload: ByteArray
    ): String {
        val request = buildSignedRequest(
            config = config,
            method = "PUT",
            objectKey = objectKey,
            queryParams = listOf("partNumber" to partNumber.toString(), "uploadId" to uploadId),
            payloadBytes = payload,
            contentType = "application/octet-stream"
        )
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw IOException("Part $partNumber failed: ${extractS3ErrorMessage(response.code, errBody)}")
            }
            response.header("ETag")?.trim()?.takeIf { it.isNotBlank() }
                ?: throw IOException("R2 did not return an ETag for part $partNumber.")
        }
    }

    private fun completeMultipartUpload(
        config: R2Config,
        objectKey: String,
        uploadId: String,
        parts: List<Pair<Int, String>>
    ) {
        val xmlBody = buildString {
            append("<CompleteMultipartUpload>")
            parts.forEach { (num, eTag) ->
                val cleanTag = eTag.trim().trim('"')
                append("<Part><PartNumber>")
                append(num)
                append("</PartNumber><ETag>\"")
                append(cleanTag)
                append("\"</ETag></Part>")
            }
            append("</CompleteMultipartUpload>")
        }.toByteArray(Charsets.UTF_8)

        val request = buildSignedRequest(
            config = config,
            method = "POST",
            objectKey = objectKey,
            queryParams = listOf("uploadId" to uploadId),
            payloadBytes = xmlBody,
            contentType = "application/xml"
        )
        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(extractS3ErrorMessage(response.code, bodyStr))
            }
        }
    }

    private fun abortMultipartUpload(
        config: R2Config,
        objectKey: String,
        uploadId: String
    ) {
        val request = buildSignedRequest(
            config = config,
            method = "DELETE",
            objectKey = objectKey,
            queryParams = listOf("uploadId" to uploadId),
            payloadBytes = ByteArray(0),
            contentType = null
        )
        client.newCall(request).execute().close()
    }

    internal fun buildSignedRequest(
        config: R2Config,
        method: String,
        objectKey: String?,
        queryParams: List<Pair<String, String>>,
        payloadBytes: ByteArray,
        contentType: String?,
        now: Date = Date()
    ): Request {
        val host = config.s3Host
        val bucket = config.normalizedBucketName
        val canonicalUri = buildCanonicalUri(bucket, objectKey)
        val canonicalQuery = buildCanonicalQueryString(queryParams)
        val url = buildString {
            append("https://")
            append(host)
            append(canonicalUri)
            if (canonicalQuery.isNotBlank()) {
                append('?')
                append(canonicalQuery)
            }
        }

        val (amzDate, dateStamp) = formatSigV4Timestamps(now)
        val payloadHash = sha256Hex(payloadBytes)

        val headerPairs = linkedMapOf(
            "host" to host,
            "x-amz-content-sha256" to payloadHash,
            "x-amz-date" to amzDate
        )
        if (!contentType.isNullOrBlank()) {
            headerPairs["content-type"] = contentType.trim()
        }
        val sortedHeaders = headerPairs.toSortedMap()
        val canonicalHeaders = sortedHeaders.entries.joinToString("") { (k, v) -> "$k:$v\n" }
        val signedHeaders = sortedHeaders.keys.joinToString(";")

        val canonicalRequest = buildString {
            append(method).append('\n')
            append(canonicalUri).append('\n')
            append(canonicalQuery).append('\n')
            append(canonicalHeaders).append('\n')
            append(signedHeaders).append('\n')
            append(payloadHash)
        }

        val credentialScope = "$dateStamp/$REGION/$SERVICE/aws4_request"
        val stringToSign = buildString {
            append("AWS4-HMAC-SHA256\n")
            append(amzDate).append('\n')
            append(credentialScope).append('\n')
            append(sha256Hex(canonicalRequest.toByteArray(Charsets.UTF_8)))
        }

        val signingKey = deriveSigningKey(config.secretAccessKey.trim(), dateStamp)
        val signature = hmacSha256(signingKey, stringToSign.toByteArray(Charsets.UTF_8)).toHexString()

        val authorization = "AWS4-HMAC-SHA256 Credential=${config.accessKeyId.trim()}/$credentialScope, " +
            "SignedHeaders=$signedHeaders, Signature=$signature"

        val builder = Request.Builder()
            .url(url)
            .header("Host", host)
            .header("x-amz-date", amzDate)
            .header("x-amz-content-sha256", payloadHash)
            .header("Authorization", authorization)

        if (!contentType.isNullOrBlank()) {
            builder.header("Content-Type", contentType.trim())
        }

        when (method) {
            "GET", "DELETE" -> builder.method(method, null)
            "PUT", "POST" -> {
                val mediaType = (contentType ?: "application/octet-stream").toMediaType()
                builder.method(method, payloadBytes.toRequestBody(mediaType))
            }
            else -> error("Unsupported HTTP method: $method")
        }
        return builder.build()
    }

    internal fun buildCanonicalUri(bucket: String, objectKey: String?): String {
        val bucketPart = CloudR2Encoding.rfc3986Encode(bucket.trim('/'))
        val cleanKey = objectKey?.trimStart('/').orEmpty()
        return if (cleanKey.isBlank()) {
            "/$bucketPart"
        } else {
            val encodedKey = cleanKey.split('/')
                .filter { it.isNotBlank() }
                .joinToString("/") { CloudR2Encoding.rfc3986Encode(it) }
            "/$bucketPart/$encodedKey"
        }
    }

    internal fun buildCanonicalQueryString(queryParams: List<Pair<String, String>>): String {
        if (queryParams.isEmpty()) return ""
        return queryParams
            .map { (k, v) -> CloudR2Encoding.rfc3986Encode(k) to CloudR2Encoding.rfc3986Encode(v) }
            .sortedWith(compareBy<Pair<String, String>> { it.first }.thenBy { it.second })
            .joinToString("&") { (k, v) -> "$k=$v" }
    }

    internal fun parseListObjectsXml(xml: String, config: R2Config): List<R2BucketObject> {
        val doc = parseXmlDocument(xml)
        val contentsNodes = doc.getElementsByTagName("Contents")
        val items = ArrayList<R2BucketObject>(contentsNodes.length)
        for (i in 0 until contentsNodes.length) {
            val element = contentsNodes.item(i) as? Element ?: continue
            val key = element.firstTagText("Key") ?: continue
            if (key.endsWith('/')) continue
            val size = element.firstTagText("Size")?.toLongOrNull() ?: 0L
            val modified = element.firstTagText("LastModified").orEmpty()
            items.add(
                R2BucketObject(
                    key = key,
                    sizeBytes = size,
                    lastModified = modified,
                    publicUrl = config.buildPublicUrl(key)
                )
            )
        }
        return items.sortedByDescending { it.lastModified }
    }

    internal fun parseUploadIdXml(xml: String): String {
        val doc = parseXmlDocument(xml)
        val nodes = doc.getElementsByTagName("UploadId")
        val uploadId = if (nodes.length > 0) nodes.item(0)?.textContent?.trim().orEmpty() else ""
        if (uploadId.isBlank()) {
            throw IOException("Cloudflare R2 did not return a multipart UploadId.")
        }
        return uploadId
    }

    private fun extractS3ErrorMessage(statusCode: Int, xmlBody: String): String {
        val parsedMsg = runCatching {
            val doc = parseXmlDocument(xmlBody)
            val code = doc.getElementsByTagName("Code").item(0)?.textContent?.trim().orEmpty()
            val message = doc.getElementsByTagName("Message").item(0)?.textContent?.trim().orEmpty()
            listOf(code, message).filter { it.isNotBlank() }.joinToString(": ")
        }.getOrDefault("")
        return if (parsedMsg.isNotBlank()) {
            "R2 error (HTTP $statusCode) — $parsedMsg"
        } else {
            "R2 returned HTTP $statusCode. Verify your Account ID, Bucket Name, and API Token permissions."
        }
    }

    private fun parseXmlDocument(xml: String) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setExpandEntityReferences(false) }
    }.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))

    private fun Element.firstTagText(tagName: String): String? {
        val list = getElementsByTagName(tagName)
        return if (list.length > 0) list.item(0)?.textContent?.trim() else null
    }

    private fun readExactOrEof(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val n = input.read(buffer, offset, buffer.size - offset)
            if (n < 0) break
            offset += n
        }
        return offset
    }

    private fun formatSigV4Timestamps(date: Date): Pair<String, String> {
        val utc = TimeZone.getTimeZone("UTC")
        val amzFormat = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply { timeZone = utc }
        val dayFormat = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = utc }
        return amzFormat.format(date) to dayFormat.format(date)
    }

    private fun deriveSigningKey(secretKey: String, dateStamp: String): ByteArray {
        val kSecret = "AWS4$secretKey".toByteArray(Charsets.UTF_8)
        val kDate = hmacSha256(kSecret, dateStamp.toByteArray(Charsets.UTF_8))
        val kRegion = hmacSha256(kDate, REGION.toByteArray(Charsets.UTF_8))
        val kService = hmacSha256(kRegion, SERVICE.toByteArray(Charsets.UTF_8))
        return hmacSha256(kService, "aws4_request".toByteArray(Charsets.UTF_8))
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    private fun ByteArray.toHexString(): String {
        val hex = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    private val HEX_CHARS = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'
    )
}
