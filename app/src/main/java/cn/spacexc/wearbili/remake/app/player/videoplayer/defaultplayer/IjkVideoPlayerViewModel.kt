package cn.spacexc.wearbili.remake.app.player.videoplayer.defaultplayer

import android.annotation.SuppressLint
import android.app.Application
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateMap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bilibili.community.service.dm.v1.CommandDm
import bilibili.community.service.dm.v1.DmSegMobileReply
import cn.spacexc.bilibilisdk.sdk.bangumi.info.BANGUMI_ID_TYPE_CID
import cn.spacexc.bilibilisdk.sdk.bangumi.info.BangumiInfo
import cn.spacexc.bilibilisdk.sdk.video.action.VideoAction
import cn.spacexc.bilibilisdk.sdk.video.info.VideoInfo
import cn.spacexc.bilibilisdk.sdk.video.info.remote.subtitle.Subtitle
import cn.spacexc.bilibilisdk.sdk.video.info.remote.subtitle.SubtitleFile
import cn.spacexc.bilibilisdk.utils.UserUtils
import cn.spacexc.wearbili.common.domain.log.TAG
import cn.spacexc.wearbili.common.domain.log.logd
import cn.spacexc.wearbili.remake.app.cache.domain.database.VideoCacheFileInfo
import cn.spacexc.wearbili.remake.app.cache.domain.database.VideoCacheRepository
import cn.spacexc.wearbili.remake.app.player.videoplayer.danmaku.DanmakuGetter
import cn.spacexc.wearbili.remake.app.player.videoplayer.danmaku.compose.data.DanmakuSegment
import cn.spacexc.wearbili.remake.app.settings.SettingsManager
import cn.spacexc.wearbili.remake.app.video.info.ui.VIDEO_TYPE_BVID
import cn.spacexc.wearbili.remake.common.ToastUtils
import cn.spacexc.wearbili.remake.common.networking.CookiesManager
import cn.spacexc.wearbili.remake.common.networking.KtorNetworkUtils
import cn.spacexc.wearbili.remake.proto.settings.VideoDecoder
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import tv.danmaku.ijk.media.player.IMediaPlayer
import tv.danmaku.ijk.media.player.IjkMediaPlayer
import java.io.File
import javax.inject.Inject


/*@UnstableApi*/
/**
 * Created by XC-Qan on 2023/6/28.
 * I'm very cute so please be nice to my code!
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 * 给！爷！写！注！释！
 */

