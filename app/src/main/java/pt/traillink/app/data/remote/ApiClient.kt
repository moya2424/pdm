package pt.traillink.app.data.remote

import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import pt.traillink.app.BuildConfig
import pt.traillink.app.data.local.AppPreferences
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Builds the Retrofit API for the configured gateway. The instance is rebuilt when
 * the address changes in Definições (Retrofit's base URL is fixed per instance), and
 * the OkHttp client is shared between rebuilds.
 */
class ApiClient(
    private val preferences: AppPreferences,
    private val json: Json,
) {
    private val logging = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) {
            HttpLoggingInterceptor.Level.BASIC
        } else {
            HttpLoggingInterceptor.Level.NONE
        }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(preferences))
            .addInterceptor(logging)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private var cachedBaseUrl: String? = null
    private var cachedApi: TrailLinkApi? = null

    @Synchronized
    fun api(): TrailLinkApi {
        val baseUrl = preferences.apiBase.value
        val existing = cachedApi
        if (existing != null && cachedBaseUrl == baseUrl) return existing

        val api = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(TrailLinkApi::class.java)
        cachedBaseUrl = baseUrl
        cachedApi = api
        return api
    }

    /**
     * Adds the session token. When the server answers 401 to a request that carried
     * the token, the token is no longer valid (expired, or the server secret changed):
     * the session is closed so the app asks the user to sign in again.
     */
    private class AuthInterceptor(
        private val preferences: AppPreferences,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val token = preferences.token()
            if (token.isNullOrBlank()) return chain.proceed(chain.request())
            val response = chain.proceed(
                chain.request().newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build(),
            )
            if (response.code == 401) preferences.expireSession(token)
            return response
        }
    }
}
