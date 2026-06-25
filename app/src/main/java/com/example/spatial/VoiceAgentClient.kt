package com.example.spatial

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.*
import android.os.Bundle
import android.speech.tts.TextToSpeech
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/** 
 * Hands-Free Conversational Voice Agent Client.
 * Continuously listens to the microphone, uses VAD (RMS-based) to detect speech,
 * queries Google Gemini directly over REST, synthesizes text via the Azure Kokoro proxy,
 * and seamlessly echoes audio directly to the headset `AudioTrack`.
 */
class VoiceAgentClient(
    private val context: Context
) : TextToSpeech.OnInitListener {
    var onEvent: ((VoiceEvent) -> Unit)? = null

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var isTtsReady = false

    sealed class VoiceEvent {
        data class StatusChanged(val status: String) : VoiceEvent()
        data class Transcript(val role: String, val text: String) : VoiceEvent()
        data class AudioChunk(val pcmData: ByteArray) : VoiceEvent()
        object AudioEnd : VoiceEvent()
        data class Error(val message: String) : VoiceEvent()
    }

    companion object {
        private const val TAG = "VoiceAgent"
        
        // Gemini Multi-Modal STT + LLM
        private const val GEMINI_API_KEY = "AIzaSyAgywp7UbWyI0NaqQRsWm-hAjB0fdcr7Ac" 
        private const val GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$GEMINI_API_KEY"

        // Azure Kokoro Premium TTS Proxy (using local IP 192.168.29.239 as fallback)
        private const val AZURE_TTS_URL = "https://192.168.29.239:8000/api/tts"

        // Audio config: 16kHz mono 16-bit PCM for Gemini
        private const val SAMPLE_RATE = 16000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        
        // VAD Constants
        private const val NOISE_THRESHOLD_RMS = 250 // Very sensitive to catch speech
        private const val SILENCE_TIMEOUT_FRAMES = 15 // ~1.5 seconds given 100ms frames
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val client = OkHttpClient.Builder()
        .readTimeout(45, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        // Bypass SSL exactly like the websockets code for the Azure T4 Self-Signed cert
        .hostnameVerifier { _, _ -> true }
        .sslSocketFactory(
            javax.net.ssl.SSLContext.getInstance("SSL").apply {
                init(null, arrayOf<javax.net.ssl.TrustManager>(object : javax.net.ssl.X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {}
                    override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {}
                    override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = arrayOf()
                }), java.security.SecureRandom())
            }.socketFactory,
            object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = arrayOf()
            }
        )
        .build()

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var mediaPlayer: android.media.MediaPlayer? = null
    
    private var isRecording = false
    private var isSpeaking = false
    private var pcmBufferOutputStream = ByteArrayOutputStream()
    private var currentSimulationContext = ""
    private var currentCategory: String? = null

    /** Dynamically updates the AI persona and context. Called when student changes subject or adjusts sliders. */
    fun updateContext(category: String?, context: String) {
        currentCategory = category
        currentSimulationContext = context
        Log.d(TAG, "Context updated -> category=$category, context=$context")
    }

    fun connect(simulationContext: String = "") {
        currentSimulationContext = simulationContext
        onEvent?.invoke(VoiceEvent.StatusChanged("listening quietly..."))
        Log.d(TAG, "Hands-Free Gemini Agent initialized.")
        startVadLoop()
    }

    /** 
     * Continuous 100ms frame-polling VAD listener. 
     * Mutes background inputs while the AI is actively speaking! 
     */
    private fun startVadLoop() {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        val frameSize = 1600 // 100ms at 16kHz

        if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) {
            Log.e(TAG, "AudioRecord.getMinBufferSize failed — mic may not be available.")
            onEvent?.invoke(VoiceEvent.StatusChanged("mic unavailable"))
            return
        }

        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT,
            maxOf(minBuf, frameSize * 4)
        )

        // Guard: if AudioRecord failed to initialize (e.g. RECORD_AUDIO permission not granted),
        // bail out gracefully instead of crashing with IllegalStateException.
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord not initialized — RECORD_AUDIO permission likely not granted.")
            record.release()
            onEvent?.invoke(VoiceEvent.StatusChanged("mic permission needed"))
            return
        }

        record.startRecording()
        audioRecord = record

        scope.launch {
            val buf = ByteArray(frameSize * 2) // ShortArray essentially
            var silenceFrames = 0

            while (isActive) {
                 // HALF-DUPLEX: If the assistant is actively talking, throw away the audio frames (echo cancellation via discard)
                if (isSpeaking) {
                    audioRecord?.read(buf, 0, buf.size)
                    delay(100)
                    continue
                }

                val readBytes = audioRecord?.read(buf, 0, buf.size) ?: -1
                if (readBytes > 0) {
                    val rms = calculateRms(buf, readBytes)
                    
                    if (rms > NOISE_THRESHOLD_RMS) {
                        silenceFrames = 0
                        if (!isRecording) {
                            isRecording = true
                            pcmBufferOutputStream.reset()
                            onEvent?.invoke(VoiceEvent.StatusChanged("recording..."))
                            Log.d(TAG, "VAD Triggered: Speech Detected!")
                        }
                        pcmBufferOutputStream.write(buf, 0, readBytes)
                    } else {
                        if (isRecording) {
                            pcmBufferOutputStream.write(buf, 0, readBytes) // Keep leading/trailing silence context
                            silenceFrames++
                            
                            if (silenceFrames >= SILENCE_TIMEOUT_FRAMES) {
                                isRecording = false
                                val rawPcm = pcmBufferOutputStream.toByteArray()
                                Log.d(TAG, "VAD Paused: Silence Detected. Sending ${rawPcm.size} bytes to Gemini.")
                                
                                if (rawPcm.size > 16000) { // Reject accidental mic bumps (< 0.5s)
                                    onEvent?.invoke(VoiceEvent.StatusChanged("thinking..."))
                                    processGeminiRequest(rawPcm)
                                } else {
                                    onEvent?.invoke(VoiceEvent.StatusChanged("listening quietly..."))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun processGeminiRequest(rawPcm: ByteArray) {
        isSpeaking = true // Prevent echoing!
        
        try {
            // 1. WAV Encoding
            val wavBytes = addWavHeader(rawPcm, SAMPLE_RATE, 1, 16)
            val base64Audio = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
            
            // 2. Build the Gemini Multi-modal JSON Request
            val systemPrompt = VoicePrompts.build(currentCategory, currentSimulationContext)

            val jsonBody = JSONObject().apply {
                put("system_instruction", JSONObject().apply {
                    put("parts", JSONArray().apply { put(JSONObject().apply { put("text", systemPrompt) }) })
                })
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply {
                                put("inline_data", JSONObject().apply {
                                    put("mime_type", "audio/wav")
                                    put("data", base64Audio)
                                })
                            })
                        })
                    })
                })
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.7)
                    put("maxOutputTokens", 150)
                })
            }

            // 3. Gemini REST Request
            val requestBody = jsonBody.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url(GEMINI_URL).post(requestBody).build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.e(TAG, "Gemini Error: \${response.code} \${response.body?.string()}")
                throw RuntimeException("Gemini failed")
            }

            val jsonResponse = JSONObject(response.body?.string() ?: "")
            val candidates = jsonResponse.optJSONArray("candidates")
            val aiTextResponse = candidates?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
            
            if (aiTextResponse != null) {
                onEvent?.invoke(VoiceEvent.Transcript("AI", aiTextResponse))
                // 4. Send text to Azure Kokoro TTS Proxy over HTTPS stream
                fetchAndPlayAzureTTS(aiTextResponse)
            } else {
                throw RuntimeException("Empty Gemini payload")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in AI loop: \$e")
            onEvent?.invoke(VoiceEvent.StatusChanged("listening quietly..."))
            isSpeaking = false
        }
    }

    private suspend fun fetchAndPlayAzureTTS(text: String) {
        onEvent?.invoke(VoiceEvent.StatusChanged("speaking..."))
        
        try {
            val jsonBody = JSONObject().apply { put("text", text) }
            val requestBody = jsonBody.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder().url(AZURE_TTS_URL).post(requestBody).build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful && response.body != null) {
                val bytes = response.body!!.bytes()
                val tempFile = java.io.File(context.cacheDir, "nova_tts.wav")
                tempFile.writeBytes(bytes)
                
                withContext(Dispatchers.Main) {
                    mediaPlayer?.release()
                    mediaPlayer = android.media.MediaPlayer().apply {
                        setDataSource(tempFile.absolutePath)
                        setOnCompletionListener {
                            it.release()
                            mediaPlayer = null
                            onEvent?.invoke(VoiceEvent.StatusChanged("listening quietly..."))
                            isSpeaking = false
                        }
                        prepare()
                        start()
                    }
                }
            } else {
                Log.e(TAG, "Azure TTS Error: ${response.code}. Falling back to system TTS.")
                speakWithAndroidTTS(text)
            }
        } catch(e: Exception) {
            Log.e(TAG, "Azure TTS Exception: $e. Falling back to system TTS.")
            speakWithAndroidTTS(text)
        }
    }

    private fun speakWithAndroidTTS(text: String) {
        if (!isTtsReady || tts == null) {
            Log.e(TAG, "System TTS not ready yet.")
            onEvent?.invoke(VoiceEvent.StatusChanged("listening quietly..."))
            isSpeaking = false
            return
        }

        onEvent?.invoke(VoiceEvent.StatusChanged("speaking (fallback)..."))
        val params = Bundle()
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "nova_fallback")
        
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "nova_fallback")
        
        // Use a simple completion listener for the fallback
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                onEvent?.invoke(VoiceEvent.StatusChanged("listening quietly..."))
                isSpeaking = false
            }
            override fun onError(utteranceId: String?) {
                onEvent?.invoke(VoiceEvent.StatusChanged("listening quietly..."))
                isSpeaking = false
            }
        })
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e(TAG, "TTS Language not supported.")
            } else {
                isTtsReady = true
                Log.d(TAG, "System TTS initialized successfully.")
            }
        } else {
            Log.e(TAG, "System TTS initialization failed.")
        }
    }

    /** Helper to parse the absolute mathematical energy of a 16-bit PCM block. */
    private fun calculateRms(buffer: ByteArray, bytesRead: Int): Double {
        var sum = 0.0
        val shortCount = bytesRead / 2
        for (i in 0 until shortCount) {
            val sample = (buffer[i * 2 + 1].toInt() shl 8) or (buffer[i * 2].toInt() and 0xFF)
            sum += (sample * sample).toDouble()
        }
        return if (shortCount > 0) sqrt(sum / shortCount) else 0.0
    }

    private fun addWavHeader(pcmData: ByteArray, sampleRate: Int, channels: Int, bitRate: Int): ByteArray {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * channels * bitRate / 8
        val header = ByteArray(44)
        
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte(); header[5] = ((totalDataLen shr 8) and 0xff).toByte(); header[6] = ((totalDataLen shr 16) and 0xff).toByte(); header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16.toByte(); header[17] = 0.toByte(); header[18] = 0.toByte(); header[19] = 0.toByte()
        header[20] = 1.toByte(); header[21] = 0.toByte()
        header[22] = channels.toByte(); header[23] = 0.toByte()
        header[24] = (sampleRate and 0xff).toByte(); header[25] = ((sampleRate shr 8) and 0xff).toByte(); header[26] = ((sampleRate shr 16) and 0xff).toByte(); header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte(); header[29] = ((byteRate shr 8) and 0xff).toByte(); header[30] = ((byteRate shr 16) and 0xff).toByte(); header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * bitRate / 8).toByte(); header[33] = 0.toByte()
        header[34] = bitRate.toByte(); header[35] = 0.toByte()
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmData.size and 0xff).toByte(); header[41] = ((pcmData.size shr 8) and 0xff).toByte(); header[42] = ((pcmData.size shr 16) and 0xff).toByte(); header[43] = ((pcmData.size shr 24) and 0xff).toByte()
        
        return header + pcmData
    }

    fun disconnect() {
        try { audioRecord?.stop(); audioRecord?.release() } catch (_: Exception) {}
        try { audioTrack?.stop(); audioTrack?.release() } catch (_: Exception) {}
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) {}
        audioRecord = null
        audioTrack = null
        tts = null
        scope.cancel()
    }
}
