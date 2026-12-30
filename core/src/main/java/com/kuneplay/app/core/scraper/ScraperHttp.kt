package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.network.DohDns
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class ScraperHttpResponse(
    val finalUrl: String,
    val body: String,
    val code: Int,
    val headers: Map<String, String> = emptyMap()
)

internal data class ScraperProbeResult(
    val code: Int,
    val contentType: String?,
    val finalUrl: String,
    val sample: String,
    val location: String? = null,
    val error: String? = null
)

internal object ScraperHttp {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0 Mobile Safari/537.36"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .dns(DohDns.DEFAULT)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun get(
        url: String,
        referer: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): ScraperHttpResponse {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
            .header(
                "Accept",
                "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
            )
        if (!referer.isNullOrBlank()) {
            builder.header("Referer", referer)
        }
        extraHeaders.forEach { (key, value) -> builder.header(key, value) }
        return execute(builder.build())
    }

    suspend fun postForm(
        url: String,
        form: Map<String, String>,
        referer: String? = null,
        origin: String? = null
    ): ScraperHttpResponse {
        val bodyBuilder = FormBody.Builder()
        form.forEach { (key, value) -> bodyBuilder.add(key, value) }
        val builder = Request.Builder()
            .url(url)
            .post(bodyBuilder.build())
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
        if (!referer.isNullOrBlank()) {
            builder.header("Referer", referer)
        }
        if (!origin.isNullOrBlank()) {
            builder.header("Origin", origin)
        }
        return execute(builder.build())
    }

    suspend fun probe(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): ScraperProbeResult = suspendCancellableCoroutine { continuation ->
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", USER_AGENT)
            .header("Range", "bytes=0-1023")
        headers.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank() && !key.equals("Range", ignoreCase = true)) {
                builder.header(key, value)
            }
        }
        val call = client.newCall(builder.build())
        continuation.invokeOnCancellation {
            try {
                call.cancel()
            } catch (_: Throwable) {
            }
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) {
                    continuation.resume(
                        ScraperProbeResult(
                            code = 0,
                            contentType = null,
                            finalUrl = url,
                            sample = "",
                            error = e.message ?: e.javaClass.simpleName
                        )
                    )
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    val sampleBytes = ByteArray(1024)
                    var total = 0
                    try {
                        val stream = resp.body?.byteStream()
                        if (stream != null) {
                            while (total < sampleBytes.size) {
                                val read = stream.read(sampleBytes, total, sampleBytes.size - total)
                                if (read <= 0) break
                                total += read
                            }
                        }
                    } catch (_: Throwable) {
                    }
                    val sample = String(sampleBytes, 0, total, Charsets.ISO_8859_1)
                    if (continuation.isActive) {
                        continuation.resume(
                            ScraperProbeResult(
                                code = resp.code,
                                contentType = resp.header("Content-Type"),
                                finalUrl = resp.request.url.toString(),
                                sample = sample,
                                location = resp.header("Location")
                            )
                        )
                    }
                }
            }
        })
    }

    /**
     * Request generik untuk API JSON (header dan body dikirim apa adanya,
     * tanpa default header browser) — dipakai oleh sumber seperti MovieBox.
     */
    suspend fun request(
        method: String,
        url: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap()
    ): ScraperHttpResponse = execute(buildRequest(method, url, body, headers), throwOnHttpError = true)

    /**
     * Sama seperti [request], tetapi mengembalikan response non-2xx apa adanya beserta header,
     * sehingga resolver dapat menangani 401/refresh token secara eksplisit.
     */
    suspend fun requestRaw(
        method: String,
        url: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap()
    ): ScraperHttpResponse = execute(buildRequest(method, url, body, headers), throwOnHttpError = false)

    private fun buildRequest(
        method: String,
        url: String,
        body: String?,
        headers: Map<String, String>
    ): Request {
        val builder = Request.Builder().url(url)
        headers.forEach { (key, value) -> builder.header(key, value) }
        val upper = method.uppercase()
        if (upper == "POST" || upper == "PUT" || upper == "PATCH") {
            val contentType = headers.entries
                .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
                ?.value
                ?: "application/json"
            builder.method(upper, (body ?: "").toRequestBody(contentType.toMediaType()))
        } else {
            builder.method(upper, null)
        }
        return builder.build()
    }

    private suspend fun execute(
        request: Request,
        throwOnHttpError: Boolean = true
    ): ScraperHttpResponse =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation {
                try {
                    call.cancel()
                } catch (_: Throwable) {
                }
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        try {
                            val body = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful && throwOnHttpError) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(
                                        IllegalStateException("HTTP ${resp.code} saat mengambil ${request.url}")
                                    )
                                }
                            } else if (continuation.isActive) {
                                val responseHeaders = buildMap {
                                    resp.headers.names().forEach { name ->
                                        resp.header(name)?.let { value -> put(name, value) }
                                    }
                                }
                                continuation.resume(
                                    ScraperHttpResponse(
                                        finalUrl = resp.request.url.toString(),
                                        body = body,
                                        code = resp.code,
                                        headers = responseHeaders
                                    )
                                )
                            }
                        } catch (e: Exception) {
                            if (continuation.isActive) continuation.resumeWithException(e)
                        }
                    }
                }
            })
        }
}
