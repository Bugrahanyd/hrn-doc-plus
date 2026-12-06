package com.hydrabon.murekkep

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ders kaydı: kaydederken yazılan her çizginin zamanı tutulur; çizgiye dokununca kayıt o ana atlar. */
class AudioController(private val ctx: Context, private val nb: Notebook) {
    var recording by mutableStateOf(false)
        private set
    var recordStart by mutableStateOf(0L)
        private set
    var playing by mutableStateOf<Recording?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableIntStateOf(0)
        private set
    var durationMs by mutableIntStateOf(0)
        private set

    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private var player: MediaPlayer? = null

    fun startRecording(): Boolean {
        stopPlayback()
        val name = "kayit-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".m4a"
        val f = File(nb.audioDir, name)
        return try {
            val r = if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r; recFile = f
            recordStart = System.currentTimeMillis()
            recording = true
            true
        } catch (t: Throwable) {
            f.delete(); false
        }
    }

    fun stopRecording() {
        val r = recorder ?: return
        runCatching { r.stop() }
        r.release()
        recorder = null
        recording = false
        val f = recFile ?: return
        if (f.exists() && f.length() > 0) {
            nb.recordings += Recording("ses/" + f.name, recordStart, System.currentTimeMillis() - recordStart)
            runCatching { nb.saveMeta() }
        }
    }

    fun play(rec: Recording, fromMs: Int = 0) {
        val f = File(nb.dir, rec.file)
        if (!f.exists()) return
        if (playing != rec) {
            stopPlayback()
            val p = MediaPlayer()
            p.setDataSource(f.absolutePath)
            p.prepare()
            p.setOnCompletionListener { isPlaying = false }
            player = p
            playing = rec
            durationMs = p.duration
        }
        player?.seekTo(fromMs.coerceIn(0, durationMs))
        player?.start()
        isPlaying = true
    }

    fun toggle() {
        val p = player ?: return
        if (p.isPlaying) { p.pause(); isPlaying = false } else { p.start(); isPlaying = true }
    }

    fun seek(ms: Int) { player?.seekTo(ms); positionMs = ms }

    /** Bir çizginin yazıldığı ana gider (2 sn öncesinden). Uygun kayıt yoksa false. */
    fun seekToStroke(createdAt: Long): Boolean {
        val rec = nb.recordings.lastOrNull { createdAt >= it.start && createdAt <= it.start + it.durationMs + 1000 } ?: return false
        play(rec, ((createdAt - rec.start) - 2000).toInt().coerceAtLeast(0))
        return true
    }

    fun tick() {
        val p = player ?: return
        runCatching { positionMs = p.currentPosition }
    }

    /** Oynatma anının gerçek saati (bundan sonra yazılanlar soluk gösterilir). */
    fun playbackEpoch(): Long? {
        val rec = playing ?: return null
        return rec.start + positionMs
    }

    fun stopPlayback() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null; playing = null; isPlaying = false; positionMs = 0
    }

    fun delete(rec: Recording) {
        if (playing == rec) stopPlayback()
        File(nb.dir, rec.file).delete()
        nb.recordings.remove(rec)
        runCatching { nb.saveMeta() }
    }

    fun release() { stopRecording(); stopPlayback() }
}
