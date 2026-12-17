package com.example.data.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

interface SmartHomeApiService {

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api/v1/auth/change-password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): Response<GenericMessageResponse>

    @POST("api/v1/auth/logout")
    suspend fun logout(): Response<GenericMessageResponse>

    @GET("api/v1/auth/me")
    suspend fun getCurrentUser(): Response<UserDto>

    // Users (Admin only on server)
    @GET("api/v1/users")
    suspend fun listUsers(): Response<List<UserDto>>

    @POST("api/v1/users")
    suspend fun createUser(@Body request: CreateUserRequest): Response<UserDto>

    @PUT("api/v1/users/{userId}")
    suspend fun updateUser(
        @Path("userId") userId: Int,
        @Body request: UpdateUserRequest
    ): Response<UserDto>

    @DELETE("api/v1/users/{userId}")
    suspend fun deleteUser(@Path("userId") userId: Int): Response<GenericMessageResponse>

    // Sensors
    @GET("api/v1/sensors")
    suspend fun getSensors(): Response<SensorsSnapshotDto>

    @PATCH("api/v1/sensors/{sensorId}/monitoring")
    suspend fun setSensorMonitoring(
        @Path("sensorId") sensorId: String,
        @Body request: SensorMonitoringUpdateRequest
    ): Response<GenericMessageResponse>

    // Devices
    @GET("api/v1/devices")
    suspend fun getDevices(): Response<List<DeviceStatusDto>>

    @POST("api/v1/devices/{deviceId}/command")
    suspend fun sendDeviceCommand(
        @Path("deviceId") deviceId: String,
        @Body request: DeviceCommandRequest
    ): Response<DeviceCommandResponse>

    // Alarms
    @GET("api/v1/alarms")
    suspend fun getAlarms(): Response<List<AlarmDto>>

    @POST("api/v1/alarms/{alarmId}/acknowledge")
    suspend fun acknowledgeAlarm(@Path("alarmId") alarmId: String): Response<AlarmDto>

    // System health & audit logs
    @GET("api/v1/system/health")
    suspend fun getSystemHealth(): Response<SystemHealthDto>

    @GET("api/v1/audit/logs")
    suspend fun getAuditLogs(): Response<List<AuditLogDto>>
}

class SmartHomeApiFactory {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun createOkHttpClient(tokenProvider: () -> String?): OkHttpClient {
        val authInterceptor = Interceptor { chain ->
            val token = tokenProvider()
            val builder = chain.request().newBuilder()
                .header("Accept", "application/json")
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }
        return OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun createService(baseUrl: String, tokenProvider: () -> String?): SmartHomeApiService {
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(createOkHttpClient(tokenProvider))
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SmartHomeApiService::class.java)
    }
}
