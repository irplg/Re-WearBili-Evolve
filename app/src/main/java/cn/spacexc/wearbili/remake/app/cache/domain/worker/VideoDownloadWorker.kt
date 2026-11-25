package cn.spacexc.wearbili.remake.app.cache.domain.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import cn.spacexc.bilibilisdk.sdk.bangumi.info.BANGUMI_ID_TYPE_CID
import cn.spacexc.bilibilisdk.sdk.bangumi.info.BangumiInfo
import cn.spacexc.bilibilisdk.sdk.video.info.VideoInfo
import cn.spacexc.bilibilisdk.sdk.video.info.remote.playurl.Audio
import cn.spacexc.bilibilisdk.sdk.video.info.remote.playurl.Dash
import cn.spacexc.bilibilisdk.sdk.video.info.remote.playurl.Video
import cn.spacexc.wearbili.common.formatBytes
import cn.spacexc.wearbili.remake.app.cache.domain.database.STATE_COMPLETED
import cn.spacexc.wearbili.remake.app.cache.domain.database.STATE_DOWNLOADING
import cn.spacexc.wearbili.remake.app.cache.domain.database.STATE_FAILED
import cn.spacexc.wearbili.remake.app.cache.domain.database.STATE_FETCHING
import cn.spacexc.wearbili.remake.app.cache.domain.database.VideoCacheRepository
import cn.spacexc.wearbili.remake.app.player.videoplayer.danmaku.DanmakuGetter
import cn.spacexc.wearbili.remake.app.video.info.ui.VIDEO_TYPE_BVID
import cn.spacexc.wearbili.remake.app.settings.SettingsManager
import cn.spacexc.wearbili.remake.common.networking.KtorNetworkUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.io.File

