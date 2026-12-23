package io.github.enerccio.nomd.client

import kotlinx.serialization.Serializable

/** What the app has to call the server: an API key the user made, or the OAuth pair of a device login. */
@Serializable
data class Credentials(
    /** An API key the user made in the server's settings: used as it is. */
    val token: String? = null,
    /** The OAuth access token, short lived. */
    val accessToken: String? = null,
    /** The OAuth refresh token; each use gives a new pair. */
    val refreshToken: String? = null,
    /** When the access token ends (milliseconds of the epoch). */
    val accessExpires: Long? = null,
) {
    /** The `Authorization` header, null for none. */
    val authorization: String? get() = (token ?: accessToken)?.let { "Bearer $it" }

    override fun toString(): String =
        "Credentials(token=${token != null}, access=${accessToken != null}, refresh=${refreshToken != null}, expires=$accessExpires)"
}

/** Where the credentials are kept: encrypted by a key of the Android Keystore on the phone, memory in tests. */
interface CredentialStore {
    fun load(): Credentials
    fun save(credentials: Credentials)

    /** Why the last [save] failed, null when it did not. */
    val saveFailure: String? get() = null
}

class MemoryCredentialStore(private var credentials: Credentials = Credentials()) : CredentialStore {
    @Synchronized override fun load(): Credentials = credentials

    @Synchronized override fun save(credentials: Credentials) {
        this.credentials = credentials
    }
}
