package cn.spacexc.wearbili.remake.common.networking

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import cn.spacexc.bilibilisdk.data.CookiesManager
import cn.spacexc.bilibilisdk.network.APP_KEY
import cn.spacexc.bilibilisdk.network.APP_SEC
import cn.spacexc.bilibilisdk.network.BasicResponseDto
import cn.spacexc.wearbili.common.EncryptUtils
import cn.spacexc.wearbili.common.domain.log.logd
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.cookies.cookies
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.logging.SIMPLE
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.readBytes
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.userAgent
import io.ktor.serialization.gson.gson
import io.ktor.serialization.kotlinx.protobuf.protobuf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.isEmpty
import io.ktor.utils.io.core.readBytes
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.net.URLEncoder
import java.util.TreeMap


/**
 * Created by XC-Qan on 2023/3/22.
 * I'm very cute so please be nice to my code!
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 */

const val USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
const val BASE_URL = "https://www.bilibili.com" //Referer必须符合^https?://(\S+).bilibili.com

class KtorNetworkUtils(val cookiesManager: CookiesManager) {
    @OptIn(ExperimentalSerializationApi::class)
    val client = HttpClient(CIO) {
        install(ContentNegotiation) {
            gson {
                serializeNulls()
                enableComplexMapKeySerialization()
            }
            protobuf()
        }
        install(Logging) {
            logger = Logger.SIMPLE
            level = LogLevel.ALL
        }
        install(HttpCookies) {
            storage = cookiesManager
        }
        expectSuccess = true

    }

    private val downloadClient = HttpClient(CIO) {
        install(HttpTimeout)
        engine {
            requestTimeout = 0
        }
    }

    private val noRedirectClient = HttpClient(CIO) {
        followRedirects = false
    }