@HiltWorker
class VideoDownloadWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted private val params: WorkerParameters,
    private var ktorNetworkUtils: KtorNetworkUtils,
    private var repository: VideoCacheRepository,
    private var danmakuGetter: DanmakuGetter
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        runCatching {
            if (repository.getAllUncompletedTasks().first().size > 2) {
                delay(1000)
            }

            //region 准备工作
            val isBangumi = params.inputData.getBoolean("isBangumi", false)
            val cid = params.inputData.getLong("videoCid", 0L)
            val quality = params.inputData.getInt("qn", 32)
            val bvid = params.inputData.getString("videoBvid") ?: return Result.failure()
            val coverUrl = params.inputData.getString("videoCover") ?: return Result.failure()
            val cachePath = File(appContext.filesDir, "/videoCaches")
            val downloadPath = File(cachePath, "/$cid")
            // 不能删除已有目录：里面可能有未下完的 .part 分块，删了就丢了断点
            if (!downloadPath.exists()) {
                downloadPath.mkdirs()
            }
            //endregion

            repository.getTaskInfoByVideoCid(cid)?.let {
                repository.updateExistingTasks(it.copy(state = STATE_FETCHING))
            }

            //region 获取播放地址：优先 DASH（音视频分离），失败再退回 html5 合流 mp4
            var duration: Long = 0L
            var dashVideo: Video? = null
            var dashAudio: Audio? = null
            var dashVideoUrl: String? = null
            var dashAudioUrl: String? = null

            if (!isBangumi) {
                // fnval=16 请求 DASH 分离流，WBI 签名由 SDK 内部处理
                val dashResponse = VideoInfo.getVideoPlaybackDashUrl(
                    VIDEO_TYPE_BVID,
                    videoId = bvid,
                    videoCid = cid,
                    qn = quality
                )
                val dash: Dash? = dashResponse.data?.data?.dash
                duration = (dashResponse.data?.data?.timelength ?: 0).toLong()
                if (dash != null) {
                    dashVideo = pickVideoStream(dash.video.orEmpty(), quality)
                    dashAudio = pickAudioStream(dash.audio.orEmpty())
                    if (dashVideo != null) dashVideoUrl = firstUrl(
                        dashVideo.baseUrl, dashVideo.base_url,
                        dashVideo.backupUrl.orEmpty(), dashVideo.backup_url.orEmpty()
                    )
                    if (dashAudio != null) dashAudioUrl = firstUrl(
                        dashAudio.baseUrl, dashAudio.base_url,
                        dashAudio.backupUrl.orEmpty(), dashAudio.backup_url.orEmpty()
                    )
                }
            }
            //endregion

            //region 封面 / 字幕 / 弹幕
            val coverFile = File(downloadPath, "$cid.cover.png")
            if (coverFile.exists()) coverFile.delete()
            coverFile.createNewFile()
            ktorNetworkUtils.downloadFile(coverUrl, coverFile, {
                repository.getTaskInfoByVideoCid(cid) != null
            }, { succeed ->
                if (!succeed) {
                    repository.getTaskInfoByVideoCid(cid)?.let {
                        repository.updateExistingTasks(it.copy(warnings = it.warnings + "封面下载失败 "))
                    }
                }
            })

            val subtitleResponse = VideoInfo.getVideoPlayerInfo(
                VIDEO_TYPE_BVID, bvid, cid
            ).data?.data
            val subtitleUrls = subtitleResponse?.subtitle?.subtitles ?: emptyList()
            val downloadedSubtitles = HashMap<String, String>()
            subtitleUrls.forEach { subtitle ->
                val subtitleFile = File(downloadPath, "$cid.subtitle.${subtitle.lan}.json")
                if (subtitleFile.exists()) subtitleFile.delete()
                subtitleFile.createNewFile()
                ktorNetworkUtils.downloadFile("https:" + subtitle.subtitle_url, subtitleFile, {
                    repository.getTaskInfoByVideoCid(cid) != null
                }, { succeed ->
                    if (!succeed) {
                        repository.getTaskInfoByVideoCid(cid)?.let {
                            repository.updateExistingTasks(it.copy(warnings = it.warnings + "字幕${subtitle.lan}下载失败 "))
                        }
                    } else {
                        downloadedSubtitles[subtitle.lan_doc] = "$cid.subtitle.${subtitle.lan}.json"
                    }
                })
            }
            repository.getTaskInfoByVideoCid(cid)?.let {
                repository.updateExistingTasks(it.copy(downloadedSubtitleFileNames = downloadedSubtitles.toMap()))
            }

            if (duration <= 0) {
                // DASH 没拿到时长时，用旧 playurl 补齐
                val legacy = if (!isBangumi) {
                    VideoInfo.getVideoPlaybackUrlWbi(
                        VIDEO_TYPE_BVID, videoId = bvid, videoCid = cid,
                        qn = quality, platform = "html5"
                    ).data?.data?.timelength ?: 0L
                } else {
                    BangumiInfo.getBangumiPlaybackUrl(BANGUMI_ID_TYPE_CID, cid)
                        .data?.result?.timelength ?: 0L
                }
                duration = legacy
            }
            val danmakuSegmentsCount = (duration / (6 * 60 * 1000)).toInt() + 1
            repository.getTaskInfoByVideoCid(cid)?.let {
                repository.updateExistingTasks(it.copy(videoDurationMillis = duration))
            }

            (1..danmakuSegmentsCount).forEach { index ->
                try {
                    val danmakuFile = File(downloadPath, "$cid.danmaku.seg$index")
                    if (danmakuFile.exists()) danmakuFile.delete()
                    val danmaku = danmakuGetter.getDanmakuBin(cid, index)
                    if (danmaku != null) danmakuFile.appendBytes(danmaku)
                } catch (e: Exception) {
                    repository.getTaskInfoByVideoCid(cid)?.let {
                        repository.updateExistingTasks(it.copy(warnings = it.warnings + "第${index}段弹幕下载失败 "))
                    }
                    e.printStackTrace()
                }
            }
            //endregion

            repository.getTaskInfoByVideoCid(cid)?.let {
                repository.updateExistingTasks(it.copy(state = STATE_DOWNLOADING))
            }
            // 线程数可在设置中调整；0/越界时按 4 线程处理
            val configuredThreads = SettingsManager.getConfiguration().downloadThreads
            val threads = if (configuredThreads in 1..8) configuredThreads else 4

            val videoFile = File(downloadPath, "$cid.video.mp4")
            var merged = false

            //region DASH：分别下载视频流与音频流，再本地合流
            if (!dashVideoUrl.isNullOrBlank() && !dashAudioUrl.isNullOrBlank()) {
                val tempVideo = File(downloadPath, "$cid.video.m4s")
                val tempAudio = File(downloadPath, "$cid.audio.m4s")
                val vOk = downloadStream(dashVideoUrl!!, tempVideo, threads, 0f, 0.93f, cid)
                val aOk = if (vOk) downloadStream(dashAudioUrl!!, tempAudio, threads, 0.93f, 0.07f, cid) else false
                if (vOk && aOk) {
                    merged = Mp4Merger.merge(
                        tempVideo.absolutePath, tempAudio.absolutePath, videoFile.absolutePath
                    )
                    if (merged) {
                        tempVideo.delete()
                        tempAudio.delete()
                    } else {
                        repository.getTaskInfoByVideoCid(cid)?.let {
                            repository.updateExistingTasks(
                                it.copy(warnings = it.warnings + "音视频合并失败，尝试备用地址 ")
                            )
                        }
                    }
                }
            }
            //endregion

            //region 兜底：DASH 不可用/合并失败时，退回 html5 合流 mp4（durl）
            if (!merged) {
                val fallbackUrl: String? = if (isBangumi) {
                    BangumiInfo.getBangumiPlaybackUrl(BANGUMI_ID_TYPE_CID, cid)
                        .data?.result?.durl?.firstOrNull()?.url
                } else {
                    VideoInfo.getVideoPlaybackUrlWbi(
                        VIDEO_TYPE_BVID, videoId = bvid, videoCid = cid,
                        qn = quality, platform = "html5"
                    ).data?.data?.durl?.firstOrNull()?.url
                }
                if (fallbackUrl.isNullOrBlank()) {
                    repository.getTaskInfoByVideoCid(cid)?.let {
                        repository.updateExistingTasks(
                            it.copy(
                                state = STATE_FAILED,
                                warnings = it.warnings + "获取播放地址失败 "
                            )
                        )
                    }
                    return Result.failure()
                }
                val ok = downloadStream(fallbackUrl, videoFile, threads, 0f, 1f, cid)
                merged = ok
            }
            //endregion

            repository.getTaskInfoByVideoCid(cid)?.let {
                repository.updateExistingTasks(
                    if (merged) {
                        it.copy(state = STATE_COMPLETED, downloadProgress = 100,
                            downloadFileSize = formatBytes(videoFile.length()))
                    } else {
                        it.copy(state = STATE_FAILED)
                    }
                )
            }

            return Result.success()
        }.onFailure {
            it.printStackTrace()
        }
        return Result.success()
    }

    /** 下载单条流，progress 映射到 [start, start+range] 区间 */
    private suspend fun downloadStream(
        url: String,
        file: File,
        threads: Int,
        start: Float,
        range: Float,
        cid: Long
    ): Boolean {
        var ok = false
        ktorNetworkUtils.downloadFileMultiThread(
            url,
            file,
            threads,
            onProgressUpdate = { progress ->
                repository.getTaskInfoByVideoCid(cid)?.let {
                    repository.updateExistingTasks(
                        it.copy(
                            downloadProgress = ((start + progress * range) * 100).toInt().coerceIn(0, 100),
                            downloadFileSize = formatBytes(file.length())
                        )
                    )
                }
                repository.getTaskInfoByVideoCid(cid) != null
            },
            onDownloadFinished = { ok = it }
        )
        return ok
    }

    /** 选择清晰度匹配、优先 H.264 的视频流 */
    private fun pickVideoStream(videos: List<Video>, quality: Int): Video? {
        val usable = videos.filter {
            it.baseUrl.isNotBlank() || it.base_url.isNotBlank() ||
                    it.backupUrl.isNotEmpty() || it.backup_url.isNotEmpty()
        }
        if (usable.isEmpty()) return null
        val h264 = usable.filter {
            it.codecid == 1L || it.codecs.startsWith("avc", ignoreCase = true)
        }
        val pool = if (h264.isNotEmpty()) h264 else usable
        return pool.firstOrNull { it.id == quality.toLong() }
            ?: pool.filter { it.id <= quality }.maxByOrNull { it.id }
            ?: pool.maxByOrNull { it.id }
    }

    /** 选择码率最高的音频流 */
    private fun pickAudioStream(audios: List<Audio>): Audio? =
        audios.filter {
            it.baseUrl.isNotBlank() || it.base_url.isNotBlank() ||
                    it.backupUrl.isNotEmpty() || it.backup_url.isNotEmpty()
        }.maxByOrNull { it.bandwidth }

    private fun firstUrl(
        baseUrl: String,
        baseUrlSnake: String,
        backupUrl: List<String>,
        backupUrlSnake: List<String>
    ): String? {
        if (baseUrl.isNotBlank()) return baseUrl
        if (baseUrlSnake.isNotBlank()) return baseUrlSnake
        return (backupUrl + backupUrlSnake).firstOrNull { it.isNotBlank() }
    }
}
