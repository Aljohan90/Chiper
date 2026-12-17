package com.example.crypto

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedVoiceMemo(
    val fileName: String,
    val filePath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAt: Long
)

/**
 * Zero-Disk Encrypted In-Memory Voice Memo Recorder & Player.
 * Captures 16 kHz mono 16-bit PCM frames strictly in RAM, encrypts frames using AES-256-GCM
 * with Argon2id-derived key material into `.cvaudio` containers, and decrypts/plays strictly in RAM
 * before immediately zeroizing all audio buffers.
 */
object VoiceMemoEngine {

    private const val SAMPLE_RATE = 16_000
    private const val MAGIC = "CVAUDIO1"
    private const val FOLDER_NAME = "encrypted_voice_memos"

    class ActiveRecordingSession {
        internal val isRecording = AtomicBoolean(true)
        internal val pcmOut = ByteArrayOutputStream()
        internal var startedAtMs = System.currentTimeMillis()
        internal var workerThread: Thread? = null
    }

    fun getVoiceMemoDir(context: Context): File =
        File(context.filesDir, FOLDER_NAME).apply { mkdirs() }

    fun listEncryptedMemos(context: Context): List<EncryptedVoiceMemo> {
        val dir = getVoiceMemoDir(context)
        return (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".cvaudio") }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val approxDuration = ((file.length() - 64L).coerceAtLeast(0L) * 1000L) / (SAMPLE_RATE * 2L)
                EncryptedVoiceMemo(
                    fileName = file.name,
                    filePath = file.absolutePath,
                    durationMs = approxDuration,
                    sizeBytes = file.length(),
                    createdAt = file.lastModified()
                )
            }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(): Result<ActiveRecordingSession> = runCatching {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )
        require(recorder.state == AudioRecord.STATE_INITIALIZED) {
            "Microphone could not be initialized."
        }

        val session = ActiveRecordingSession()
        val thread = Thread({
            val buf = ByteArray(minBuf)
            try {
                recorder.startRecording()
                while (session.isRecording.get()) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        session.pcmOut.write(buf, 0, read)
                    }
                }
            } finally {
                SecureMemory.zeroize(buf)
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }, "CipherVault-VoiceRecorder")
        session.workerThread = thread
        thread.start()
        session
    }

    fun stopAndEncryptMemo(
        context: Context,
        session: ActiveRecordingSession,
        passphrase: CharArray,
        title: String
    ): Result<EncryptedVoiceMemo> = runCatching {
        session.isRecording.set(false)
        session.workerThread?.join(2000)

        val rawPcm = session.pcmOut.toByteArray()
        require(rawPcm.isNotEmpty()) { "No audio frames were captured." }
        val durationMs = (rawPcm.size.toLong() * 1000L) / (SAMPLE_RATE * 2L)

        try {
            val safeName = title.trim()
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "memo_${System.currentTimeMillis()}" }
            val outFile = File(getVoiceMemoDir(context), "${safeName}.cvaudio")
            val encryptedBytes = encryptPcmBytes(rawPcm, passphrase)
            outFile.writeBytes(encryptedBytes)
            EncryptedVoiceMemo(
                fileName = outFile.name,
                filePath = outFile.absolutePath,
                durationMs = durationMs,
                sizeBytes = outFile.length(),
                createdAt = outFile.lastModified()
            )
        } finally {
            SecureMemory.zeroize(rawPcm)
            session.pcmOut.reset()
        }
    }

    fun encryptPcmBytes(rawPcm: ByteArray, passphrase: CharArray): ByteArray {
        val salt = CryptoEngine.generateRandomBytes(16)
        val iv = CryptoEngine.generateRandomBytes(12)
        val passBytes = SecureMemory.charArrayToUtf8Bytes(passphrase)
        var derivedKey: ByteArray? = null
        return try {
            derivedKey = KdfProvider.deriveArgon2id(
                keyMaterial = passBytes,
                salt = salt,
                memoryKb = 16_384,
                iterations = 2,
                parallelism = 2,
                outputLengthBytes = 32
            )
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derivedKey, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(MAGIC.toByteArray(Charsets.US_ASCII))
            val ciphertext = cipher.doFinal(rawPcm)

            val header = MAGIC.toByteArray(Charsets.US_ASCII)
            val buf = ByteBuffer.allocate(header.size + 4 + salt.size + iv.size + ciphertext.size)
            buf.put(header)
            buf.putInt(SAMPLE_RATE)
            buf.put(salt)
            buf.put(iv)
            buf.put(ciphertext)
            buf.array()
        } finally {
            SecureMemory.zeroize(passBytes, derivedKey)
        }
    }

    fun decryptPcmBytes(containerBytes: ByteArray, passphrase: CharArray): Result<ByteArray> = runCatching {
        val header = MAGIC.toByteArray(Charsets.US_ASCII)
        require(containerBytes.size > header.size + 4 + 16 + 12 + 16) { "Invalid .cvaudio container." }
        val buf = ByteBuffer.wrap(containerBytes)
        val magicRead = ByteArray(header.size).also { buf.get(it) }
        require(magicRead.contentEquals(header)) { "Unrecognized encrypted voice memo format." }
        @Suppress("UNUSED_VARIABLE")
        val sampleRate = buf.int
        val salt = ByteArray(16).also { buf.get(it) }
        val iv = ByteArray(12).also { buf.get(it) }
        val ciphertext = ByteArray(buf.remaining()).also { buf.get(it) }

        val passBytes = SecureMemory.charArrayToUtf8Bytes(passphrase)
        var derivedKey: ByteArray? = null
        try {
            derivedKey = KdfProvider.deriveArgon2id(
                keyMaterial = passBytes,
                salt = salt,
                memoryKb = 16_384,
                iterations = 2,
                parallelism = 2,
                outputLengthBytes = 32
            )
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(derivedKey, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(header)
            cipher.doFinal(ciphertext)
        } finally {
            SecureMemory.zeroize(passBytes, derivedKey)
        }
    }

    fun playEncryptedMemoInMemory(
        memoFile: File,
        passphrase: CharArray,
        stopFlag: AtomicBoolean,
        onFinished: () -> Unit,
        onError: (String) -> Unit
    ) {
        Thread({
            var pcm: ByteArray? = null
            var track: AudioTrack? = null
            try {
                val container = memoFile.readBytes()
                pcm = decryptPcmBytes(container, passphrase).getOrThrow()
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.play()
                var offset = 0
                while (offset < pcm.size && !stopFlag.get()) {
                    val chunk = minOf(minBuf, pcm.size - offset)
                    track.write(pcm, offset, chunk)
                    offset += chunk
                }
                onFinished()
            } catch (e: Exception) {
                onError(e.message ?: "Wrong passphrase or corrupted audio memo.")
            } finally {
                SecureMemory.zeroize(pcm)
                runCatching { track?.stop() }
                runCatching { track?.release() }
            }
        }, "CipherVault-VoicePlayer").start()
    }
}
