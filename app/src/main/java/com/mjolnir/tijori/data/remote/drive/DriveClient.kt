package com.mjolnir.tijori.data.remote.drive

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Minimal Google Drive v3 REST client, limited to the hidden `appDataFolder`: a private
 * area only THIS app can see (it doesn't show up in the user's normal Drive).
 */
@Singleton
class DriveClient @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
) {
    suspend fun listFiles(token: String, query: String? = null): List<DriveFile> {
        val all = mutableListOf<DriveFile>()
        var page: String? = null
        do {
            val url = "$API/files".toHttpUrl().newBuilder()
                .addQueryParameter("spaces", "appDataFolder")
                .addQueryParameter("fields", "nextPageToken,files(id,name,appProperties)")
                .addQueryParameter("pageSize", "100")
                .apply {
                    if (query != null) addQueryParameter("q", query)
                    if (page != null) addQueryParameter("pageToken", page)
                }
                .build()
            val body = call(Request.Builder().url(url).get().auth(token).build()) { it.body.string() }
            val parsed = json.decodeFromString<DriveFileList>(body)
            all += parsed.files
            page = parsed.nextPageToken
        } while (page != null)
        return all
    }

    suspend fun findByName(token: String, name: String): DriveFile? =
        listFiles(token, "name = '$name' and trashed = false").firstOrNull()

    suspend fun findByDocId(token: String, docId: String): DriveFile? =
        listFiles(token, "appProperties has { key='docId' and value='$docId' } and trashed = false")
            .firstOrNull()

    /** Resumable upload in two steps: (1) send metadata, get an upload URL; (2) PUT the bytes. */
    suspend fun createFile(
        token: String,
        name: String,
        appProperties: Map<String, String>,
        content: RequestBody,
    ): String {
        val metadata: JsonObject = buildJsonObject {
            put("name", name)
            put("parents", buildJsonArray { add(JsonPrimitive("appDataFolder")) })
            put("appProperties", buildJsonObject { appProperties.forEach { (k, v) -> put(k, v) } })
        }
        val start = Request.Builder()
            .url("$UPLOAD/files?uploadType=resumable&fields=id")
            .post(json.encodeToString(metadata).toRequestBody(JSON_MEDIA))
            .header("X-Upload-Content-Type", "application/octet-stream")
            .auth(token).build()
        val sessionUrl = call(start) { it.header("Location") ?: throw DriveException(-1, "No upload URL") }

        val upload = Request.Builder().url(sessionUrl).put(content).auth(token).build()
        val resp = call(upload) { it.body.string() }
        return json.decodeFromString<DriveFile>(resp).id
    }

    suspend fun download(token: String, fileId: String, target: File) {
        val req = Request.Builder().url("$API/files/$fileId?alt=media").get().auth(token).build()
        call(req) { r -> r.body.byteStream().use { input -> target.outputStream().use { input.copyTo(it) } } }
    }

    suspend fun downloadBytes(token: String, fileId: String): ByteArray =
        call(Request.Builder().url("$API/files/$fileId?alt=media").get().auth(token).build()) { it.body.bytes() }

    suspend fun delete(token: String, fileId: String) {
        val req = Request.Builder().url("$API/files/$fileId").delete().auth(token).build()
        try {
            call(req) { }
        } catch (e: DriveException) {
            if (e.code != 404) throw e // already gone = success
        }
    }

    private suspend fun <T> call(request: Request, handle: (Response) -> T): T =
        withContext(Dispatchers.IO) {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val reason = errorReason(response)
                    Log.w(TAG, "Drive HTTP ${response.code} reason=$reason")
                    throw DriveException(response.code, "Drive error ${response.code}", reason)
                }
                handle(response)
            }
        }

    /** Google's error JSON carries `error.errors[0].reason` or `error.status`; it has no user data. */
    private fun errorReason(response: Response): String? = runCatching {
        val root = json.parseToJsonElement(response.body.string()).jsonObject["error"]?.jsonObject
        val first = root?.get("errors")?.jsonArray?.firstOrNull()?.jsonObject?.get("reason")?.jsonPrimitive?.content
        first ?: root?.get("status")?.jsonPrimitive?.content
    }.getOrNull()

    private fun Request.Builder.auth(token: String) = header("Authorization", "Bearer $token")

    private companion object {
        const val TAG = "DriveClient"
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        val JSON_MEDIA = "application/json; charset=UTF-8".toMediaType()
    }
}