@HiltViewModel
@SuppressLint("UnsafeOptInUsageError")
class IjkVideoPlayerViewModel @Inject constructor(
    private val application: Application,
    val repository: VideoCacheRepository,
    private val networkUtils: KtorNetworkUtils,
    private val danmakuGetter: DanmakuGetter,
    private val cookiesManager: CookiesManager
) : ViewModel() {
    var currentVideoCid: Long = 0L

    var httpPlayer: IjkMediaPlayer = IjkMediaPlayer().apply {
        setLogEnabled(true)
        IjkMediaPlayer.native_setLogLevel(IjkMediaPlayer.IJK_LOG_VERBOSE)
        setOption(
            IjkMediaPlayer.OPT_CATEGORY_FORMAT,
            "user_agent",
            "Mozilla/5.0 BiliDroid/*.*.* (bbcallen@gmail.com)"
        ) //我服了这个user_agent要全小写下划线，谁家header这么写
        //ffmpeg 通过 headers 选项接收自定义请求头，Referer 必须完整合法，否则 CDN 直接 403
        setOption(
            IjkMediaPlayer.OPT_CATEGORY_FORMAT,
            "headers",
            "Referer: https://www.bilibili.com/\r\nOrigin: https://www.bilibili.com\r\n"
        )
        setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_loop_filter", 48L)  //关闭环路过滤，减轻解码压力
        setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "analyzemaxduration", 100L)  //最大播放探测时间
        setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "analyzeduration", 1L)  //播放探测时间
        setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "enable-accurate-seek", 1)  //精确seek

        if (SettingsManager.getConfiguration().videoDecoder == VideoDecoder.Hardware) {
            setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec", 1)
            setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-auto-rotate", 1)
            setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-handle-resolution-change", 1)
        }

        if (SettingsManager.getConfiguration().isVideoLowPerformance) {
            setOption(
                IjkMediaPlayer.OPT_CATEGORY_PLAYER,
                "framedrop",
                5
            )  //跳帧处理,放CPU处理较慢时，进行跳帧处理，保证播放流程，画面和声音同步
            setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "max-fps", 24)  //最大fps
        }
    }


    var cachePlayer: IjkMediaPlayer = IjkMediaPlayer().apply {
        setLogEnabled(true)
        IjkMediaPlayer.native_setLogLevel(IjkMediaPlayer.IJK_LOG_INFO)
    }    //先别删哦

    var currentStat by mutableStateOf(PlayerStats.Loading)
    var loadingMessage by mutableStateOf("")
    var isVideoControllerVisible by mutableStateOf(false)

    var isReady by mutableStateOf(false)

    /** 当前画面输出目标，切换分P时 setDataSource 会重置播放器，需要重新附着 */
    private var attachedSurface: Surface? = null
    private var attachedHolder: SurfaceHolder? = null

    /** 播放请求用的 Cookie（游客 buvid / 登录凭证），部分 CDN 节点会做校验 */
    private var playbackCookie: String = ""
    private var hasRetriedWithHttp = false

    /** 当前视频的全部可用线路（主地址 + backup_url，按 CDN 优先级排序） */
    private var candidateUrls: List<String> = emptyList()
    private var candidateIndex = 0

    fun attachSurface(surface: Surface) {
        attachedSurface = surface
        httpPlayer.setSurface(surface)
        cachePlayer.setSurface(surface)
    }

    fun attachDisplay(holder: SurfaceHolder) {
        attachedHolder = holder
        httpPlayer.setDisplay(holder)
        cachePlayer.setDisplay(holder)
    }

    /** 当前正在生效的播放器：本地缓存走 cachePlayer，在线视频走 httpPlayer */
    private fun activePlayer(): IjkMediaPlayer = if (cacheVideoInfo != null) cachePlayer else httpPlayer

    private fun shouldAutoPlay(): Boolean =
        runCatching { SettingsManager.getConfiguration().autoPlay }.getOrDefault(false)

    /** 点击播放键：真正开始播放（进入页面时默认停在这里） */
    fun play() {
        val player = activePlayer()
        if (!player.isPlaying) {
            if (player.currentPosition >= player.duration && player.duration > 0) {
                player.seekTo(0L)
            }
            player.start()
        }
        isPaused = false
        currentStat = PlayerStats.Playing
    }

    fun pause() {
        val player = activePlayer()
        if (player.isPlaying) {
            player.pause()
        }
        isPaused = true
        currentStat = PlayerStats.Paused
    }

    fun togglePlayPause() {
        if (activePlayer().isPlaying) pause() else play()
    }

    var videoInfo: cn.spacexc.bilibilisdk.sdk.video.info.remote.info.web.WebVideoInfo? by mutableStateOf(
        null
    )
    var cacheVideoInfo: VideoCacheFileInfo? by mutableStateOf(
        null
    )

    private var videoHistoryPlayProgress = 0L //历史播放进度

    var videoPlayerAspectRatio by mutableFloatStateOf(16f / 9f)

    val currentPlayProgress = flow {
        while (true) {
            if (cacheVideoInfo != null) {
                emit(cachePlayer.currentPosition)
            } else {
                emit(httpPlayer.currentPosition)
            }
            delay(500)
        }
    }
    var videoDuration by mutableLongStateOf(0L)

    var subtitleList = mutableStateMapOf<String, SubtitleConfig>()

    var currentSubtitleLanguage: String? by mutableStateOf(subtitleList.entries.firstOrNull { !it.value.isAIGenerated }?.key)
    var currentSubtitleText = flow {
        var index = 0
        while (true) {
            //emit("index: $index")
            index++
            val nextSubtitle =
                if (currentSubtitleLanguage != null) {
                    //println("currentLanguage: $currentSubtitleLanguage")
                    //println("currentSubtitleContent: ${subtitleList[subtitleList.keys.lastOrNull()]?.currentSubtitle?.content}")
                    subtitleList[currentSubtitleLanguage]?.currentSubtitle?.content
                } else null
            emit(nextSubtitle)
            delay(5)
        }
    }

    var secondarySubtitleLanguage: String? by mutableStateOf(/*subtitleList.entries.lastOrNull() { !it.value.isAIGenerated }?.key*/
        null
    )
    var secondarySubtitleText = flow {
        var index = 0
        while (true) {
            //emit("index: $index")
            index++
            val nextSubtitle =
                if (secondarySubtitleLanguage != null) {
                    //println("currentLanguage: $currentSubtitleLanguage")
                    //println("currentSubtitleContent: ${subtitleList[subtitleList.keys.lastOrNull()]?.currentSubtitle?.content}")
                    subtitleList[secondarySubtitleLanguage]?.currentSubtitle?.content
                } else null
            emit(nextSubtitle)
            delay(5)
        }
    }

    //var danmakuInputStream = MutableStateFlow<InputStream?>(null)
    var danmakuList by mutableStateOf(listOf<DanmakuSegment>())
    var imageDanmakus by mutableStateOf(mapOf<List<String>, ImageBitmap>())
    private val imageDanmakusLock = Mutex()
    var commandDanmakus by mutableStateOf(listOf<CommandDm>())
    private val danmakuListLock = Mutex()

    var onlineCount by mutableStateOf("-")

    /**
     * A: 权重（时长）
     * B: 显示内容
     * C: 开始时间点
     */
    var videoChapters by mutableStateOf(listOf<Triple<Int, String, Int>>())

    var videoCastUrl = ""

    var isPaused = false

    /** 本次加载完成后是否直接开始播放（详情页内点播 / 用户主动点播放键） */
    private var startWhenPrepared = false

    init {
        httpPlayer.apply {
            setOnPreparedListener {
                //last_play_time 单位是秒，seekTo 需要毫秒
                val startPosition = if (videoHistoryPlayProgress > 0) videoHistoryPlayProgress * 1000 else 0L
                if (startPosition > 0) {
                    it.seekTo(startPosition)
                }
                startContinuouslyUpdatingSubtitle()
                videoPlayerAspectRatio = it.videoWidth.toFloat() / it.videoHeight.toFloat()
                //httpPlayer.videoSize.width.toFloat() / httpPlayer.videoSize.height.toFloat()
                videoDuration = it.duration
                //if (!isReady) {
                viewModelScope.launch {
                    loadInitDanmaku(cid = currentVideoCid)
                    appendDanmaku(cid = currentVideoCid, videoDuration)
                }
                //}
                isReady = true
                val startNow = startWhenPrepared || shouldAutoPlay()
                startWhenPrepared = false
                if (startNow) {
                    it.start()
                    isPaused = false
                    currentStat = PlayerStats.Playing
                } else {
                    // 默认进入播放器不自动播放：停在首帧，等用户点播放键
                    isPaused = true
                    currentStat = PlayerStats.Paused
                    // 未 start 时部分机型不渲染画面，seek 一次让解码器先解出一帧当海报
                    it.seekTo(if (startPosition > 0) startPosition else 1L)
                }
                startContinuouslyUploadingPlayingProgress()
            }
            setOnCompletionListener {
                currentStat = PlayerStats.Finished
            }
            setOnInfoListener { player, what, _ ->
                when (what) {
                    IMediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                        // 暂停状态下的 seek 也会回调 buffering，不要因此打断暂停界面
                        if (!isPaused) currentStat = PlayerStats.Buffering
                    }

                    IMediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                        currentStat = if (isPaused || !player.isPlaying) PlayerStats.Paused
                        else PlayerStats.Playing
                    }
                }
                false
            }
            setOnErrorListener { _, what, extra ->
                Log.e(TAG, "IJK播放错误: what=$what extra=$extra url=$videoCastUrl")
                //还有备用线路就先换一条，PCDN 节点在手表上经常整条不可用
                if (candidateIndex < candidateUrls.size) {
                    appendLoadMessage("线路异常，切换备用线路...")
                    viewModelScope.launch { playNextCandidate() }
                    return@setOnErrorListener true
                }
                //CDN 偶尔只给 http 地址，https 协商失败时换协议再试一次
                if (!hasRetriedWithHttp && videoCastUrl.startsWith("https://")) {
                    hasRetriedWithHttp = true
                    val fallback = "http://" + videoCastUrl.removePrefix("https://")
                    Log.w(TAG, "https 播放失败，改用 http 重试: $fallback")
                    appendLoadMessage("https 失败，尝试 http...")
                    viewModelScope.launch { startHttpPlayback(fallback) }
                    return@setOnErrorListener true
                }
                appendLoadMessage("播放失败(what=$what, extra=$extra)")
                ToastUtils.showText("视频播放失败，请重试")
                currentStat = PlayerStats.Buffering
                true
            }
            setOnVideoSizeChangedListener { _, width, height, _, _ ->
                Log.d(TAG, "视频尺寸: ${width}x$height")
                if (width > 0 && height > 0) {
                    videoPlayerAspectRatio = width.toFloat() / height.toFloat()
                }
            }

        }
        cachePlayer.apply {
            setOnPreparedListener {
                startContinuouslyUpdatingSubtitle()
                videoPlayerAspectRatio = it.videoWidth.toFloat() / it.videoHeight.toFloat()
                //httpPlayer.videoSize.width.toFloat() / httpPlayer.videoSize.height.toFloat()
                videoDuration = cachePlayer.duration
                isReady = true
                val startNow = startWhenPrepared || shouldAutoPlay()
                startWhenPrepared = false
                if (startNow) {
                    it.start()
                    isPaused = false
                    currentStat = PlayerStats.Playing
                } else {
                    isPaused = true
                    currentStat = PlayerStats.Paused
                    it.seekTo(1L)
                }
                //startContinuouslyUpdatingSubtitle()
            }
            setOnCompletionListener {
                currentStat = PlayerStats.Finished
            }
            setOnInfoListener { player, what, extra ->
                when (what) {
                    IMediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                        if (!isPaused) currentStat = PlayerStats.Buffering
                    }

                    IMediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                        currentStat = if (isPaused || !player.isPlaying) PlayerStats.Paused
                        else PlayerStats.Playing
                    }
                }
                false
            }
        }
    }

    fun playVideoFromId(
        videoIdType: String,
        videoId: String,
        videoCid: Long,
        isBangumi: Boolean = false,
        /** 用户在详情页点了播放时传 true：加载完成后直接开始播放，而不是停在首帧 */
        startImmediately: Boolean = false
    ) {
        if (videoCid == currentVideoCid && isReady) {
            if (startImmediately) play()
            return
        }
        isReady = false
        startWhenPrepared = startImmediately
        appendLoadMessage("初始化播放器...")
        currentVideoCid = videoCid
        if (isBangumi) {
            viewModelScope.launch {
                getVideoInfo(videoIdType, videoId)
                //loadInitDanmaku(cid = videoCid)
                appendLoadMessage("加载视频url...")
            }
            viewModelScope.launch {
                val urlResponse =
                    BangumiInfo.getBangumiPlaybackUrl(BANGUMI_ID_TYPE_CID, videoCid)
                val urlData = urlResponse.data?.result
                if (urlData == null) {
                    appendLoadMessage(
                        "出错！${urlResponse.code}: ${urlResponse.message}",
                        needLineWrapping = false
                    )
                    return@launch
                }
                val candidates = urlData.durl
                    .flatMap { durl -> listOf(durl.url) + durl.backup_url }
                    .filter { it.isNotBlank() }
                    .map { toHttps(it) }
                    .distinct()
                    .sortedBy { cdnPriority(it) }
                appendLoadMessage("成功!", needLineWrapping = false)
                playbackCookie = currentCookieHeader()
                startPlayback(candidates)
            }
        } else {
            appendLoadMessage("加载视频url...")
            viewModelScope.launch {
                val candidates = resolvePlaybackUrls(videoIdType, videoId, videoCid)
                if (candidates.isEmpty()) {
                    appendLoadMessage("获取播放地址失败", needLineWrapping = false)
                    return@launch
                }
                appendLoadMessage("成功!", needLineWrapping = false)
                playbackCookie = currentCookieHeader()
                startPlayback(candidates)
            }
            viewModelScope.launch {
                getVideoInfo(videoIdType, videoId)
                loadSubtitleAndVideoChapters()
                startContinuouslyUpdatingSubtitle()
            }
        }

        startContinuouslyUploadingPlayingProgress()

    }

    /** B 站 CDN 只认 bilibili 域名的 Referer，缺了会返回 403 */
    private val playbackHeaders = mapOf(
        "Referer" to "https://www.bilibili.com/",
        "Origin" to "https://www.bilibili.com",
        "User-Agent" to "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    )

    /**
     * 取播放地址：优先 WBI 签名接口，失败回退旧接口
     *
     * 返回主地址 + backup_url 组成候选线路：B 站下发的地址里混着 PCDN/边缘节点，
     * 在手表这类移动网络上很容易 403 或超时，必须能换线路重试。
     */
    private suspend fun resolvePlaybackUrls(
        videoIdType: String,
        videoId: String,
        videoCid: Long
    ): List<String> {
        var response = VideoInfo.getVideoPlaybackUrlWbi(videoIdType, videoId, videoCid)
        var data = response.data?.data
        if (response.code != 0 || data?.durl.isNullOrEmpty()) {
            Log.w(TAG, "签名接口无地址(code=${response.code})，回退旧接口")
            response = VideoInfo.getLowResolutionVideoPlaybackUrl(videoIdType, videoId, videoCid)
            data = response.data?.data
        }
        if (data == null || data.durl.isEmpty()) {
            appendLoadMessage(
                "出错！${response.code}: ${response.message}",
                needLineWrapping = false
            )
            return emptyList()
        }
        videoHistoryPlayProgress = data.last_play_time
        val urls = data.durl.flatMap { durl ->
            listOf(durl.url) + ((durl.backup_url as? List<*>)?.filterIsInstance<String>() ?: emptyList())
        }.filter { it.isNotBlank() }
            .map { toHttps(it) }
            .distinct()
            .sortedBy { cdnPriority(it) }
        Log.d(TAG, "播放地址(qn=${data.quality})共${urls.size}条线路: $urls")
        return urls
    }

    private fun toHttps(url: String): String =
        if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url

    /** 主流 CDN(upos-) 优先，PCDN/边缘节点最后 */
    private fun cdnPriority(url: String): Int {
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        return when {
            host.contains("mcdn") || host.contains("pcdn") || host.contains("szbdyd") ||
                    host.contains("mountaintoys") || host.startsWith("edge.") -> 5
            host.startsWith("upos-") -> 1
            else -> 2
        }
    }

    private suspend fun currentCookieHeader(): String =
        runCatching { cookiesManager.exportCookieString() }.getOrNull().orEmpty()

    private fun startPlayback(urls: List<String>) {
        if (urls.isEmpty()) {
            appendLoadMessage("没有可用的播放地址", needLineWrapping = false)
            return
        }
        candidateUrls = urls
        candidateIndex = 0
        hasRetriedWithHttp = false
        playNextCandidate()
    }

    private fun playNextCandidate() {
        if (candidateIndex >= candidateUrls.size) return
        val url = candidateUrls[candidateIndex]
        candidateIndex++
        videoCastUrl = url
        Log.d(TAG, "尝试线路 $candidateIndex/${candidateUrls.size}: $url")
        startHttpPlayback(url)
    }

    /** 只有 B 站自有媒体域才带 Cookie，避免把登录态交给第三方 PCDN */
    private fun headersFor(url: String): Map<String, String> {
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        val isBilibili = host.endsWith("bilibili.com") ||
                host.endsWith("bilivideo.com") || host.endsWith("bilivideo.cn")
        return if (isBilibili && playbackCookie.isNotBlank()) {
            playbackHeaders + ("Cookie" to playbackCookie)
        } else playbackHeaders
    }

    private fun startHttpPlayback(videoUrl: String) {
        try {
            httpPlayer.setDataSource(videoUrl, headersFor(videoUrl))
            //setDataSource 内部会 reset，重新挂上画面输出，否则切分P后有声音没画面
            attachedSurface?.takeIf { it.isValid }?.let { httpPlayer.setSurface(it) }
            attachedHolder?.let { httpPlayer.setDisplay(it) }
            httpPlayer.prepareAsync()
            currentStat = PlayerStats.Buffering
        } catch (e: Exception) {
            e.printStackTrace()
            appendLoadMessage("播放器初始化失败: ${e.message}")
        }
    }

    fun playVideoFromLocalFile(
        videoCid: Long
    ) {
        currentVideoCid = videoCid
        viewModelScope.launch {
            cacheVideoInfo = repository.getTaskInfoByVideoCid(videoCid)
            if (cacheVideoInfo == null) {
                appendLoadMessage("好像没有这个缓存耶...")
                return@launch
            }

            val downloadPath = File(application.filesDir, "videoCaches/$videoCid")

            //region load subtitle
            val subtitleFiles = cacheVideoInfo!!.downloadedSubtitleFileNames.map {
                it.key to Gson().fromJson(
                    String(
                        File(
                            downloadPath,
                            it.value
                        ).readBytes()
                    ), SubtitleFile::class.java
                )
            }.map {
                it.first to SubtitleConfig(
                    subtitleList = it.second.body,
                    subtitleLanguageCode = it.first,
                    subtitleLanguage = it.first,
                    isAIGenerated = it.first.startsWith("ai-")  //感觉有点简单粗暴...
                )
            }
            subtitleList = subtitleFiles.toMutableStateMap()
            //endregion

            //region load danmaku
            val segments = (cacheVideoInfo!!.videoDurationMillis / (6 * 60 * 1000)).toInt() + 1
            Log.d(TAG, "playVideoFromLocalFile: 将加载${segments}段弹幕！")
            danmakuList = buildList {
                (1..segments).forEach { index ->
                    val danmakuFile = File(downloadPath, "$videoCid.danmaku.seg$index")
                    try {
                        val danmakuReply = DmSegMobileReply.parseFrom(danmakuFile.readBytes())
                        danmakuReply.elemsList/*?.filter {danmakus -> danmakus.weight > 4 }*/?.let { danmakuList ->
                            add(DanmakuSegment(index, danmakuList))
                        }
                        val advanceDanmaku = danmakuReply.elemsList.filter { it.mode == 7 }
                        println(advanceDanmaku)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
            Log.d(TAG, "playVideoFromLocalFile: 加载了${danmakuList.size}段弹幕！")
            //endregion

            //region load video
            val videoFile = File(downloadPath, "$videoCid.video.mp4")
            cachePlayer.dataSource = videoFile.absolutePath


            cachePlayer.prepareAsync()
            //isVideoControllerVisible = true
            //endregion

        }
    }

    private suspend fun loadSubtitleAndVideoChapters() {
        val response = VideoInfo.getVideoPlayerInfo(
            cn.spacexc.wearbili.remake.app.video.info.ui.VIDEO_TYPE_AID,
            videoInfo?.data?.aid?.toString() ?: "",
            videoInfo?.data?.cid ?: 0
        ).data?.data
        val urls = response?.subtitle?.subtitles
        urls.logd("subtitles0")
        urls?.let {
            initSubtitle(urls)
            //subtitleList.logd("subtitles")
        }
        val chapters = response?.view_points?.map {
            Triple(it.to - it.from, it.content, it.from)
        } ?: emptyList()
        videoChapters = chapters
    }

    private suspend fun initSubtitle(urls: List<cn.spacexc.bilibilisdk.sdk.video.info.remote.playerinfo.Subtitle>) {
        appendLoadMessage("加载字幕...")
        val tasks = urls.map { subtitle ->
            viewModelScope.async {
                appendLoadMessage("加载\"${subtitle.lan}\"字幕...")
                val response = VideoInfo.getSubtitle("https:${subtitle.subtitle_url}")
                response.data?.body?.let { subtitles ->
                    val temp = subtitleList
                    temp[subtitle.lan] = SubtitleConfig(
                        subtitleList = subtitles,
                        subtitleLanguageCode = subtitle.lan,
                        subtitleLanguage = subtitle.lan_doc,
                        isAIGenerated = subtitle.lan_doc.startsWith("ai-")  //感觉有点简单粗暴...
                    )
                    subtitleList = temp
                    appendLoadMessage("加载\"${subtitle.lan}\"字幕成功!")
                }
            }
        }
        tasks.awaitAll()
        appendLoadMessage("字幕加载完成")
    }

    private suspend fun getVideoInfo(
        videoIdType: String,
        videoId: String
    ) {
        appendLoadMessage("获取视频信息...")
        val response =
            VideoInfo.getVideoInfoByIdWeb(videoIdType, videoId)//.logd("subtitleResponse")!!
        print("Obtained Video Info")
        if (response.code != 0 || response.data == null || response.data?.data == null) return
        videoInfo = response.data
        //delay(1000L)
        appendLoadMessage("获取成功", needLineWrapping = false)
        viewModelScope.launch {
            getOnlineCount()
        }
    }

    private suspend fun updateSubtitle() {
        val tasks = subtitleList.entries.map { entry ->
            viewModelScope.async {
                val currentPosition = currentPlayProgress.first()
                val config = entry.value
                if (config.currentSubtitle != null) {
                    if (currentPosition !in (config.currentSubtitle.from * 1000).toLong()..(config.currentSubtitle.to * 1000).toLong()) {
                        if (config.currentSubtitleIndex + 1 < config.subtitleList.size) {
                            val nextSubtitle = config.subtitleList[config.currentSubtitleIndex + 1]
                            if (currentPosition in (nextSubtitle.from * 1000).toLong()..(nextSubtitle.to * 1000).toLong()) {
                                subtitleList[entry.key] = subtitleList[entry.key]!!.copy(
                                    currentSubtitle = nextSubtitle,
                                    currentSubtitleIndex = config.currentSubtitleIndex + 1
                                )
                            } else {
                                val currentSubtitle =
                                    config.subtitleList.indexOfFirst { currentPosition in (it.from * 1000).toLong()..(it.to * 1000).toLong() }
                                if (currentSubtitle != -1) {
                                    subtitleList[entry.key] = subtitleList[entry.key]!!.copy(
                                        currentSubtitle = config.subtitleList[currentSubtitle],
                                        currentSubtitleIndex = currentSubtitle
                                    )
                                } else {
                                    subtitleList[entry.key] =
                                        subtitleList[entry.key]!!.copy(currentSubtitle = null)
                                }
                            }
                        } else {
                            subtitleList[entry.key] =
                                subtitleList[entry.key]!!.copy(currentSubtitle = null)
                        }
                    }
                } else {
                    val currentSubtitle =
                        config.subtitleList.indexOfFirst { currentPosition in (it.from * 1000).toLong()..(it.to * 1000).toLong() }
                    if (currentSubtitle != -1) {
                        subtitleList[entry.key] = subtitleList[entry.key]!!.copy(
                            currentSubtitle = config.subtitleList[currentSubtitle],
                            currentSubtitleIndex = currentSubtitle
                        )
                    } else {
                        subtitleList[entry.key] =
                            subtitleList[entry.key]!!.copy(currentSubtitle = null)
                    }
                }
            }
        }
        tasks.awaitAll()
        //println("subtitleUpdated: ${subtitleList.map { "${it.key}: ${it.value.currentSubtitle}" }}")
    }

    private suspend fun loadInitDanmaku(cid: Long) {
        appendLoadMessage("加载弹幕内容...")
        try {
            listOf(
                viewModelScope.async {
                    val danmaku = danmakuGetter.getDanmaku(cid, 1)
                    danmakuList = listOf(
                        DanmakuSegment(
                            1,
                            danmakuList = danmaku.elemsList/*.filter { it.weight > 4 }*/
                        )
                    )
                    val advanceDanmaku = danmaku.elemsList.filter { it.mode == 7 }
                },
                viewModelScope.async {
                    val specialDanmakus = danmakuGetter.getSpecialDanmakus(cid)
                    commandDanmakus = specialDanmakus.commandDmsList
                    val imageDanmakusTask = specialDanmakus.expressionsList.map { expressions ->
                        viewModelScope.async {
                            expressions.dataList.map { expression ->
                                val tempMap = HashMap<List<String>, ImageBitmap>()
                                viewModelScope.async {
                                    val imageBitmap = networkUtils.getImageBitmap(
                                        expression.url.replace(
                                            "http://",
                                            "https://"
                                        )
                                    )
                                    if (imageBitmap != null) {
                                        imageDanmakusLock.lock()
                                        try {
                                            tempMap[expression.keywordList.map { "[$it]" }] =
                                                imageBitmap
                                            imageDanmakus = tempMap
                                        } finally {
                                            imageDanmakusLock.unlock()
                                        }
                                    }
                                }
                            }.awaitAll()    //单个expression的任务（还是没搞懂什么意思，不过api就是这么返回的，我也没办法（
                        }
                    }
                    imageDanmakusTask.awaitAll()    //几个expressions的任务（说真的我没搞懂）
                }
            ).awaitAll()    //普通弹幕和特殊弹幕两个任务
        } catch (e: Exception) {
            e.printStackTrace()
            appendLoadMessage("加载弹幕内容失败! $e")
        }
    }

    private suspend fun appendDanmaku(
        cid: Long,
        videoDuration: Long
    ) {
        val segments = (videoDuration / (6 * 60 * 1000)).toInt() + 1
        Log.d(TAG, "appendDanmaku: 加载弹幕！共${segments}段")
        val tasks = (2..segments).map { index ->
            viewModelScope.async {
                try {
                    val danmaku = danmakuGetter.getDanmaku(cid, index)
                    danmakuListLock.lock()
                    try {
                        val temp = danmakuList.toMutableList()
                        temp.add(
                            DanmakuSegment(
                                index,
                                danmakuList = danmaku.elemsList.filter { it.weight > 4 })
                        )
                        danmakuList = temp
                    } finally {
                        danmakuListLock.unlock()
                    }
                    Log.d(TAG, "appendDanmaku: 第${index}段弹幕加载成功")
                } catch (e: Exception) {
                    e.printStackTrace()
                    ToastUtils.showText("第${index}段弹幕加载失败！")
                }
            }
        }
        tasks.awaitAll()
        Log.d(
            TAG,
            "appendDanmaku: 弹幕加载完成！共${danmakuList.flatMap { it.danmakuList }.size}条弹幕！"
        )
    }

    private fun startContinuouslyUpdatingSubtitle() {
        Log.d(TAG, "startContinuouslyUpdatingSubtitle")
        currentSubtitleLanguage = subtitleList.entries.firstOrNull { !it.value.isAIGenerated }?.key
        viewModelScope.launch {
            while (currentPlayProgress.first() >= 0) {
                updateSubtitle()
                delay(5)
            }
        }
    }

    private fun startContinuouslyUploadingPlayingProgress() {
        viewModelScope.launch {
            if (UserUtils.isUserLoggedIn() && UserUtils.csrf() != null) {
                videoInfo?.let {
                    while (true) {
                        val position = httpPlayer.currentPosition.div(1000).toInt()
                        // 还没开始播放时不要上传 0 进度，否则会把用户的历史进度清空
                        if (position > 0 || httpPlayer.isPlaying) {
                            VideoAction.updateHistory(
                                aid = it.data.aid,
                                cid = it.data.cid,
                                progress = position
                            )
                        }
                        delay(2000)
                    }
                }
            }
        }
    }

    private suspend fun getOnlineCount() {
        videoInfo?.let {
            appendLoadMessage("获取在线观看人数...")
            val response = VideoInfo.getOnlineCount(VIDEO_TYPE_BVID, it.data.bvid, it.data.cid)
            onlineCount = response.data?.data?.total ?: "-"
            appendLoadMessage(
                if (onlineCount != "-") "成功!" else "失败!",
                needLineWrapping = false
            )
        }

    }

    private fun appendLoadMessage(message: String, needLineWrapping: Boolean = true) {
        loadingMessage += if (needLineWrapping) "\n$message" else message
        Log.d(TAG, "appendLoadMessage: $message")
    }

    override fun onCleared() {
        super.onCleared()
        httpPlayer.release()
        cachePlayer.release()
    }
}

data class SubtitleConfig(
    val currentSubtitleIndex: Int = 0,
    val currentSubtitle: Subtitle? = null,
    val subtitleList: List<Subtitle>,
    val subtitleLanguageCode: String,
    val subtitleLanguage: String,
    val isAIGenerated: Boolean
)

enum class PlayerStats {
    Loading,
    Playing,
    Buffering,
    Paused,
    Finished
}