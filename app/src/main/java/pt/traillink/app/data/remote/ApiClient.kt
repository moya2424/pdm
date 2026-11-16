package pt.traillink.app.data.remote

import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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

    private var cachedClient: OkHttpClient? = null
    private var cachedBaseUrl: String? = null
    private var cachedApi: TrailLinkApi? = null

    fun api(): TrailLinkApi {
        val baseUrl = preferences.apiBase.value
        val existing = cachedApi
        if (existing != null && cachedBaseUrl == baseUrl) return existing

        val client = cachedClient ?: OkHttpClient.Builder()
            .addInterceptor(BaseUrlInterceptor(preferences))
            .addInterceptor(AuthInterceptor(preferences))
            .addInterceptor(logging)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
            .also { cachedClient = it }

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

    private class AuthInterceptor(
        private val preferences: AppPreferences,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val token = preferences.token()
            val request = if (token.isNullOrBlank()) {
                chain.request()
            } else {
                chain.request().newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            }
            return chain.proceed(request)
        }
    }

    /**
     * Retrofit's base URL is fixed at construction time. This interceptor makes the
     * gateway address configurable at runtime (useful when moving between emulator,
     * laptop IP and a deployed server) without rebuilding the Retrofit instance.
     */
    private class BaseUrlInterceptor(
        private val preferences: AppPreferences,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val configured = preferences.apiBase.value.toHttpUrlOrNull() ?: return chain.proceed(chain.request())
            val original = chain.request().url
            val rewritten = original.newBuilder()
                .scheme(configured.scheme)
                .host(configured.host)
                .port(configured.port)
                .build()
            return chain.proceed(chain.request().newBuilder().url(rewritten).build())
        }
    }
}
