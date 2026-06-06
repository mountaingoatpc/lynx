package com.lynx.mobile.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lynx.mobile.data.ApiClient
import com.lynx.mobile.data.Channel
import com.lynx.mobile.data.ChannelMember
import com.lynx.mobile.data.CreateChannelRequest
import com.lynx.mobile.data.DirectChannelRequest
import com.lynx.mobile.data.InviteMembersRequest
import com.lynx.mobile.data.PreferencesRepository
import com.lynx.mobile.data.User
import com.lynx.mobile.data.VoiceMessage
import com.lynx.mobile.data.displayLabel
import com.lynx.mobile.voice.VoiceRoomManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LynxViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesRepository(application)
    private var apiClient = ApiClient(PreferencesRepository.DEFAULT_SERVER)

    val serverUrl = prefs.serverUrl.stateIn(viewModelScope, SharingStarted.Eagerly, PreferencesRepository.DEFAULT_SERVER)
    val authToken = prefs.authToken.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _user = MutableStateFlow<User?>(null)
    val user: StateFlow<User?> = _user

    private val _channels = MutableStateFlow<List<Channel>>(emptyList())
    val channels: StateFlow<List<Channel>> = _channels

    private val _users = MutableStateFlow<List<User>>(emptyList())
    val users: StateFlow<List<User>> = _users

    private val _searchResults = MutableStateFlow<List<User>>(emptyList())
    val searchResults: StateFlow<List<User>> = _searchResults

    private val _channelMembers = MutableStateFlow<List<ChannelMember>>(emptyList())
    val channelMembers: StateFlow<List<ChannelMember>> = _channelMembers

    private val _messages = MutableStateFlow<List<VoiceMessage>>(emptyList())
    val messages: StateFlow<List<VoiceMessage>> = _messages

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _selectedChannel = MutableStateFlow<Channel?>(null)
    val selectedChannel: StateFlow<Channel?> = _selectedChannel

    private val _isInitializing = MutableStateFlow(true)
    val isInitializing: StateFlow<Boolean> = _isInitializing

    private val _voiceConnected = MutableStateFlow(false)
    val voiceConnected: StateFlow<Boolean> = _voiceConnected

    private val _voiceTransmitting = MutableStateFlow(false)
    val voiceTransmitting: StateFlow<Boolean> = _voiceTransmitting

    private val _voiceActiveSpeakers = MutableStateFlow<List<String>>(emptyList())
    val voiceActiveSpeakers: StateFlow<List<String>> = _voiceActiveSpeakers

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError

    private var voiceManager: VoiceRoomManager? = null
    private var voiceFlowJobs: List<Job> = emptyList()
    private var messagePollJob: Job? = null

    val publicChannels: List<Channel>
        get() = _channels.value.filter { it.description != "direct" }

    init {
        viewModelScope.launch {
            try {
                val url = prefs.serverUrl.first()
                val token = prefs.authToken.first()
                apiClient.update(url, token)
                if (token != null) {
                    try {
                        _user.value = apiClient.api().getMe()
                        refreshWorkspace()
                    } catch (e: Exception) {
                        prefs.setAuthToken(null)
                        apiClient.update(url, null)
                        _error.value = e.message ?: "Session expired — please log in again"
                    }
                }
            } finally {
                _isInitializing.value = false
            }
        }
    }

    fun setServerUrl(url: String) {
        viewModelScope.launch {
            prefs.setServerUrl(url)
            apiClient.update(url, authToken.value)
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun login(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            try {
                val response = apiClient.api().login(com.lynx.mobile.data.LoginRequest(email, password))
                prefs.setAuthToken(response.token)
                apiClient.update(serverUrl.value, response.token)
                _user.value = response.user
                refreshWorkspace()
                onSuccess()
            } catch (e: Exception) {
                _error.value = e.message ?: "Login failed"
            }
        }
    }

    fun register(
        email: String,
        password: String,
        passwordConfirm: String,
        firstName: String,
        lastName: String,
        username: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                if (password != passwordConfirm) {
                    _error.value = "Passwords do not match"
                    return@launch
                }
                val response = apiClient.api().register(
                    com.lynx.mobile.data.RegisterRequest(
                        email = email,
                        first_name = firstName.trim(),
                        last_name = lastName.trim(),
                        username = username.trim().lowercase(),
                        password = password,
                        password_confirm = passwordConfirm,
                    ),
                )
                prefs.setAuthToken(response.token)
                apiClient.update(serverUrl.value, response.token)
                _user.value = response.user
                refreshWorkspace()
                onSuccess()
            } catch (e: Exception) {
                _error.value = e.message ?: "Registration failed"
            }
        }
    }

    fun refreshProfile() {
        viewModelScope.launch {
            try {
                _user.value = apiClient.api().getMe()
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            prefs.setAuthToken(null)
            _user.value = null
            _channels.value = emptyList()
            _users.value = emptyList()
            _selectedChannel.value = null
            _messages.value = emptyList()
            resetVoiceState()
        }
    }

    private suspend fun resetVoiceState() {
        messagePollJob?.cancel()
        messagePollJob = null
        voiceFlowJobs.forEach { it.cancel() }
        voiceFlowJobs = emptyList()
        voiceManager?.disconnect()
        voiceManager = null
        _voiceConnected.value = false
        _voiceTransmitting.value = false
        _voiceActiveSpeakers.value = emptyList()
        _voiceError.value = null
    }

    private fun startMessagePolling(channelId: String) {
        messagePollJob?.cancel()
        messagePollJob = viewModelScope.launch {
            while (true) {
                delay(MESSAGE_POLL_INTERVAL_MS)
                try {
                    _messages.value = apiClient.api().getMessages(channelId)
                } catch (_: Exception) {
                    // Keep polling; avoid overwriting unrelated errors during background refresh.
                }
            }
        }
    }

    fun refreshWorkspace() {
        viewModelScope.launch {
            loadChannels()
            loadUsers()
        }
    }

    fun loadChannels() {
        viewModelScope.launch {
            try {
                _channels.value = apiClient.api().listChannels()
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun loadUsers() {
        viewModelScope.launch {
            try {
                _users.value = apiClient.api().listUsers()
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun createChannel(
        name: String,
        memberUuids: List<String> = emptyList(),
        onCreated: ((Channel) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            try {
                val channel = apiClient.api().createChannel(
                    CreateChannelRequest(name = name, member_uuids = memberUuids),
                )
                loadChannels()
                selectChannel(channel)
                onCreated?.invoke(channel)
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            if (query.trim().length < 2) {
                _searchResults.value = emptyList()
                return@launch
            }
            try {
                _searchResults.value = apiClient.api().searchUsers(query.trim())
            } catch (e: Exception) {
                _searchResults.value = emptyList()
            }
        }
    }

    fun clearSearchResults() {
        _searchResults.value = emptyList()
    }

    fun loadMembers(channelId: String) {
        viewModelScope.launch {
            try {
                _channelMembers.value = apiClient.api().listMembers(channelId)
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun inviteMembers(channelId: String, userUuids: List<String>, onComplete: (() -> Unit)? = null) {
        viewModelScope.launch {
            try {
                apiClient.api().inviteMembers(channelId, InviteMembersRequest(userUuids))
                loadMembers(channelId)
                onComplete?.invoke()
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun removeMember(channelId: String, userUuid: String) {
        viewModelScope.launch {
            try {
                apiClient.api().removeMember(channelId, userUuid)
                loadMembers(channelId)
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun selectChannel(channel: Channel) {
        viewModelScope.launch {
            _selectedChannel.value = channel
            connectVoice(channel.uuid)
        }
    }

    fun selectChannelById(channelId: String) {
        if (_selectedChannel.value?.uuid == channelId && voiceManager != null) return
        viewModelScope.launch {
            _channels.value.find { it.uuid == channelId }?.let { _selectedChannel.value = it }
            connectVoice(channelId)
        }
    }

    private suspend fun connectVoice(channelId: String) {
        resetVoiceState()
        val manager = VoiceRoomManager(getApplication(), viewModelScope, apiClient)
        voiceManager = manager
        voiceFlowJobs = listOf(
            viewModelScope.launch { manager.connected.collect { _voiceConnected.value = it } },
            viewModelScope.launch { manager.isTransmitting.collect { _voiceTransmitting.value = it } },
            viewModelScope.launch { manager.activeSpeakers.collect { _voiceActiveSpeakers.value = it } },
            viewModelScope.launch { manager.error.collect { _voiceError.value = it } },
        )
        manager.connect(channelId)
        refreshMessages(channelId)
        startMessagePolling(channelId)
    }

    fun openDirectMessage(target: User, onReady: (Channel) -> Unit) {
        viewModelScope.launch {
            try {
                val channel = apiClient.api().openDirectChannel(DirectChannelRequest(target.uuid))
                loadChannels()
                selectChannel(channel)
                onReady(channel)
            } catch (e: Exception) {
                _error.value = e.message ?: "Could not open direct message"
            }
        }
    }

    fun leaveConversation() {
        viewModelScope.launch {
            resetVoiceState()
            _selectedChannel.value = null
            _messages.value = emptyList()
            _channelMembers.value = emptyList()
        }
    }

    fun refreshMessages(channelId: String) {
        viewModelScope.launch {
            try {
                _messages.value = apiClient.api().getMessages(channelId)
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun senderName(senderUuid: String): String {
        if (_user.value?.uuid == senderUuid) {
            return _user.value?.displayLabel() ?: "You"
        }
        _channelMembers.value.find { it.user_uuid == senderUuid }?.let { return it.display_name }
        return _users.value.find { it.uuid == senderUuid }?.display_name ?: "Member"
    }

    fun startPtt() {
        viewModelScope.launch { voiceManager?.startPtt() }
    }

    fun stopPtt() {
        viewModelScope.launch {
            voiceManager?.stopPtt()
            _selectedChannel.value?.uuid?.let { refreshMessages(it) }
        }
    }

    companion object {
        private const val MESSAGE_POLL_INTERVAL_MS = 5_000L
    }
}
