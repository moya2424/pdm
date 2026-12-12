package pt.traillink.app.data.local

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import pt.traillink.app.domain.model.User
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * What the device remembers to let a user sign in again without network: a salted
 * PBKDF2 hash of the password (never the password itself) and the signed token the
 * server issued at the last online login. No password ships inside the app any more,
 * so offline login only works for accounts that already signed in on this device.
 */
@Serializable
data class OfflineCredential(
    val userId: String,
    val username: String,
    val salt: String,
    val hash: String,
    /** Encrypted with [SecureStrings]. */
    val token: String,
    val user: User,
)

object OfflineCredentials {
    private const val ITERATIONS = 20_000
    private const val KEY_BITS = 256
    private val random = SecureRandom()

    fun create(user: User, password: String, encryptedToken: String): OfflineCredential {
        val salt = ByteArray(16).also(random::nextBytes)
        return OfflineCredential(
            userId = user.id,
            username = user.username,
            salt = Base64.getEncoder().encodeToString(salt),
            hash = hash(password, salt),
            token = encryptedToken,
            user = user,
        )
    }

    fun matches(credential: OfflineCredential, password: String): Boolean {
        val salt = runCatching { Base64.getDecoder().decode(credential.salt) }.getOrNull() ?: return false
        return MessageDigest.isEqual(hash(password, salt).toByteArray(), credential.hash.toByteArray())
    }

    private fun hash(password: String, salt: ByteArray): String {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return Base64.getEncoder().encodeToString(bytes)
    }

    /**
     * Signed tokens look like `payload.signature`; tokens from older versions of the
     * app (a bare base64 payload) are no longer accepted by the server.
     */
    fun isSignedToken(token: String): Boolean = token.count { it == '.' } == 1

    /** Expiry (seconds since epoch) read from the token payload, or null if unknown. */
    fun expiresAt(token: String, json: Json): Long? = runCatching {
        val payload = token.substringBefore('.')
        val decoded = String(Base64.getUrlDecoder().decode(payload), Charsets.UTF_8)
        json.parseToJsonElement(decoded).jsonObject["exp"]?.jsonPrimitive?.longOrNull
    }.getOrNull()

    fun isExpired(token: String, json: Json, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt(token, json) ?: return false
        return exp * 1000 < nowMillis
    }
}
