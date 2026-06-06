package com.lynx.mobile.data

data class User(
    val uuid: String,
    val email: String,
    val first_name: String? = null,
    val last_name: String? = null,
    val username: String? = null,
    val display_name: String? = null,
)

fun User.displayLabel(): String {
    display_name?.takeIf { it.isNotBlank() }?.let { return it }
    val fullName = listOfNotNull(
        first_name?.trim()?.takeIf { it.isNotEmpty() },
        last_name?.trim()?.takeIf { it.isNotEmpty() },
    ).joinToString(" ")
    if (fullName.isNotBlank()) return fullName
    username?.takeIf { it.isNotBlank() }?.let { return "@$it" }
    return email
}

data class AuthResponse(
    val token: String,
    val user: User,
)

data class LoginRequest(val email: String, val password: String)

data class RegisterRequest(
    val email: String,
    val first_name: String,
    val last_name: String,
    val username: String,
    val password: String,
    val password_confirm: String,
)

data class Channel(
    val uuid: String,
    val name: String,
    val description: String?,
    val created_by: String,
    val default_language: String,
    val created_at: String,
)

data class CreateChannelRequest(
    val name: String,
    val description: String? = null,
    val member_uuids: List<String> = emptyList(),
)

data class InviteMembersRequest(val user_uuids: List<String>)

data class ChannelMember(
    val user_uuid: String,
    val display_name: String,
    val email: String,
    val role: String,
    val joined_at: String,
)

data class DirectChannelRequest(val user_uuid: String)

data class Transcript(val source_language: String, val text: String)

data class Translation(val target_language: String, val text: String)

data class VoiceMessage(
    val uuid: String,
    val channel_uuid: String,
    val sender_uuid: String,
    val duration_ms: Int?,
    val status: String,
    val audio_url: String?,
    val audio_expired: Boolean,
    val expires_at: String?,
    val transcript: Transcript?,
    val translation: Translation?,
    val created_at: String,
)

data class LiveKitTokenResponse(
    val token: String,
    val url: String,
    val room_name: String,
)

data class StartRecordingResponse(val uuid: String)

data class FinalizeRecordingRequest(
    val message_uuid: String,
    val audio_base64: String,
    val duration_ms: Int,
)
