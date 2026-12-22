package com.github.yohannestz.geoforge.data.net

import com.github.yohannestz.geoforge.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class HttpException(val code: Int, message: String) : IOException(message)

object Http {
    val userAgent = "GeoForge/${BuildConfig.VERSION_NAME} (Android)"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
        }
        .build()

    val json = Json { ignoreUnknownKeys = true }

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap()): JsonElement =
        execute(Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.get().build())

    suspend fun postJson(
        url: String,
        body: JsonElement,
        headers: Map<String, String> = emptyMap(),
    ): JsonElement = execute(
        Request.Builder().url(url)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
    )

    private suspend fun execute(request: Request): JsonElement = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpException(response.code, googleErrorMessage(text) ?: "HTTP ${response.code}")
            }
            json.parseToJsonElement(text)
        }
    }

    /** Extracts `error.message` from Google-style error bodies for friendlier messages. */
    private fun googleErrorMessage(body: String): String? = runCatching {
        val error = json.parseToJsonElement(body).jsonObject["error"]
        when (error) {
            is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
            else -> error?.jsonPrimitive?.contentOrNull
        }
    }.getOrNull()
}
