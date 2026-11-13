package com.mahan.aigaming

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONObject
import org.json.JSONArray
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.audio.JavaAudioDeviceModule
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Native WebRTC speech-to-speech connection to OpenAI Realtime.
 * The OpenAI API key never enters this class or the APK; only a short-lived
 * client secret minted by the user's authenticated backend is used.
 */
class RealtimeVoiceClient(
    context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onStatus(message: String)
        fun onTranscript(isAssistant: Boolean, text: String)
    }

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()
    private val stopped = AtomicBoolean(false)
    private val offerSent = AtomicBoolean(false)
    private var factory: PeerConnectionFactory? = null
    private var audioModule: JavaAudioDeviceModule? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var peer: PeerConnection? = null
    private var dataChannel: DataChannel? = null

    init {
        // Frames are supplied only by the user's explicitly approved Android screen-share session.
        ScreenFrameBus.setConsumer { jpeg -> sendScreenFrame(jpeg) }
    }

    fun start(backendUrl: String, appToken: String) {
        Thread {
            try {
                postStatus("🔐 دارم کانال امن داش امیر رو آماده می‌کنم…")
                val clientSecret = requestClientSecret(backendUrl, appToken)
                if (stopped.get()) return@Thread
                initializeWebRtc()
                if (stopped.get()) return@Thread
                createOffer(clientSecret)
            } catch (e: Exception) {
                postStatus("اتصال برقرار نشد: ${e.message ?: "خطای ناشناخته"}")
                stop()
            }
        }.start()
    }

    private fun requestClientSecret(baseUrl: String, appToken: String): String {
        val url = baseUrl.trim().trimEnd('/') + "/v1/realtime/session"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $appToken")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try { JSONObject(body).optString("error") } catch (_: Exception) { "" }
                throw IllegalStateException(message.ifBlank { "سرور پاسخ مناسبی نداد (HTTP ${response.code})" })
            }
            val value = JSONObject(body).optString("value")
            if (value.isBlank()) throw IllegalStateException("مجوز کوتاه‌عمر از سرور دریافت نشد")
            return value
        }
    }

    private fun initializeWebRtc() {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext).createInitializationOptions()
        )
        val createdAudioModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        audioModule = createdAudioModule
        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(createdAudioModule)
            .createPeerConnectionFactory()

        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> postStatus("🟢 صدای داش امیر وصل شد؛ بگو داداش!")
                    PeerConnection.IceConnectionState.FAILED,
                    PeerConnection.IceConnectionState.DISCONNECTED -> postStatus("ارتباط اینترنتی قطع شد؛ دوباره تلاش کن.")
                    else -> Unit
                }
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                if (state == PeerConnection.IceGatheringState.COMPLETE) sendOfferToOpenAi()
            }
            override fun onIceCandidate(candidate: IceCandidate?) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(channel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                (receiver?.track() as? AudioTrack)?.setEnabled(true)
            }
        }

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        )
        peer = factory?.createPeerConnection(PeerConnection.RTCConfiguration(iceServers), observer)
            ?: throw IllegalStateException("ساخت ارتباط WebRTC ناموفق بود")
        val createdSource = factory?.createAudioSource(MediaConstraints())
            ?: throw IllegalStateException("ساخت ورودی میکروفون ناموفق بود")
        audioSource = createdSource
        val createdTrack = factory?.createAudioTrack("mahan-microphone", createdSource)
            ?: throw IllegalStateException("ساخت ترک صوتی ناموفق بود")
        localAudioTrack = createdTrack
        createdTrack.setEnabled(true)
        peer?.addTrack(createdTrack, listOf("mahan-audio-stream"))
        dataChannel = peer?.createDataChannel("oai-events", DataChannel.Init())
        dataChannel?.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onStateChange() {
                if (dataChannel?.state() == DataChannel.State.OPEN) {
                    postStatus("🎧 کانال زنده فعاله؛ من گوش می‌دم!")
                }
            }
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (buffer.binary) return
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                handleEvent(String(bytes, Charsets.UTF_8))
            }
        })
    }

    private fun createOffer(clientSecret: String) {
        activeClientSecret = clientSecret
        val connection = peer ?: throw IllegalStateException("ارتباط WebRTC آماده نیست")
        postStatus("🎙 میکروفون آماده شد؛ دارم به سرور هوش مصنوعی وصل می‌شم…")
        connection.createOffer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription?) {
                if (description == null || stopped.get()) return
                connection.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(value: SessionDescription?) = Unit
                    override fun onSetSuccess() {
                        main.postDelayed({ sendOfferToOpenAi(clientSecret) }, 8_000)
                    }
                    override fun onCreateFailure(error: String?) = fail("ساخت SDP ناموفق بود: $error")
                    override fun onSetFailure(error: String?) = fail("تنظیم SDP ناموفق بود: $error")
                }, description)
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String?) = fail("ساخت پیشنهاد صوتی ناموفق بود: $error")
            override fun onSetFailure(error: String?) = fail("تنظیم پیشنهاد صوتی ناموفق بود: $error")
        }, MediaConstraints())
    }

    // Uses ICE-complete SDP. The delayed fallback handles networks where the
    // gathering callback arrives late; AtomicBoolean prevents duplicate calls.
    private var activeClientSecret: String? = null
    private fun sendOfferToOpenAi() {
        activeClientSecret?.let { sendOfferToOpenAi(it) }
    }

    private fun sendOfferToOpenAi(clientSecret: String) {
        activeClientSecret = clientSecret
        val connection = peer ?: return
        if (stopped.get() || !offerSent.compareAndSet(false, true)) return
        val sdp = connection.localDescription?.description
            ?: run { offerSent.set(false); return }
        postStatus("🌐 دارم صدای بازی رو به هوش مصنوعی وصل می‌کنم…")
        val request = Request.Builder()
            .url("https://api.openai.com/v1/realtime/calls")
            .header("Authorization", "Bearer $clientSecret")
            .post(sdp.toRequestBody("application/sdp".toMediaType()))
            .build()
        http.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                fail("ارتباط با سرویس صوتی برقرار نشد: ${e.message}")
            }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    val answer = it.body?.string().orEmpty()
                    if (!it.isSuccessful || answer.isBlank()) {
                        fail("سرویس صوتی پاسخ نداد (HTTP ${it.code})")
                        return
                    }
                    val remote = SessionDescription(SessionDescription.Type.ANSWER, answer)
                    peer?.setRemoteDescription(object : SdpObserver {
                        override fun onCreateSuccess(value: SessionDescription?) = Unit
                        override fun onSetSuccess() { postStatus("🟢 اتصال زنده برقرار شد؛ سلام داداش!") }
                        override fun onCreateFailure(error: String?) = fail("پاسخ صوتی نامعتبر بود: $error")
                        override fun onSetFailure(error: String?) = fail("تکمیل اتصال ناموفق بود: $error")
                    }, remote)
                }
            }
        })
    }

    private fun sendScreenFrame(jpeg: ByteArray) {
        if (stopped.get()) return
        val channel = dataChannel ?: return
        if (channel.state() != DataChannel.State.OPEN || channel.bufferedAmount() > 512_000L) return
        try {
            val encoded = Base64.encodeToString(jpeg, Base64.NO_WRAP)
            val content = JSONArray()
                .put(JSONObject()
                    .put("type", "input_text")
                    .put("text", "این تصویر فعلی صفحه بازی من است. کوتاه و فارسی بگو چه چیزی می‌بینی و اگر لازم است راهنمایی کن."))
                .put(JSONObject()
                    .put("type", "input_image")
                    .put("image_url", "data:image/jpeg;base64,$encoded")
                    .put("detail", "low"))
            val itemEvent = JSONObject()
                .put("type", "conversation.item.create")
                .put("item", JSONObject()
                    .put("type", "message")
                    .put("role", "user")
                    .put("content", content))
            val sent = channel.send(DataChannel.Buffer(
                ByteBuffer.wrap(itemEvent.toString().toByteArray(Charsets.UTF_8)), false
            ))
            if (!sent) return
            val responseEvent = JSONObject()
                .put("type", "response.create")
                .put("response", JSONObject().put("output_modalities", JSONArray().put("audio")))
            channel.send(DataChannel.Buffer(
                ByteBuffer.wrap(responseEvent.toString().toByteArray(Charsets.UTF_8)), false
            ))
        } catch (_: Exception) {
            // A dropped frame is harmless; the next approved frame can be sent.
        }
    }

    private fun handleEvent(raw: String) {
        try {
            val event = JSONObject(raw)
            when (val type = event.optString("type")) {
                "conversation.item.input_audio_transcription.completed" -> {
                    val text = event.optString("transcript")
                    if (text.isNotBlank()) postTranscript(false, text)
                }
                "response.output_audio_transcript.delta" -> {
                    val text = event.optString("delta")
                    if (text.isNotBlank()) postTranscript(true, text)
                }
                "error" -> {
                    val message = event.optJSONObject("error")?.optString("message").orEmpty()
                    if (message.isNotBlank()) postStatus("خطای گفت‌وگوی زنده: $message")
                }
                "session.created" -> postStatus("🟢 نشست صوتی داش امیر ساخته شد.")
                else -> Unit
            }
        } catch (_: Exception) { }
    }

    private fun fail(message: String) {
        main.post {
            if (!stopped.get()) {
                listener.onStatus(message)
                stop()
            }
        }
    }

    private fun postStatus(message: String) = main.post {
        if (!stopped.get()) listener.onStatus(message)
    }

    private fun postTranscript(isAssistant: Boolean, text: String) = main.post {
        if (!stopped.get()) listener.onTranscript(isAssistant, text)
    }

    fun stop() {
        if (!stopped.compareAndSet(false, true)) return
        main.removeCallbacksAndMessages(null)
        ScreenFrameBus.setConsumer(null)
        try { dataChannel?.unregisterObserver() } catch (_: Exception) { }
        try { dataChannel?.close() } catch (_: Exception) { }
        try { peer?.close() } catch (_: Exception) { }
        try { peer?.dispose() } catch (_: Exception) { }
        try { localAudioTrack?.setEnabled(false) } catch (_: Exception) { }
        try { localAudioTrack?.dispose() } catch (_: Exception) { }
        try { audioSource?.dispose() } catch (_: Exception) { }
        try { factory?.dispose() } catch (_: Exception) { }
        try { audioModule?.release() } catch (_: Exception) { }
        dataChannel = null
        peer = null
        localAudioTrack = null
        audioSource = null
        factory = null
        audioModule = null
    }
}
