package com.example.subtitlefloat

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 视频直链解析
 * 注意：各平台反爬策略经常变化，这里给的是基础实现，实际使用需要根据当前平台规则调整
 * 建议参考 GitHub 上持续维护的开源项目，例如 yt-dlp、或国内的 douyin-downloader 等
 */
object VideoParser {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private const val UA = "Mozilla/5.0 (iPhone; CPU iPhone OS 15_0 like Mac OS X) " +
            "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.0 Mobile/15E148 Safari/604.1"

    /**
     * 接收用户从短视频App复制的分享文本（通常是一段带URL的文字）
     * 返回可直接下载的视频直链（或可被通义听悟拉取的URL）
     */
    fun parse(shareText: String): String? {
        val url = extractUrl(shareText) ?: return null

        return try {
            when {
                url.contains("douyin") -> parseDouyin(url)
                url.contains("kuaishou") -> parseKuaishou(url)
                url.contains("bilibili") || url.contains("b23.tv") -> parseBilibili(url)
                url.contains("xhslink") || url.contains("xiaohongshu") -> parseXiaohongshu(url)
                else -> {
                    // 如果本身就是直链 (.mp4 / .m3u8)，直接返回
                    if (url.endsWith(".mp4") || url.contains(".mp4?") || url.contains(".m3u8")) {
                        url
                    } else null
                }
            }
        } catch (e: Exception) {
            Log.e("VideoParser", "解析失败", e)
            null
        }
    }

    private fun extractUrl(text: String): String? {
        val regex = Regex("""https?://[\w\-._~:/?#\[\]@!$&'()*+,;=%]+""")
        return regex.find(text)?.value
    }

    /**
     * 抖音解析：
     * 1) 短链展开得到真实分享页
     * 2) 从页面中提取 video_id，请求 iesdouyin 的 item detail 接口
     * 3) 拿到无水印直链
     * 下面是简化示意，实际 item detail 接口路径和参数会变
     */
    private fun parseDouyin(shortUrl: String): String? {
        val realUrl = followRedirect(shortUrl) ?: return null
        // 从 realUrl 里提取 video id
        val idRegex = Regex("""/(?:video|note)/(\d+)""")
        val videoId = idRegex.find(realUrl)?.groupValues?.get(1) ?: return null

        // 请求 detail 接口（这个接口经常变动，需要实测后更新）
        val apiUrl = "https://www.iesdouyin.com/web/api/v2/aweme/iteminfo/?item_ids=$videoId"
        val body = httpGet(apiUrl) ?: return null

        // 解析出 play_addr 里的直链并替换 playwm 为 play 得到无水印版本
        val playRegex = Regex(""""play_addr"\s*:\s*\{[^}]*?"url_list"\s*:\s*\[\s*"([^"]+)"""")
        var playUrl = playRegex.find(body)?.groupValues?.get(1) ?: return null
        playUrl = playUrl.replace("playwm", "play").replace("\\u0026", "&")
        return playUrl
    }

    private fun parseKuaishou(url: String): String? {
        val realUrl = followRedirect(url) ?: return null
        val html = httpGet(realUrl) ?: return null
        val regex = Regex(""""photoUrl"\s*:\s*"([^"]+\.mp4[^"]*)"""")
        return regex.find(html)?.groupValues?.get(1)?.replace("\\u002F", "/")
    }

    private fun parseBilibili(url: String): String? {
        // B站解析复杂（BV号 -> cid -> playurl，需要签名），建议接入第三方解析服务
        // 这里只做占位
        Log.w("VideoParser", "B站解析需要完整实现，暂不支持")
        return null
    }

    private fun parseXiaohongshu(url: String): String? {
        val realUrl = followRedirect(url) ?: return null
        val html = httpGet(realUrl) ?: return null
        val regex = Regex(""""masterUrl"\s*:\s*"([^"]+)"""")
        return regex.find(html)?.groupValues?.get(1)?.replace("\\u002F", "/")
    }

    private fun followRedirect(url: String): String? {
        return try {
            val req = Request.Builder().url(url)
                .header("User-Agent", UA)
                .build()
            client.newCall(req).execute().use { it.request.url.toString() }
        } catch (e: Exception) {
            null
        }
    }

    private fun httpGet(url: String): String? {
        return try {
            val req = Request.Builder().url(url)
                .header("User-Agent", UA)
                .build()
            client.newCall(req).execute().use { it.body?.string() }
        } catch (e: Exception) {
            null
        }
    }
}
