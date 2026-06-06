package com.lynx.mobile.data

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface LynxApi {
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    @GET("auth/me")
    suspend fun getMe(): User

    @GET("users")
    suspend fun listUsers(): List<User>

    @GET("users/search")
    suspend fun searchUsers(@Query("q") query: String, @Query("limit") limit: Int = 10): List<User>

    @GET("channels")
    suspend fun listChannels(): List<Channel>

    @POST("channels")
    suspend fun createChannel(@Body request: CreateChannelRequest): Channel

    @POST("channels/direct")
    suspend fun openDirectChannel(@Body request: DirectChannelRequest): Channel

    @GET("channels/{id}/members")
    suspend fun listMembers(@Path("id") channelId: String): List<ChannelMember>

    @POST("channels/{id}/members")
    suspend fun inviteMembers(
        @Path("id") channelId: String,
        @Body request: InviteMembersRequest,
    ): List<ChannelMember>

    @DELETE("channels/{id}/members/{userUuid}")
    suspend fun removeMember(
        @Path("id") channelId: String,
        @Path("userUuid") userUuid: String,
    )

    @POST("channels/{id}/join")
    suspend fun joinChannel(@Path("id") channelId: String): Channel

    @GET("channels/{id}/messages")
    suspend fun getMessages(@Path("id") channelId: String): List<VoiceMessage>

    @POST("channels/{id}/livekit-token")
    suspend fun getLiveKitToken(@Path("id") channelId: String): LiveKitTokenResponse

    @POST("channels/{id}/messages/start")
    suspend fun startRecording(@Path("id") channelId: String): VoiceMessage

    @POST("channels/{id}/messages/finalize")
    suspend fun finalizeRecording(
        @Path("id") channelId: String,
        @Body request: FinalizeRecordingRequest,
    ): VoiceMessage
}
