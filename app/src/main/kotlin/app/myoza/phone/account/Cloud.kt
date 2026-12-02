package app.myoza.phone.account

import app.myoza.domain.compat.Compat
import app.myoza.domain.compat.decodeLenient
import android.content.Context
import android.provider.Settings
import android.util.Base64
import android.util.Log
import app.myoza.data.backup.BackupV1
import app.myoza.domain.MyozaJson
import app.myoza.phone.AppContainer
import app.myoza.phone.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.serializer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Firebase (Auth + Firestore) wrapper. Configured from BuildConfig; when a build has no project
 * configured the app runs in local-account mode and nothing here is used.
 *
 * Cloud data layout (one user = one tree, protected by `firestore.rules`):
 *   users/{uid}                    profile summary {email, name, updatedAt}
 *   users/{uid}/backup/meta        {updatedAt, deviceId, parts, bytes, appVersion}
 *   users/{uid}/backup/p{n}        {d: base64(gzip(json))} — the same format as a local backup, minus device-only keys
 *   feedback/{id}                  user suggestions (create-only for users; read by the developer)
 */
object Cloud {
    val configured: Boolean get() = BuildConfig.FIREBASE_PROJECT_ID.isNotBlank()
    val usingEmulator: Boolean get() = BuildConfig.FIREBASE_EMULATOR_HOST.isNotBlank()

    @Volatile private var app: FirebaseApp? = null

