package wrklabs.chess.sound

import android.content.Context
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import javazoom.jl.decoder.Bitstream
import javazoom.jl.decoder.Decoder
import javazoom.jl.decoder.SampleBuffer
import wrklabs.chess.Graph
import wrklabs.chess.R

/**
 * The move sounds: Lichess's Standard set (see SOUNDS.md), decoded from MP3 once at start so a sound plays the
 * instant a piece lands. Whether they play at all is the "Move sounds" setting.
 */
object SoundPlayer {
    private class Pcm(val format: AudioFormat, val bytes: ByteArray)

    private val clips = mutableMapOf<String, Pcm>()
    private val pool = Executors.newFixedThreadPool(2) { r -> Thread(r, "sound").apply { isDaemon = true } }

    fun init(context: Context) {
        if (clips.isNotEmpty()) return
        pool.execute {
            for (res in listOf(R.raw.snd_move, R.raw.snd_capture, R.raw.snd_dong, R.raw.snd_confirmation, R.raw.snd_error)) {
                runCatching { decode(res) }.onSuccess { synchronized(clips) { clips[res] = it } }
                    .onFailure { android.util.Log.w("SoundPlayer", "Could not load $res: ${it.message}") }
            }
        }
    }

    private fun decode(res: String): Pcm {
        val input = SoundPlayer::class.java.classLoader.getResourceAsStream(res) ?: error("missing")
        val stream = Bitstream(input)
        val decoder = Decoder()
        val out = java.io.ByteArrayOutputStream()
        var rate = 44100
        var channels = 2
        while (true) {
            val header = stream.readFrame() ?: break
            val buf = decoder.decodeFrame(header, stream) as SampleBuffer
            rate = buf.sampleFrequency; channels = buf.channelCount
            for (i in 0 until buf.bufferLength) {
                val s = buf.buffer[i].toInt()
                out.write(s and 0xff); out.write((s shr 8) and 0xff)
            }
            stream.closeFrame()
        }
        stream.close()
        return Pcm(AudioFormat(rate.toFloat(), 16, channels, true, false), out.toByteArray())
    }

    private fun play(res: String) {
        if (!Graph.settings.value.sound) return
        val pcm = synchronized(clips) { clips[res] } ?: return
        pool.execute {
            runCatching {
                val line = AudioSystem.getLine(javax.sound.sampled.DataLine.Info(SourceDataLine::class.java, pcm.format)) as SourceDataLine
                line.open(pcm.format)
                line.start()
                line.write(pcm.bytes, 0, pcm.bytes.size)
                line.drain()
                line.close()
            }
        }
    }

    fun playMove() = play(R.raw.snd_move)
    fun playCapture() = play(R.raw.snd_capture)
    /** Lichess has no castling sound: it is a move. */
    fun playCastle() = play(R.raw.snd_move)
    /** Nor a sound for check: the move is enough, and the board shows it. */
    fun playCheck() = play(R.raw.snd_move)
    /** The bell, for the end of a game. */
    fun playGameEnd() = play(R.raw.snd_dong)
    fun playSolved() = play(R.raw.snd_confirmation)
    fun playFailed() = play(R.raw.snd_error)
}
