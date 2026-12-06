package com.nexogram.app.data

import com.nexogram.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class User(val id: Long, val email: String, val name: String?)

data class VerifyResult(val token: String, val isNew: Boolean, val user: User)

/** Ошибка API. [code] — машинный код с сервера (wrong_code, too_soon, unauthorized, network ...). */
class ApiException(
    val code: String,
    override val message: String,
    val retryAfter: Int = 0,
) : Exception(message)

object Api {
    private val base = BuildConfig.API_BASE_URL.trimEnd('/')

    /** Просит сервер отправить код на почту. Возвращает, через сколько секунд можно запросить снова. */
    suspend fun requestCode(email: String): Int {
        val res = call("POST", "/auth/request-code", JSONObject().put("email", email))
        return res.optInt("retryAfter", 60)
    }

    /** Проверяет код. Если почты нет в базе, сервер создаёт аккаунт (isNew = true). */
    suspend fun verify(email: String, code: String): VerifyResult {
        val res = call("POST", "/auth/verify", JSONObject().put("email", email).put("code", code))
        return VerifyResult(
            token = res.getString("token"),
            isNew = res.optBoolean("isNew", false),
            user = res.getJSONObject("user").toUser(),
        )
    }

    suspend fun me(token: String): User =
        call("GET", "/me", token = token).getJSONObject("user").toUser()

    suspend fun setName(token: String, name: String): User =
        call("POST", "/me", JSONObject().put("name", name), token).getJSONObject("user").toUser()

    private fun JSONObject.toUser() = User(
        id = getLong("id"),
        email = getString("email"),
        // optString вернул бы строку "null" для JSON null, поэтому проверяем явно
        name = if (isNull("name")) null else getString("name"),
    )

    private suspend fun call(
        method: String,
        path: String,
        body: JSONObject? = null,
        token: String? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        val conn = URL(base + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/json")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }

            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = if (text.isNotBlank()) JSONObject(text) else JSONObject()

            if (status !in 200..299) {
                throw ApiException(
                    code = json.optString("error", "http_$status"),
                    message = json.optString("message", "Ошибка сервера ($status)"),
                    retryAfter = json.optInt("retryAfter", 0),
                )
            }
            json
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw ApiException("network", "Нет соединения с сервером")
        } catch (e: JSONException) {
            throw ApiException("bad_response", "Сервер вернул неожиданный ответ")
        } finally {
            conn.disconnect()
        }
    }
}
