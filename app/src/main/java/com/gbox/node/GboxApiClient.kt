package com.gbox.node

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

sealed class ApiResult {
    data class Success(val statusCode: Int, val body: String) : ApiResult()
    data class Error(
        val message: String,
        val statusCode: Int? = null,
        val isAuthError: Boolean = false
    ) : ApiResult()
}

class GboxApiClient(private val context: Context) {

    fun activateKey(key: String, deviceId: String): ApiResult {
        val payload = JSONObject().apply {
            put("key", key)
            put("device_id", deviceId)
        }
        return postJson("/keys/activate", payload)
    }

    fun registerNode(
        key: String,
        deviceId: String,
        manufacturer: String,
        model: String,
        androidVersion: String,
        architecture: String
    ): ApiResult {
        val payload = JSONObject().apply {
            put("key", key)
            put("device_id", deviceId)
            put("manufacturer", manufacturer)
            put("model", model)
            put("android_version", androidVersion)
            put("architecture", architecture)
        }
        return postJson("/nodes/register", payload)
    }

    fun sendHeartbeat(key: String, deviceId: String): ApiResult {
        val payload = JSONObject().apply {
            put("key", key)
            put("device_id", deviceId)
        }
        return postJson("/nodes/heartbeat", payload)
    }

    fun pollNextJob(key: String, deviceId: String): ApiResult {
        val payload = JSONObject().apply {
            put("key", key)
            put("device_id", deviceId)
        }
        return postJson("/nodes/jobs/next", payload)
    }

    fun completeJob(
        key: String,
        deviceId: String,
        jobId: String,
        success: Boolean,
        result: JSONObject,
        error: String,
        durationMs: Long
    ): ApiResult {
        val payload = JSONObject().apply {
            put("key", key)
            put("device_id", deviceId)
            put("job_id", jobId)
            put("success", success)
            put("result", result)
            put("error", error)
            put("duration_ms", durationMs)
        }
        return postJson("/nodes/jobs/complete", payload)
    }

    private fun postJson(path: String, payload: JSONObject): ApiResult {
        if (!hasInternetConnection()) {
            return ApiResult.Error("Sem conexão com a internet. Verifique o Wi-Fi ou dados móveis.")
        }

        var connection: HttpURLConnection? = null
        return try {
            val url = URL("${GboxConfig.BASE_URL}$path")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = GboxConfig.CONNECT_TIMEOUT_MS
                readTimeout = GboxConfig.READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            connection.outputStream.use { os ->
                os.write(payload.toString().toByteArray(Charsets.UTF_8))
                os.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""

            if (code in 200..299) {
                ApiResult.Success(code, responseText)
            } else {
                val serverDetail = extractFastApiDetail(responseText)
                val isAuth = code == 401 || code == 403
                val formattedMessage = when (code) {
                    401, 403 -> "Falha de autenticação ($code): ${serverDetail ?: "Chave inválida, expirada ou não autorizada."}"
                    404 -> "Rota ou recurso não encontrado (404): ${serverDetail ?: path}"
                    422 -> "Dados inválidos (422): ${serverDetail ?: "Verifique chave e device_id."}"
                    in 500..599 -> "Erro interno no servidor GBOX Cloud ($code): ${serverDetail ?: "Tente novamente em instantes."}"
                    else -> "Erro do servidor ($code): ${serverDetail ?: "Resposta inesperada."}"
                }
                ApiResult.Error(formattedMessage, statusCode = code, isAuthError = isAuth)
            }
        } catch (_: UnknownHostException) {
            ApiResult.Error("Não foi possível localizar o servidor GBOX Cloud. Verifique a internet.")
        } catch (_: SocketTimeoutException) {
            ApiResult.Error("Tempo limite esgotado. O servidor no Render pode estar acordando; tente novamente.")
        } catch (_: ConnectException) {
            ApiResult.Error("Falha ao conectar ao servidor GBOX Cloud.")
        } catch (_: SSLException) {
            ApiResult.Error("Erro de certificado/SSL na conexão HTTPS.")
        } catch (e: IOException) {
            ApiResult.Error("Erro de rede: ${e.localizedMessage ?: "falha de comunicação"}")
        } catch (e: Exception) {
            ApiResult.Error("Erro inesperado: ${e.localizedMessage ?: "desconhecido"}")
        } finally {
            connection?.disconnect()
        }
    }

    private fun hasInternetConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun extractFastApiDetail(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        return try {
            val json = JSONObject(rawBody)
            if (!json.has("detail")) return rawBody.take(180)
            val detail = json.get("detail")
            when (detail) {
                is String -> detail
                is JSONArray -> {
                    val messages = mutableListOf<String>()
                    for (i in 0 until detail.length()) {
                        val msg = detail.optJSONObject(i)?.optString("msg")
                        if (!msg.isNullOrBlank()) messages.add(msg)
                    }
                    if (messages.isNotEmpty()) messages.joinToString("; ") else rawBody.take(180)
                }
                else -> detail.toString()
            }
        } catch (_: Exception) {
            rawBody.take(180)
        }
    }
}
