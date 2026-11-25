package cn.spacexc.wearbili.remake.app.cache.domain.worker

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * 把 DASH 分离的视频流（.m4s）与音频流（.m4s）封装成一个 mp4。
 *
 * 纯 Android 原生实现（MediaExtractor + MediaMuxer），不引入 ffmpeg，
 * 保持单 APK 与低性能定位。B 站 DASH 流为 fMP4，优先选择 H.264 视频流，
 * 因为 MediaMuxer 对 avc1/aac 的支持在所有 Wear OS 设备上最稳定。
 */
object Mp4Merger {

    fun merge(videoPath: String, audioPath: String, outputPath: String): Boolean {
        var videoExtractor: MediaExtractor? = null
        var audioExtractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        return try {
            videoExtractor = MediaExtractor()
            videoExtractor.setDataSource(videoPath)
            audioExtractor = MediaExtractor()
            audioExtractor.setDataSource(audioPath)

            val vTrack = findTrack(videoExtractor, "video/")
            val aTrack = findTrack(audioExtractor, "audio/")
            if (vTrack < 0 || aTrack < 0) return false

            val output = File(outputPath)
            output.parentFile?.mkdirs()
            if (output.exists()) output.delete()

            muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vIndex = muxer.addTrack(videoExtractor.getTrackFormat(vTrack))
            val aIndex = muxer.addTrack(audioExtractor.getTrackFormat(aTrack))
            muxer.start()

            copyTrack(videoExtractor, vTrack, muxer, vIndex)
            copyTrack(audioExtractor, aTrack, muxer, aIndex)

            muxer.stop()
            output.length() > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        } finally {
            try { muxer?.release() } catch (_: Exception) {}
            try { videoExtractor?.release() } catch (_: Exception) {}
            try { audioExtractor?.release() } catch (_: Exception) {}
        }
    }

    private fun findTrack(extractor: MediaExtractor, prefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith(prefix)) return i
        }
        return -1
    }

    private fun copyTrack(
        extractor: MediaExtractor,
        trackIndex: Int,
        muxer: MediaMuxer,
        outTrackIndex: Int
    ) {
        extractor.selectTrack(trackIndex)
        val buffer = ByteBuffer.allocateDirect(1024 * 1024)
        val info = MediaCodec.BufferInfo()
        while (true) {
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            info.offset = 0
            info.size = size
            info.presentationTimeUs = extractor.sampleTime
            info.flags = extractor.sampleFlags
            muxer.writeSampleData(outTrackIndex, buffer, info)
            extractor.advance()
        }
        extractor.unselectTrack(trackIndex)
    }
}
