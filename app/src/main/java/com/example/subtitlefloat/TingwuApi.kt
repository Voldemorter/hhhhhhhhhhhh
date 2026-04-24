package com.example.subtitlefloat

import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 通义听悟 API 封装
 *
 * 【重要】这里用的是阿里云 DashScope 的 paraformer-v2 录音文件识别接口，
 * 它和"通义听悟网页端"是同一套引擎但走的是另一条 API 通道。
 *
 * 网页端那个"每天登录领10小时"的免费额度是面向个人终端用户的，
 * 并不对应可调用的 API，硬要接就得模拟登录 cookie，非常脆弱，不推荐。
 *
 * DashScope 的 paraformer-v2 是按调用量计费，开通后也有免费额度，
 * 适合做自己用的工具。控制台: https://dashscope.console.aliyun.com/
 *
 * API 文档: https://help.aliyun.com/zh/dashscope/
 * （接口路径可能随版本变动，使用前请核对最新文档）
 */
class TingwuApi(private val apiKey: String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val submitUrl =
        "https://dashscope.aliyuncs.com/api/v1/services/audio/asr/transcription"
    private val taskBaseUrl = "https://dashscope.aliyuncs.com/api/v1/tasks/"

    /**
     * 传入公网可访问的视频/音频 URL，返回识别出的文本
     * 流程：提交异步任务 -> 轮询任务状态 -> 拉取结果 JSON -> 拼接字幕
     */
    fun recognize(audioOrVideoUrl: String): String? {
        val taskId = submitTask(audioOrVideoUrl) ?: return null
        Log.d("TingwuApi", "任务已提交: $taskId")

        // 轮询
        repeat(60) { // 最多等 5 分钟
            Thread.sleep(5000)
            val (status, resultUrl) = queryTask(taskId)
            Log.d("TingwuApi", "任务状态: $status")
            when (status) {
                "SUCCEEDED" -> {
                    if (resultUrl != null) {
                        return fetchAndParseResult(resultUrl)
                    }
                }
                "FAILED" -> return null
            }
        }
        return null
    }

    private fun submitTask(url: String): String? {
        val json = JSONObject().apply {
            put("model", "paraformer-v2")
            put("input", JSONObject().apply {
                put("file_urls", listOf(url).let {
                    org.json.JSONArray().apply { it.forEach(::put) }
                })
            })
            put("parameters", JSONObject().apply {
                put("language_hints", org.json.JSONArray().apply { put("zh") })
            })
        }

        val req = Request.Builder()
            .url(submitUrl)
            .header("Authorization", "Bearer $apiKey")
            .header("X-DashScope-Async", "enable")
            .header("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return null
                Log.d("TingwuApi", "提交响应: $body")
                JSONObject(body).optJSONObject("output")?.optString("task_id")
            }
        } catch (e: Exception) {
            Log.e("TingwuApi", "提交失败", e)
            null
        }
    }

    private fun queryTask(taskId: String): Pair<String, String?> {
        val req = Request.Builder()
            .url(taskBaseUrl + taskId)
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return "UNKNOWN" to null
                val output = JSONObject(body).optJSONObject("output")
                val status = output?.optString("task_status") ?: "UNKNOWN"
                val resultsArr = output?.optJSONArray("results")
                val transcriptionUrl = if (resultsArr != null && resultsArr.length() > 0) {
                    resultsArr.getJSONObject(0).optString("transcription_url")
                } else null
                status to transcriptionUrl
            }
        } catch (e: Exception) {
            Log.e("TingwuApi", "查询失败", e)
            "UNKNOWN" to null
        }
    }

    private fun fetchAndParseResult(url: String): String? {
        val req = Request.Builder().url(url).get().build()
        return try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return null
                val sb = StringBuilder()
                val transcripts = JSONObject(body).optJSONArray("transcripts")
                if (transcripts != null) {
                    for (i in 0 until transcripts.length()) {
                        val t = transcripts.getJSONObject(i)
                        val text = t.optString("text")
                        if (text.isNotBlank()) sb.append(text).append("\n")
                    }
                }
                sb.toString()
            }
        } catch (e: Exception) {
            Log.e("TingwuApi", "结果解析失败", e)
            null
        }
    }
}