    suspend inline fun <reified T> get(url: String): NetworkResponse<T> {
        return try {
            val response = client.get(url) {
                userAgent(USER_AGENT)
                header("Referer", BASE_URL)
            }
            return if (response.status == HttpStatusCode.OK) {
                with(cookiesManager) {
                    response.interceptAndSaveCookies()
                }

                val body = response.body<BasicResponseDto>()
                if (body.code == 0) {
                    NetworkResponse.Success(data = response.body(), apiUrl = url)
                } else {
                    NetworkResponse.Failed(message = body.message, apiUrl = url, code = body.code)
                }
            } else {
                val body = response.body<BasicResponseDto>()
                NetworkResponse.Failed(
                    code = body.code, message = body.message,
                    data = null,
                    apiUrl = url
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            NetworkResponse.Failed(
                code = -1, message = e.message ?: "Unknown error",
                data = null,
                apiUrl = url
            )
        }
    }

    suspend fun getBytes(
        url: String,
        builder: HttpRequestBuilder.() -> Unit = {}
    ): ByteArray? {
        return try {
            val response = client.get(url) {
                userAgent(cn.spacexc.bilibilisdk.network.USER_AGENT)
                header("Referer", cn.spacexc.bilibilisdk.network.BASE_URL)
                builder()
            }
            with(cookiesManager) {
                response.interceptAndSaveCookies()
            }

            return response.readBytes()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend inline fun <reified T> getWithAppSign(
        host: String,
        origParams: String,
        appKey: String = APP_KEY,
        appSec: String = APP_SEC,
        builder: HttpRequestBuilder.() -> Unit = {}
    ): NetworkResponse<T> {
        var temp = origParams
        temp += "&appkey=$appKey"
        temp = temp.split("&").sorted().joinToString(separator = "&")
        val sign = cn.spacexc.bilibilisdk.utils.EncryptUtils.md5("$temp$appSec")
        val param = "$temp&sign=$sign"
        return get(url = "$host?$param", builder = builder)
    }

    /**
     * 携带 WBI 签名的 GET 请求
     *
     * 2023 年后 B 站 web 端接口（视频信息、搜索、评论等）普遍接入 WBI 风控，
     * 缺少 w_rid/wts 会返回 -403 或 v_voucher。
     */
    suspend inline fun <reified T> getWithWebiSignature(
        host: String,
        params: String
    ): NetworkResponse<T> {
        val key = cn.spacexc.bilibilisdk.BilibiliSdkManager.dataManager
            .getString("webi_signature_key", null)
        val query = if (!key.isNullOrEmpty()) {
            cn.spacexc.bilibilisdk.network.WbiSignatureUtils.sign(params, key)
        } else params
        return get(url = "$host?$query")
    }

    suspend fun getRedirectUrl(url: String): String? {
        //if(response.status != HttpStatusCode.Found) return null
        return noRedirectClient.get(url).headers["location"]
    }

    suspend inline fun <reified T> get(
        url: String,
        builder: HttpRequestBuilder.() -> Unit
    ): NetworkResponse<T> {
        return try {
            val response = client.get(url) {
                userAgent(USER_AGENT)
                header("Referer", BASE_URL)
                builder()
            }
            with(cookiesManager) {
                response.interceptAndSaveCookies()
            }

            response.request.headers.logd("request headers for $url")
            return if (response.status == HttpStatusCode.OK) {
                NetworkResponse.Success(data = response.body(), apiUrl = url)
            } else {
                val body = response.body<BasicResponseDto>()
                NetworkResponse.Failed(
                    code = body.code, message = body.message,
                    data = null,
                    apiUrl = url
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            NetworkResponse.Failed(
                code = -1, message = e.message ?: "Unknown error",
                data = null,
                apiUrl = url
            )
        }
    }

    suspend inline fun <reified T> post(
        url: String,
        form: Map<String, String>
    ): NetworkResponse<T> {
        val params = Parameters.build {
            form.forEach {
                append(it.key, it.value)
            }
        }
        return try {
            val response = client.submitForm(formParameters = params, url = url) {
                userAgent(USER_AGENT)
                header("Referer", BASE_URL)
            }
            with(cookiesManager) {
                response.interceptAndSaveCookies()
            }

            return if (response.status == HttpStatusCode.OK) {
                NetworkResponse.Success(data = response.body(), apiUrl = url)
            } else {
                val body = response.body<BasicResponseDto>()
                NetworkResponse.Failed(
                    code = body.code, message = body.message,
                    data = null,
                    apiUrl = url
                )
            }
        } /*catch (e: SocketException) {
            NetworkResponse.Failed(code = -1, message = e.message ?: "Unknown error", null)
        } catch (e: JsonSyntaxException) {
            NetworkResponse.Failed(code = -1, message = e.message ?: "Unknown error", null)
        } catch (e: JsonConvertException) {
            NetworkResponse.Failed(code = -1, message = e.message ?: "Unknown error", null)
        } catch (e: UnresolvedAddressException) {
            NetworkResponse.Failed(code = -1, message = e.message ?: "Unknown error", null)
        }*/ catch (e: Exception) {
            e.printStackTrace()
            NetworkResponse.Failed(
                code = -1, message = e.message ?: "Unknown error",
                data = null,
                apiUrl = url
            )
        }
    }

    suspend inline fun <reified T, reified B> post(
        url: String,
        body: B
    ): NetworkResponse<T> {
        return try {
            val response = client.post(url) {
                setBody(body)
                contentType(ContentType.Application.Json)
                userAgent(USER_AGENT)
                header("Referer", BASE_URL)
            }
            with(cookiesManager) {
                response.interceptAndSaveCookies()
            }

            return if (response.status == HttpStatusCode.OK) {
                NetworkResponse.Success(data = response.body(), apiUrl = url)
            } else {
                val responseBody = response.body<BasicResponseDto>()
                println(responseBody)
                NetworkResponse.Failed(
                    code = responseBody.code,
                    message = responseBody.message,
                    data = null,
                    apiUrl = url
                )
            }
        } /*catch (e: SocketException) {
            NetworkResponse.Failed(code = -1, message = e.message ?: "Unknown error", null)
        } catch (e: JsonSyntaxException) {
            NetworkResponse.Failed(code = -1, message = e.message ?: "Unknown error", null)
        } catch (e: JsonConvertException) {
            NetworkResponse.Failed(code = -1, message = e.message ?: "Unknown error", null)
        } catch (e: UnresolvedAddressException) {
            NetworkResponse.Failed(code = -1, message = e.message ?: "Unknown error", null)
        }*/ catch (e: Exception) {
            e.printStackTrace()
            NetworkResponse.Failed(
                code = -1, message = e.message ?: "Unknown error",
                data = null,
                apiUrl = url
            )
        }
    }

    /**
     * @param onProgressUpdate 进度更新回调，如果在外部调用的时候返回false会取消下载
     * @param onDownloadFinished 其实这个回调只是为了传回一个结果而已，毕竟lambda内不能直接return嘛，，，
     */
    suspend fun downloadFile(
        url: String,
        file: File,
        onProgressUpdate: suspend (Float) -> Boolean,
        onDownloadFinished: suspend (Boolean) -> Unit,
        referer: String = "https://www.bilibili.com/",
        userAgent: String = USER_AGENT
    ) {
        runBlocking {
            downloadClient.prepareGet(url) {
                header("User-Agent", userAgent)
                header("Referer", referer)
                header("Origin", "https://www.bilibili.com")
            }.execute { httpResponse ->
                // CDN 拒绝时（403/404）会返回一段错误文本，必须当成失败，否则会写进视频文件里
                if (httpResponse.status.value !in 200..299) {
                    onDownloadFinished(false)
                } else {
                    try {
                        val channel: ByteReadChannel = httpResponse.body()
                        while (!channel.isClosedForRead) {
                            val packet =
                                channel.readRemaining(/*DEFAULT_BUFFER_SIZE.toLong()*/1024 * 1024)
                            while (!packet.isEmpty) {
                                val bytes = packet.readBytes()
                                file.appendBytes(bytes)
                                val shouldContinue = onProgressUpdate(
                                    file.length().toFloat() / (httpResponse.contentLength()
                                        ?: 1).toInt()
                                )
                            }
                        }
                        onDownloadFinished(file.length() > 0)
                    } catch (e: Exception) {
                        onDownloadFinished(false)
                    }
                }
            }
        }
        //downloadClient.close()
    }

    /**
     * 多线程 + 断点续传下载。
     *
     * 每个分块写到 xxx.partN，进程被杀或任务重试后按已有大小继续请求 Range；
     * 所有分块下完再按顺序合并成目标文件，中途失败会保留 part 文件，下次接着下。
     */
    suspend fun downloadFileMultiThread(
        url: String,
        file: File,
        threadCount: Int,
        onProgressUpdate: suspend (Float) -> Boolean,
        onDownloadFinished: suspend (Boolean) -> Unit,
        referer: String = "https://www.bilibili.com/",
        userAgent: String = USER_AGENT
    ) {
        val threads = threadCount.coerceIn(1, 8)
        var totalSize = -1L
        var rangeSupported = false

        // 先用 Range: bytes=0-0 探测文件大小与是否支持分段
        try {
            downloadClient.prepareGet(url) {
                header("User-Agent", userAgent)
                header("Referer", referer)
                header("Origin", "https://www.bilibili.com")
                header(HttpHeaders.Range, "bytes=0-0")
            }.execute { response ->
                when (response.status.value) {
                    206 -> {
                        rangeSupported = true
                        totalSize = response.headers[HttpHeaders.ContentRange]
                            ?.substringAfterLast('/')
                            ?.trim()
                            ?.toLongOrNull() ?: -1L
                    }

                    200 -> totalSize = response.contentLength() ?: -1L
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 不支持分段或只有 1 个线程时走单线程，同样支持续传
        if (!rangeSupported || totalSize <= 0 || threads <= 1) {
            onDownloadFinished(
                downloadSingleThread(url, file, totalSize, onProgressUpdate, referer, userAgent)
            )
            return
        }

        val chunkSize = totalSize / threads
        val tasks = (0 until threads).map { index ->
            val start = index * chunkSize
            val end = if (index == threads - 1) totalSize - 1 else start + chunkSize - 1
            DownloadChunk(
                index = index,
                start = start,
                end = end,
                file = File(file.parentFile, "${file.name}.part$index")
            )
        }

        val progress = AtomicLongArray(threads)
        val cancelled = AtomicBoolean(false)
        val lastReport = AtomicLong(0)

        coroutineScope {
            tasks.forEach { chunk ->
                launch(Dispatchers.IO) {
                    if (cancelled.get()) return@launch
                    val already = if (chunk.file.exists()) chunk.file.length() else 0L
                    progress.set(chunk.index, already)
                    val offset = chunk.start + already
                    if (offset > chunk.end) return@launch
                    try {
                        downloadClient.prepareGet(url) {
                            header("User-Agent", userAgent)
                            header("Referer", referer)
                            header("Origin", "https://www.bilibili.com")
                            header(HttpHeaders.Range, "bytes=$offset-${chunk.end}")
                        }.execute { response ->
                            if (response.status.value !in 200..299) {
                                cancelled.set(true)
                            } else {
                                val channel = response.body<ByteReadChannel>()
                                FileOutputStream(chunk.file, true).use { output ->
                                    while (!channel.isClosedForRead && !cancelled.get()) {
                                        val packet = channel.readRemaining(256 * 1024)
                                        if (packet.isEmpty) continue
                                        val bytes = packet.readBytes()
                                        output.write(bytes)
                                        progress.addAndGet(chunk.index, bytes.size.toLong())
                                        val now = System.currentTimeMillis()
                                        if (now - lastReport.get() > 150) {
                                            lastReport.set(now)
                                            val downloaded = (0 until threads).sumOf { progress.get(it) }
                                            if (!onProgressUpdate(
                                                    (downloaded.toFloat() / totalSize).coerceIn(0f, 1f)
                                                )
                                            ) {
                                                cancelled.set(true)
                                            }
                                        }
                                    }
                                    output.flush()
                                }
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        cancelled.set(true)
                    }
                }
            }
        }

        val allDone = !cancelled.get() && tasks.all {
            it.file.exists() && it.file.length() == it.end - it.start + 1
        }
        if (!allDone) {
            onDownloadFinished(false)
            return
        }

        try {
            FileOutputStream(file, false).use { output ->
                tasks.forEach { chunk ->
                    chunk.file.inputStream().use { it.copyTo(output) }
                }
            }
            tasks.forEach { it.file.delete() }
            onProgressUpdate(1f)
            onDownloadFinished(true)
        } catch (e: Exception) {
            e.printStackTrace()
            onDownloadFinished(false)
        }
    }

    /**
     * 单线程下载，若目标文件已有内容则从断点继续（服务器支持 Range 时）。
     */
    private suspend fun downloadSingleThread(
        url: String,
        file: File,
        totalSize: Long,
        onProgressUpdate: suspend (Float) -> Boolean,
        referer: String,
        userAgent: String
    ): Boolean {
        val existing = if (file.exists()) file.length() else 0L
        if (totalSize > 0 && existing >= totalSize) return true
        var success = false
        try {
            downloadClient.prepareGet(url) {
                header("User-Agent", userAgent)
                header("Referer", referer)
                header("Origin", "https://www.bilibili.com")
                if (existing > 0) header(HttpHeaders.Range, "bytes=$existing-")
            }.execute { response ->
                if (response.status.value !in 200..299) {
                    success = false
                } else {
                    val append = response.status.value == 206 && existing > 0
                    if (!append) {
                        file.parentFile?.mkdirs()
                        file.delete()
                        file.createNewFile()
                    }
                    val channel = response.body<ByteReadChannel>()
                    FileOutputStream(file, append).use { output ->
                        var written = if (append) existing else 0L
                        val denominator =
                            if (totalSize > 0) totalSize else (response.contentLength() ?: 0L)
                        while (!channel.isClosedForRead) {
                            val packet = channel.readRemaining(256 * 1024)
                            if (packet.isEmpty) continue
                            val bytes = packet.readBytes()
                            output.write(bytes)
                            written += bytes.size
                            if (denominator > 0 && !onProgressUpdate(
                                    (written.toFloat() / denominator).coerceIn(0f, 1f)
                                )
                            ) break
                        }
                        output.flush()
                        success = denominator <= 0 || written >= denominator
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return success
    }

    suspend inline fun <reified T> postWithAppSign(
        host: String,
        form: Map<String, String>,
        appKey: String = APP_KEY,
        appSec: String = APP_SEC,
    ): NetworkResponse<T> {
        val signedParams = appSign(form.toMutableMap(), appKey, appSec)
        return post(url = host, form = signedParams)


        /*val temp = form.toMutableMap()//.toSortedMap(compareBy { it.first() })
        temp += Pair("appkey", appKey)
        val final = temp.toSortedMap(compareBy { it.first() }).toMutableMap()
        val sign = EncryptUtils.md5(
            "${
                final.entries.sortedBy { it.key }.joinToString(
                    separator = "&",
                    transform = { "${it.key}=${it.value}" })
            }$appSec"
        )
        final += Pair("sign", sign)
        final.logd("final params")
        return post(url = host, form = final)*/
    }

    fun appSign(
        params: MutableMap<String, String>,
        appKey: String = APP_KEY,
        appsec: String = APP_SEC
    ): Map<String, String> {
        // 为请求参数进行 APP 签名
        params["appkey"] = appKey
        // 按照 key 重排参数
        val sortedParams: Map<String?, String?> = TreeMap(params)
        // 序列化参数
        val queryBuilder = StringBuilder()
        for (pair in sortedParams) {
            if (queryBuilder.isNotEmpty()) {
                queryBuilder.append('&')
            }
            queryBuilder
                .append(URLEncoder.encode(pair.key, "utf-8"))
                .append('=')
                .append(URLEncoder.encode(pair.value, "utf-8"))
        }
        val sign = EncryptUtils.md5(queryBuilder.append(appsec).toString())
        params["sign"] = sign
        return params
    }

    suspend fun getCookie(name: String): String? {
        return client.cookies(BASE_URL).find { it.name == name }?.value
    }

    suspend fun getCookies(): Map<String, String> {
        return client.cookies(BASE_URL).associate {
            Pair(first = it.name, second = it.value)
        }
    }

    suspend fun getImageBitmap(url: String): ImageBitmap? {
        val bytes = getBytes(url) ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()
    }
}

private data class DownloadChunk(
    val index: Int,
    val start: Long,
    val end: Long,
    val file: File
)
