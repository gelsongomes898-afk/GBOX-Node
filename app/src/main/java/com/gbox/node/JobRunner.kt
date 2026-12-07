package com.gbox.node

import android.os.Build
import android.os.SystemClock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class JobOutcome(
    val success: Boolean,
    val result: JSONObject,
    val error: String,
    val durationMs: Long
)

object JobRunner {

    fun execute(taskType: String, payload: JSONObject): JobOutcome {
        val start = SystemClock.elapsedRealtime()
        return try {
            when (taskType) {
                "cpu_benchmark" -> runCpuBenchmark(payload, start)
                "http_check" -> runHttpCheck(payload, start)
                "text_stats" -> runTextStats(payload, start)
                else -> JobOutcome(
                    success = false,
                    result = JSONObject(),
                    error = "Tipo de tarefa não suportado: $taskType",
                    durationMs = SystemClock.elapsedRealtime() - start
                )
            }
        } catch (e: Exception) {
            JobOutcome(
                success = false,
                result = JSONObject(),
                error = e.localizedMessage ?: "Erro ao executar tarefa",
                durationMs = SystemClock.elapsedRealtime() - start
            )
        }
    }

    private fun runCpuBenchmark(payload: JSONObject, start: Long): JobOutcome {
        val iterations = payload.optInt("iterations", 500_000).coerceIn(10_000, 5_000_000)
        val digest = MessageDigest.getInstance("SHA-256")
        var current = "gbox-bench".toByteArray(Charsets.UTF_8)

        for (i in 0 until iterations) {
            digest.reset()
            current = digest.digest(current)
        }

        val hex = current.joinToString("") { "%02x".format(it) }
        val duration = SystemClock.elapsedRealtime() - start

        val result = JSONObject().apply {
            put("iterations", iterations)
            put("final_hash", hex.take(24))
            put("device_model", Build.MODEL)
        }
        return JobOutcome(true, result, "", duration)
    }

    private fun runHttpCheck(payload: JSONObject, start: Long): JobOutcome {
        val targetUrl = payload.optString("url", "").trim()
        if (!(targetUrl.startsWith("https://") || targetUrl.startsWith("http://"))) {
            return JobOutcome(
                false,
                JSONObject(),
                "URL inválida",
                SystemClock.elapsedRealtime() - start
            )
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL(targetUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
            }
            val code = conn.responseCode
            val duration = SystemClock.elapsedRealtime() - start
            val result = JSONObject().apply {
                put("url", targetUrl)
                put("http_status", code)
                put("latency_ms", duration)
                put("device_model", Build.MODEL)
            }
            JobOutcome(true, result, "", duration)
        } finally {
            conn?.disconnect()
        }
    }

    private fun runTextStats(payload: JSONObject, start: Long): JobOutcome {
        val text = payload.optString("text", "")
        if (text.isEmpty()) {
            return JobOutcome(
                false,
                JSONObject(),
                "Texto vazio",
                SystemClock.elapsedRealtime() - start
            )
        }

        val words = text.trim().split(Regex("\\s+")).size
        val lines = text.lines().size
        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val duration = SystemClock.elapsedRealtime() - start
        val result = JSONObject().apply {
            put("characters", text.length)
            put("words", words)
            put("lines", lines)
            put("sha256", sha256.take(24))
            put("device_model", Build.MODEL)
        }
        return JobOutcome(true, result, "", duration)
    }
}
