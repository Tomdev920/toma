package com.tomdev920.toma

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.graphics.SurfaceTexture
import android.util.Log
import android.view.Surface

/**
 * Answers one question on a real device: does the platform hand us the alpha channel of these
 * VP9 WebM clips? Logs the extractor's track formats, the VP9 decoders the device has, and what
 * the decoder's output format looks like after it starts.
 */
object Vp9Diag {

    private const val TAG = "TOMA_VP9"

    fun run(ctx: Context, assets: List<String>) {
        Thread {
            try {
                decoders()
                for (a in assets) extractor(ctx, a)
                decode(ctx, "clips/think.webm")
            } catch (t: Throwable) {
                Log.w(TAG, "diag failed: " + t.javaClass.simpleName + ": " + t.message)
            }
        }.start()
    }

    private fun decoders() {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var n = 0
        for (info in list.codecInfos) {
            if (info.isEncoder) continue
            if (!info.supportedTypes.any { it.contains("vp9") }) continue
            n++
            Log.i(TAG, "decoder " + info.name + " sw=" + info.isSoftwareOnly +
                " hw=" + info.isHardwareAccelerated + " types=" + info.supportedTypes.joinToString(","))
        }
        Log.i(TAG, "vp9 decoders found: " + n)
    }

    private fun extractor(ctx: Context, asset: String) {
        val ex = MediaExtractor()
        try {
            ctx.assets.openFd(asset).use { afd ->
                ex.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            Log.i(TAG, "extractor " + asset + " tracks=" + ex.trackCount)
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                Log.i(TAG, "  track" + i + " keys=" + f.keySet().joinToString(",") + " :: " + f)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "extractor " + asset + " failed: " + t.javaClass.simpleName + ": " + t.message)
        } finally {
            ex.release()
        }
    }

    private fun decode(ctx: Context, asset: String) {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        var st: SurfaceTexture? = null
        try {
            ctx.assets.openFd(asset).use { afd ->
                ex.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            var track = -1
            var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    track = i; fmt = f; break
                }
            }
            if (track < 0 || fmt == null) { Log.w(TAG, "no video track in " + asset); return }
            ex.selectTrack(track)
            st = SurfaceTexture(0)
            st.setDefaultBufferSize(fmt.getInteger(MediaFormat.KEY_WIDTH), fmt.getInteger(MediaFormat.KEY_HEIGHT))
            val surface = Surface(st)
            codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME))
            codec.configure(fmt, surface, null, 0)
            codec.start()
            Log.i(TAG, "decode start " + asset + " codec=" + codec.name)
            val info = MediaCodec.BufferInfo()
            var frames = 0
            val deadline = System.currentTimeMillis() + 8000
            while (frames < 20 && System.currentTimeMillis() < deadline) {
                val inIdx = codec.dequeueInputBuffer(10000)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)!!
                    val size = ex.readSampleData(buf, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    } else {
                        codec.queueInputBuffer(inIdx, 0, size, ex.sampleTime, 0)
                        ex.advance()
                    }
                }
                when (val outIdx = codec.dequeueOutputBuffer(info, 10000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        Log.i(TAG, "output format keys=" + of.keySet().joinToString(",") + " :: " + of)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> {}
                    else -> if (outIdx >= 0) {
                        codec.releaseOutputBuffer(outIdx, true)
                        frames++
                    }
                }
            }
            Log.i(TAG, "decode frames rendered=" + frames)
        } catch (t: Throwable) {
            Log.w(TAG, "decode " + asset + " failed: " + t.javaClass.simpleName + ": " + t.message)
        } finally {
            try { codec?.stop() } catch (t: Throwable) {}
            try { codec?.release() } catch (t: Throwable) {}
            try { st?.release() } catch (t: Throwable) {}
            ex.release()
        }
    }
}
