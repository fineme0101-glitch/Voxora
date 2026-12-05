package com.voxora.studio

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val sampleRate = 44100
    private var instrumentalUri: Uri? = null
    private var instrumentalPlayer: MediaPlayer? = null
    private var audioRecord: AudioRecord? = null
    private var recordingThread: Thread? = null
    private val isRecording = AtomicBoolean(false)
    private var rawPcmFile: File? = null
    private var vocalWavFile: File? = null
    private lateinit var status: TextView
    private lateinit var instrumentalLabel: TextView

    private val pickInstrumentalRequest = 2001

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickInstrumentalRequest && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            instrumentalUri = uri
            instrumentalLabel.text = "Instrumental: ${displayName(uri)}"
            status.text = "Instrumental ready. Use headphones, then press Start."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(android.graphics.Color.rgb(17, 17, 22))
        }

        val title = TextView(this).apply {
            text = "VOXORA STUDIO"
            textSize = 27f
            setTextColor(android.graphics.Color.rgb(225, 190, 120))
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "Your Voice. Your Sound. Studio Quality."
            textSize = 13f
            setTextColor(android.graphics.Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        instrumentalLabel = TextView(this).apply {
            text = "No instrumental selected"
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(0, 30, 0, 18)
        }
        status = TextView(this).apply {
            text = "Choose an instrumental to begin."
            textSize = 14f
            setTextColor(android.graphics.Color.LTGRAY)
            setPadding(0, 18, 0, 24)
        }

        page.addView(title, matchWrap())
        page.addView(subtitle, matchWrap())
        page.addView(instrumentalLabel, matchWrap())
        page.addView(actionButton("1. Upload Instrumental") {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                },
                pickInstrumentalRequest
            )
        })
        page.addView(actionButton("2. Start Recording + Music") {
            startRecording()
        })
        page.addView(actionButton("3. Stop Recording") {
            stopRecording()
        })
        page.addView(actionButton("4. Preview Raw Vocal") {
            playRecordedVocal()
        })
        page.addView(status, matchWrap())
        val note = TextView(this).apply {
            text = "Prototype V1 • Raw vocal is saved separately from the instrumental. Use headphones to reduce music bleed."
            textSize = 12f
            setTextColor(android.graphics.Color.GRAY)
            gravity = Gravity.CENTER
        }
        page.addView(note, matchWrap())
        setContentView(page)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun actionButton(label: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 8, 0, 8)
            layoutParams = lp
        }
    }

    private fun startRecording() {
        val uri = instrumentalUri
        if (uri == null) {
            status.text = "Please upload an instrumental first."
            return
        }
        if (isRecording.get()) return

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1001)
            status.text = "Allow microphone permission, then press Start again."
            return
        }

        try {
            stopPlayer()
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) {
                status.text = "This device does not support the requested recording format."
                return
            }

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer * 2, sampleRate)
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                status.text = "Microphone could not be initialized."
                return
            }

            val folder = getExternalFilesDir("Recordings") ?: filesDir
            folder.mkdirs()
            rawPcmFile = File(folder, "voxora_vocal_${System.currentTimeMillis()}.pcm")
            vocalWavFile = File(folder, "voxora_vocal_${System.currentTimeMillis()}.wav")
            audioRecord = recorder
            recorder.startRecording()
            isRecording.set(true)

            recordingThread = thread(name = "VoxoraAudioCapture") {
                FileOutputStream(rawPcmFile!!).use { output ->
                    val buffer = ByteArray(maxOf(minBuffer, 4096))
                    while (isRecording.get()) {
                        val count = recorder.read(buffer, 0, buffer.size)
                        if (count > 0) output.write(buffer, 0, count)
                    }
                }
                writePcmAsWav(rawPcmFile!!, vocalWavFile!!)
            }

            instrumentalPlayer = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)
                setOnCompletionListener {
                    if (isRecording.get()) runOnUiThread {
                        stopRecording()
                        status.text = "Instrumental ended. Raw vocal saved."
                    }
                }
                setOnPreparedListener { player ->
                    player.start()
                    runOnUiThread { status.text = "Recording vocal with instrumental…" }
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            isRecording.set(false)
            try { audioRecord?.release() } catch (_: Exception) {}
            audioRecord = null
            status.text = "Could not start recording: ${e.message}"
        }
    }

    private fun stopRecording() {
        if (!isRecording.getAndSet(false)) {
            stopPlayer()
            return
        }
        stopPlayer()
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        recordingThread?.join(1500)
        status.text = "Recording stopped. Saving raw vocal WAV…"
        window.decorView.postDelayed({
            status.text = "Saved: ${vocalWavFile?.name ?: "recording"}"
        }, 400)
    }

    private fun writePcmAsWav(pcm: File, wav: File) {
        val dataSize = pcm.length().coerceAtMost(0xFFFFFFFFL).toInt()
        RandomAccessFile(wav, "rw").use { out ->
            out.setLength(0)
            out.writeBytes("RIFF")
            writeIntLE(out, 36 + dataSize)
            out.writeBytes("WAVE")
            out.writeBytes("fmt ")
            writeIntLE(out, 16)
            writeShortLE(out, 1)
            writeShortLE(out, 1)
            writeIntLE(out, sampleRate)
            writeIntLE(out, sampleRate * 2)
            writeShortLE(out, 2)
            writeShortLE(out, 16)
            out.writeBytes("data")
            writeIntLE(out, dataSize)
            pcm.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            }
        }
        pcm.delete()
    }

    private fun writeIntLE(out: RandomAccessFile, value: Int) {
        out.write(value and 0xff)
        out.write((value shr 8) and 0xff)
        out.write((value shr 16) and 0xff)
        out.write((value shr 24) and 0xff)
    }

    private fun writeShortLE(out: RandomAccessFile, value: Int) {
        out.write(value and 0xff)
        out.write((value shr 8) and 0xff)
    }

    private fun playRecordedVocal() {
        val file = vocalWavFile
        if (file == null || !file.exists()) {
            Toast.makeText(this, "No saved vocal recording yet.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            stopPlayer()
            instrumentalPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { stopPlayer() }
                prepare()
                start()
            }
            status.text = "Playing raw vocal preview."
        } catch (e: Exception) {
            status.text = "Playback failed: ${e.message}"
        }
    }

    private fun stopPlayer() {
        try { instrumentalPlayer?.stop() } catch (_: Exception) {}
        try { instrumentalPlayer?.release() } catch (_: Exception) {}
        instrumentalPlayer = null
    }

    private fun displayName(uri: Uri): String {
        var name = "selected audio"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) name = cursor.getString(index)
        }
        return name
    }

    override fun onDestroy() {
        stopRecording()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            status.text = "Microphone permission granted. Press Start Recording."
        }
    }
}
