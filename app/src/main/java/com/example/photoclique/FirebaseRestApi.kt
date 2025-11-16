package com.example.photoclique

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GetTokenResult
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// -------------------------------
// Retrofit Service for Firebase RD
// -------------------------------
interface FirebaseRestService {

    // ----- Albums -----
    @PUT("Albums/{albumId}.json")
    suspend fun putAlbum(
        @Path("albumId") albumId: String,
        @Body album: Album
    )

    @GET("Albums.json")
    suspend fun listOwnerAlbums(
        @Query("orderBy") orderBy: String = "\"ownerUserEmail\"",
        @Query("equalTo") equalToQuoted: String
    ): Map<String, Album>?

    @GET("Albums.json")
    suspend fun findByJoinCode(
        @Query("orderBy") orderBy: String = "\"joinCode\"",
        @Query("equalTo") equalToQuoted: String
    ): Map<String, Album>?

    @GET("Albums/{albumId}.json")
    suspend fun getAlbum(@Path("albumId") albumId: String): Album?

    // ----- Images -----
    @PUT("AlbumImages/{albumId}/{imageId}.json")
    suspend fun putImage(
        @Path("albumId") albumId: String,
        @Path("imageId") imageId: String,
        @Body image: AlbumImage
    )

    @GET("AlbumImages/{albumId}.json")
    suspend fun listImages(@Path("albumId") albumId: String): Map<String, AlbumImage>?

    @DELETE("AlbumImages/{albumId}/{imageId}.json")
    suspend fun deleteImage(
        @Path("albumId") albumId: String,
        @Path("imageId") imageId: String
    )

    // ----- Activity -----
    @PUT("AlbumActivity/{albumId}/{eventId}.json")
    suspend fun putActivity(
        @Path("albumId") albumId: String,
        @Path("eventId") eventId: String,
        @Body event: AlbumActivityEvent
    )

    @GET("AlbumActivity/{albumId}.json")
    suspend fun listActivity(
        @Path("albumId") albumId: String
    ): Map<String, AlbumActivityEvent>?

    // ----- Memberships -----
    @PUT("AlbumMembers/{albumId}/{uid}.json")
    suspend fun putAlbumMember(
        @Path("albumId") albumId: String,
        @Path("uid") uid: String,
        @Body member: AlbumMember
    )

    @PUT("UserMemberships/{uid}/{albumId}.json")
    suspend fun putUserMembership(
        @Path("uid") uid: String,
        @Path("albumId") albumId: String,
        @Body membership: UserMembership
    )

    @GET("UserMemberships/{uid}.json")
    suspend fun listMemberships(
        @Path("uid") uid: String
    ): Map<String, UserMembership>?
}


/**
 * Generic suspend await for Google Tasks without bringing in
 * kotlinx-coroutines-play-services.
 */
private suspend fun <T> Task<T>.awaitResult(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (!cont.isCompleted) cont.resume(result)
        }
        addOnFailureListener { e ->
            if (!cont.isCompleted) cont.resumeWithException(e)
        }
        addOnCanceledListener {
            if (!cont.isCompleted) cont.cancel()
        }
    }

/**
 * OkHttp Interceptor that appends ?auth=<ID_TOKEN> to every request if user is logged in.
 * Runs on OkHttp background thread, so runBlocking is safe here.
 */
private class AuthQueryParamInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()

        val token: String? = runBlocking {
            val user = FirebaseAuth.getInstance().currentUser
            if (user != null) {
                try {
                    val result: GetTokenResult = user.getIdToken(true).awaitResult()
                    result.token
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        }

        val newUrl = if (!token.isNullOrBlank()) {
            original.url.newBuilder().addQueryParameter("auth", token).build()
        } else {
            original.url
        }

        val newReq = original.newBuilder().url(newUrl).build()
        return chain.proceed(newReq)
    }
}

/**
 * Singleton that builds Retrofit against your Firebase Realtime Database.
 *
 * IMPORTANT:
 *   By default this points at a placeholder URL. Change it once via init(),
 *   or set baseUrl below to your actual instance and remove init() if you prefer.
 *
 *   Examples:
 *   - https://your-project-id-default-rtdb.firebaseio.com/
 *   - https://your-project-id.asia-southeast1.firebasedatabase.app/
 */
object FirebaseRestApi {

    @Volatile
    private var baseUrl: String = "https://photoclique-4ad78-default-rtdb.firebaseio.com/"

    /**
     * Call this once at app startup if you want to set/override the DB host.
     * Example: FirebaseRestApi.init("your-project-id-default-rtdb")
     */
    fun init(databaseName: String) {
        baseUrl = "https://$databaseName.firebaseio.com/"
        // Force rebuild next time service is accessed
        _service = null
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(AuthQueryParamInterceptor())
            .build()
    }

    @Volatile
    private var _service: FirebaseRestService? = null

    val service: FirebaseRestService
        get() {
            var s = _service
            if (s == null) {
                synchronized(this) {
                    s = _service
                    if (s == null) {
                        s = Retrofit.Builder()
                            .baseUrl(baseUrl.ensureSlash())
                            .addConverterFactory(GsonConverterFactory.create())
                            .client(client)
                            .build()
                            .create(FirebaseRestService::class.java)
                        _service = s
                    }
                }
            }
            return s!!
        }

    private fun String.ensureSlash(): String =
        if (endsWith("/")) this else "$this/"
}
