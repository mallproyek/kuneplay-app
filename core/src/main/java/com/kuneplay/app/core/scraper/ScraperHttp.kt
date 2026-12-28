package com.kuneplay.app.core.scraper

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal data class ScraperHttpResponse(
    val finalUrl: String,
    val body: String,
    val code: Int
)

internal object ScraperHttp {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0 Mobile Safari/537.36"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun get(
        url: String,
        referer: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): ScraperHttpResponse = withContext(Dispatchers.IO) {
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

        client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} saat mengambil $url")
            }
            ScraperHttpResponse(
                finalUrl = response.request.url.toString(),
                body = body,
                code = response.code
            )
        }
    }

    suspend fun postForm(
        url: String,
        form: Map<String, String>,
        referer: String? = null,
        origin: String? = null
    ): ScraperHttpResponse = withContext(Dispatchers.IO) {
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
        client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} saat POST $url")
            }
            ScraperHttpResponse(
                finalUrl = response.request.url.toString(),
                body = body,
                code = response.code
            )
        }
    }
}
