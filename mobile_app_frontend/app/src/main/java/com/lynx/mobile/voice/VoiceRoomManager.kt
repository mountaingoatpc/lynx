package com.lynx.mobile.voice

import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import com.lynx.mobile.VoiceService
import com.lynx.mobile.data.ApiClient
import com.lynx.mobile.data.FinalizeRecordingRequest
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class VoiceRoomManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val apiClient: ApiClient,
) {
    private var room: Room? = null
    private var eventsJob: Job? = null
    private var mediaRecorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var messageUuid: String? = null
    private var startTimeMs: Long = 0
    private var channelId: String? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _isTransmitting = MutableStateFlow(false)
    val isTransmitting: StateFlow<Boolean> = _isTransmitting

    private val _activeSpeakers = MutableStateFlow<List<String>>(emptyList())
    val activeSpeakers: StateFlow<List<String>> = _activeSpeakers

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    suspend fun connect(channelId: String) {
        disconnect()
        this.channelId = channelId
        _error.value = null
        try {
            val tokenResponse = apiClient.api().getLiveKitToken(channelId)
            val liveKitUrl = apiClient.liveKitWsUrl()
            Log.i(TAG, "Connecting to LiveKit at $liveKitUrl")

            val liveKitRoom = LiveKit.create(context)
            room = liveKitRoom

            eventsJob = scope.launch {
                liveKitRoom.events.collect { event ->
                    when (event) {
                        is RoomEvent.Connected -> {
                            _connected.value = true
                            _error.value = null
                            Log.i(TAG, "LiveKit connected")
                        }
                        is RoomEvent.Reconnected -> {
                            _connected.value = true
                            _error.value = null
                            Log.i(TAG, "LiveKit reconnected")
                        }
                        is RoomEvent.Disconnected -> {
                            _connected.value = false
                            Log.i(TAG, "LiveKit disconnected")
                        }
                        is RoomEvent.FailedToConnect -> {
                            _connected.value = false
                            _error.value = event.error.message ?: "Failed to connect to voice"
                            Log.e(TAG, "LiveKit connect failed", event.error)
                        }
                        is RoomEvent.DataReceived -> {
                            val text = event.data.decodeToString()
                            val name = participantName(event.participant)
                            if (text.contains("ptt_start")) {
                                addSpeaker(name)
                            } else if (text.contains("ptt_end")) {
                                removeSpeaker(name)
                            }
                        }
                        else -> {}
                    }
                }
            }

            liveKitRoom.connect(
                url = liveKitUrl,
                token = tokenResponse.token,
                options = ConnectOptions(),
            )
            liveKitRoom.localParticipant.setMicrophoneEnabled(false)
            _connected.value = true
            Log.i(TAG, "LiveKit connect() completed")
        } catch (e: Exception) {
            _connected.value = false
            _error.value = e.message ?: "Voice connection failed"
            Log.e(TAG, "Voice connect error", e)
        }
    }

    suspend fun startPtt() {
        val chId = channelId ?: return
        if (_isTransmitting.value) return
        _error.value = null

        try {
            context.startForegroundService(Intent(context, VoiceService::class.java))

            val message = apiClient.api().startRecording(chId)
            messageUuid = message.uuid
            startTimeMs = System.currentTimeMillis()

            val liveKitRoom = room ?: throw IllegalStateException("Not connected to voice room")
            liveKitRoom.localParticipant.setMicrophoneEnabled(true)

            recordingFile = File(context.cacheDir, "${message.uuid}.webm")
            mediaRecorder = MediaRecorder(context).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.WEBM)
                setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                setOutputFile(recordingFile!!.absolutePath)
                prepare()
                start()
            }

            liveKitRoom.localParticipant.publishData("{\"type\":\"ptt_start\"}".toByteArray())
            _isTransmitting.value = true
            localParticipantName()?.let { addSpeaker(it) }
        } catch (e: Exception) {
            _isTransmitting.value = false
            _error.value = e.message ?: "Failed to start talking"
            Log.e(TAG, "startPtt error", e)
            stopLocalRecording()
            context.stopService(Intent(context, VoiceService::class.java))
        }
    }

    suspend fun stopPtt() {
        val chId = channelId ?: return
        if (!_isTransmitting.value) return

        _isTransmitting.value = false
        localParticipantName()?.let { removeSpeaker(it) }
        try {
            val liveKitRoom = room
            liveKitRoom?.localParticipant?.setMicrophoneEnabled(false)
            liveKitRoom?.localParticipant?.publishData("{\"type\":\"ptt_end\"}".toByteArray())

            stopLocalRecording()

            val uuid = messageUuid
            val file = recordingFile
            if (uuid != null && file != null && file.exists() && file.length() > 0) {
                val bytes = file.readBytes()
                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val durationMs = (System.currentTimeMillis() - startTimeMs).toInt().coerceAtLeast(1)
                apiClient.api().finalizeRecording(
                    chId,
                    FinalizeRecordingRequest(uuid, base64, durationMs),
                )
                file.delete()
            }
        } catch (e: Exception) {
            _error.value = e.message ?: "Failed to save recording"
            Log.e(TAG, "stopPtt error", e)
        } finally {
            messageUuid = null
            recordingFile = null
            context.stopService(Intent(context, VoiceService::class.java))
        }
    }

    private fun participantName(participant: io.livekit.android.room.participant.Participant?): String {
        if (participant == null) return "Unknown"
        return participant.name?.takeIf { it.isNotBlank() }
            ?: participant.identity?.value
            ?: "Unknown"
    }

    private fun localParticipantName(): String? {
        return participantName(room?.localParticipant).takeIf { it != "Unknown" }
    }

    private fun addSpeaker(name: String) {
        if (name.isBlank() || _activeSpeakers.value.contains(name)) return
        _activeSpeakers.value = _activeSpeakers.value + name
    }

    private fun removeSpeaker(name: String) {
        _activeSpeakers.value = _activeSpeakers.value.filter { it != name }
    }

    private fun stopLocalRecording() {
        mediaRecorder?.apply {
            try {
                stop()
            } catch (_: Exception) {
            }
            release()
        }
        mediaRecorder = null
    }

    suspend fun disconnect() {
        if (_isTransmitting.value) {
            stopPtt()
        }
        eventsJob?.cancel()
        eventsJob = null
        room?.disconnect()
        room = null
        channelId = null
        _connected.value = false
        _activeSpeakers.value = emptyList()
    }

    companion object {
        private const val TAG = "VoiceRoomManager"
    }
}