    fun init(ctx: Context): FirebaseApp? {
        if (!configured) return null
        app?.let { return it }
        synchronized(this) {
            app?.let { return it }
            val opts = FirebaseOptions.Builder()
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .build()
            val a = FirebaseApp.getApps(ctx).firstOrNull() ?: FirebaseApp.initializeApp(ctx, opts)
            if (usingEmulator) {
                runCatching { FirebaseAuth.getInstance(a).useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 9099) }.onFailure { Log.w(TAG, "Auth emulator: ${it.message}") }
                runCatching { FirebaseFirestore.getInstance(a).useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 8080) }.onFailure { Log.w(TAG, "Firestore emulator: ${it.message}") }
                Log.i(TAG, "Firebase ${BuildConfig.FIREBASE_PROJECT_ID} via emulator ${BuildConfig.FIREBASE_EMULATOR_HOST}")
            }
            app = a
            return a
        }
    }

    private fun auth(ctx: Context) = FirebaseAuth.getInstance(init(ctx)!!)
    private fun db(ctx: Context) = FirebaseFirestore.getInstance(init(ctx)!!)

    class AuthError(val kind: Kind, message: String) : Exception(message) { enum class Kind { OFFLINE, BAD_CREDENTIALS, EMAIL_IN_USE, WEAK_PASSWORD, INVALID_EMAIL, CANCELLED, OTHER } }

    private fun mapError(e: Throwable): AuthError {
        val code = (e as? FirebaseAuthException)?.errorCode.orEmpty()
        val kind = when {
            e is com.google.firebase.FirebaseNetworkException || e.cause is java.io.IOException -> AuthError.Kind.OFFLINE
            code in setOf("ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS") -> AuthError.Kind.BAD_CREDENTIALS
            code == "ERROR_EMAIL_ALREADY_IN_USE" -> AuthError.Kind.EMAIL_IN_USE
            code == "ERROR_WEAK_PASSWORD" -> AuthError.Kind.WEAK_PASSWORD
            code == "ERROR_INVALID_EMAIL" -> AuthError.Kind.INVALID_EMAIL
            else -> AuthError.Kind.OTHER
        }
        return AuthError(kind, e.message ?: code)
    }

    suspend fun signUp(ctx: Context, name: String, email: String, password: String): Accounts.Account = try {
        val r = withTimeout(30_000) { auth(ctx).createUserWithEmailAndPassword(email.trim(), password).await() }
        val u = r.user!!
        runCatching { u.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await() }
        runCatching { db(ctx).collection("users").document(u.uid).set(mapOf("email" to u.email, "name" to name.trim(), "createdAt" to FieldValue.serverTimestamp())).await() }
        Accounts.Account(u.uid, u.email.orEmpty(), name.trim(), cloud = true)
    } catch (e: Exception) { throw if (e is kotlinx.coroutines.TimeoutCancellationException) AuthError(AuthError.Kind.OFFLINE, "timeout") else mapError(e) }

    suspend fun signIn(ctx: Context, email: String, password: String): Accounts.Account = try {
        val u = withTimeout(30_000) { auth(ctx).signInWithEmailAndPassword(email.trim(), password).await() }.user!!
        Accounts.Account(u.uid, u.email.orEmpty(), u.displayName.orEmpty(), cloud = true)
    } catch (e: Exception) { throw if (e is kotlinx.coroutines.TimeoutCancellationException) AuthError(AuthError.Kind.OFFLINE, "timeout") else mapError(e) }

    val googleAvailable get() = configured && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    /**
     * Sign in (or up) with Google through Android's Credential Manager; Firebase verifies the Google ID token.
     * Returns the account and whether it was created just now.
     */
    suspend fun signInWithGoogle(activity: android.app.Activity): Pair<Accounts.Account, Boolean> = try {
        val option = com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val res = androidx.credentials.CredentialManager.create(activity).getCredential(activity, androidx.credentials.GetCredentialRequest(listOf(option)))
        val token = com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(res.credential.data).idToken
        val r = withTimeout(30_000) { auth(activity).signInWithCredential(com.google.firebase.auth.GoogleAuthProvider.getCredential(token, null)).await() }
        val u = r.user!!
        val isNew = r.additionalUserInfo?.isNewUser == true
        if (isNew) runCatching { db(activity).collection("users").document(u.uid).set(mapOf("email" to u.email, "name" to u.displayName, "createdAt" to FieldValue.serverTimestamp())).await() }
        Accounts.Account(u.uid, u.email.orEmpty(), u.displayName.orEmpty(), cloud = true) to isNew
    } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
        throw AuthError(AuthError.Kind.CANCELLED, "cancelled")
    } catch (e: Exception) { throw if (e is kotlinx.coroutines.TimeoutCancellationException) AuthError(AuthError.Kind.OFFLINE, "timeout") else if (e is AuthError) e else mapError(e) }

    suspend fun sendPasswordReset(ctx: Context, email: String) = try { withTimeout(30_000) { auth(ctx).sendPasswordResetEmail(email.trim()).await() }; Unit } catch (e: Exception) { throw mapError(e) }

    fun signOut(ctx: Context) { if (configured) runCatching { auth(ctx).signOut() } }

    /** Firebase keeps the session on the device; this is only null if the user signed out or was deleted. */
    fun currentUid(ctx: Context): String? = if (configured) runCatching { auth(ctx).currentUser?.uid }.getOrNull() else null

    /** Deletes cloud data and the login (needs a recent sign-in; Firebase may ask to sign in again). */
    suspend fun deleteAccount(ctx: Context) {
        val u = auth(ctx).currentUser ?: return
        // Myoza servers first (needs the still-valid ID token): share links deleted, usage/purchase records unlinked.
        runCatching { MyozaApi.call("DELETE", "/v1/me") }
        val d = db(ctx)
        val backup = d.collection("users").document(u.uid).collection("backup").get().await()
        backup.documents.forEach { it.reference.delete().await() }
        d.collection("users").document(u.uid).delete().await()
        u.delete().await()
    }

    // ----------------------------------------------------------------------------------------- sync

    private val syncLock = Mutex()
    private const val PART_CHARS = 700_000
    private val deviceOnlyPrefixes = listOf("secret.", "cloud.", "ai.lineup.", "ai.families.", "onboarding.draft")

    data class SyncResult(val uploadedBytes: Int, val pulled: Boolean)

    /**
     * Two-way sync: if the cloud copy is newer than our last sync (another phone), merge it in first
     * (events are append-only with unique ids, settings keep the newest value), then upload our state.
     */
    suspend fun sync(c: AppContainer): SyncResult = syncLock.withLock {
        val ctx = c.appContext
        val uid = c.accounts.active?.takeIf { it.cloud }?.uid ?: return SyncResult(0, false)
        if (currentUid(ctx) != uid) error("Signed out of the cloud account")
        val ref = db(ctx).collection("users").document(uid).collection("backup")
        val lastSync = c.kv.get(K_LAST_SYNC, Long.serializer()) ?: 0L
        val meta = withTimeout(30_000) { ref.document("meta").get(Source.SERVER).await() }
        var pulled = false
        val remoteAt = meta.getLong("updatedAt") ?: 0L
        // Pull whenever the cloud copy is newer than what this install last synced (another phone, or this
        // phone after a reinstall / sign-in). Our own uploads set lastSync = their timestamp, so no re-pull.
        if (meta.exists() && remoteAt > lastSync) {
            val parts = (meta.getLong("parts") ?: 0L).toInt()
            val sb = StringBuilder()
            for (i in 0 until parts) sb.append(withTimeout(30_000) { ref.document("p$i").get(Source.SERVER).await() }.getString("d").orEmpty())
            val b64 = sb.toString()
            val json = gunzip(Base64.decode(b64, Base64.NO_WRAP))
            val (_, sessions) = c.backup.import(json, preferNewer = true)
            sessions.forEach { c.sessions.refresh(it) }
            pulled = true
        }
        // A newer Myoza version wrote this backup: take what this build understands, but never overwrite it (that would
        // drop whatever the newer version added). Backing up resumes once this install is updated.
        val remoteData = (meta.getLong("dataVersion") ?: 1L).toInt()
        if (meta.exists() && !Compat.canOverwrite(remoteData)) {
            c.kv.putString(K_CLOUD_NEWER, meta.getString("appVersion") ?: "?")
            Log.w(TAG, "Cloud backup written by data version $remoteData (> ${Compat.DATA_VERSION}); read-only until updated")
            return SyncResult(0, pulled)
        }
        if (c.kv.getString(K_CLOUD_NEWER).orEmpty().isNotEmpty()) c.kv.putString(K_CLOUD_NEWER, "")
        val local = MyozaJson.decodeLenient(BackupV1.serializer(), c.backup.export())
        // Safety net: never replace a real cloud backup with an (almost) empty phone.
        val remoteBytes = meta.getLong("bytes") ?: 0L
        if (!pulled && meta.exists() && remoteAt > lastSync && local.events.isEmpty() && local.programmeVersions.isEmpty() && remoteBytes > 1000) error("Refusing to overwrite cloud backup with empty data")
        val filtered = local.copy(kv = local.kv.filter { r -> deviceOnlyPrefixes.none { r.key.startsWith(it) } })
        val bytes = gzip(MyozaJson.encodeToString(BackupV1.serializer(), filtered))
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val chunks = b64.chunked(PART_CHARS)
        val now = System.currentTimeMillis()
        val batch = db(ctx).batch()
        chunks.forEachIndexed { i, ch -> batch.set(ref.document("p$i"), mapOf("d" to ch)) }
        val oldParts = (meta.getLong("parts") ?: 0L).toInt()
        for (i in chunks.size until oldParts) batch.delete(ref.document("p$i"))
        batch.set(ref.document("meta"), mapOf("updatedAt" to now, "deviceId" to deviceId(ctx), "parts" to chunks.size, "bytes" to bytes.size, "appVersion" to BuildConfig.VERSION_NAME, "appBuild" to BuildConfig.VERSION_CODE, "dataVersion" to Compat.DATA_VERSION))
        batch.set(db(ctx).collection("users").document(uid), mapOf("updatedAt" to now, "email" to c.accounts.active?.email, "name" to c.accounts.active?.displayName), com.google.firebase.firestore.SetOptions.merge())
        withTimeout(60_000) { batch.commit().await() }
        c.kv.put(K_LAST_SYNC, Long.serializer(), now)
        Log.i(TAG, "Synced ${bytes.size} bytes in ${chunks.size} part(s); pulled=$pulled")
        SyncResult(bytes.size, pulled)
    }

    /** Feedback goes to a create-only collection the developer reads (see scripts/feedback_digest.py). */
    suspend fun sendFeedback(c: AppContainer, doc: Map<String, Any?>) {
        val uid = currentUid(c.appContext) ?: error("Not signed in")
        withTimeout(30_000) { db(c.appContext).collection("feedback").document(doc["id"] as String).set(doc + ("uid" to uid) + ("receivedAt" to FieldValue.serverTimestamp())).await() }
    }

    suspend fun lastSync(c: AppContainer): Long? = c.kv.get(K_LAST_SYNC, Long.serializer())

    fun deviceId(ctx: Context): String = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"

    private fun gzip(s: String): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(s.toByteArray()) } }.toByteArray()
    private fun gunzip(b: ByteArray): String = GZIPInputStream(ByteArrayInputStream(b)).use { it.readBytes().decodeToString() }

    private const val K_LAST_SYNC = "cloud.lastSync"
    /** Non-empty (the newer app version) while the cloud copy was written by a newer Myoza and this install may not overwrite it. */
    const val K_CLOUD_NEWER = "compat.cloudNewer"
    const val TAG = "MyozaCloud"
}
