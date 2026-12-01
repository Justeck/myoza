package app.myoza.phone.account

import android.app.Activity
import android.content.Context
import android.content.Intent
import app.myoza.data.db.MyozaDatabase
import java.io.File

/**
 * Who is signed in on this phone. Stored in plain SharedPreferences (not the database), because it
 * decides *which* database to open: every account has its own file (`myoza-<uid>.db`), so several
 * people can use the same phone and signing out never mixes or deletes anyone's data.
 *
 * Signing in needs a connection once; after that the account stays signed in and the whole app works
 * offline until the user explicitly signs out.
 */
class Accounts(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("myoza_accounts", Context.MODE_PRIVATE)

    data class Account(val uid: String, val email: String, val displayName: String, val cloud: Boolean)

    val active: Account?
        get() {
            val uid = prefs.getString(K_UID, null) ?: return null
            return Account(uid, prefs.getString(K_EMAIL, "").orEmpty(), prefs.getString(K_NAME, "").orEmpty(), prefs.getBoolean(K_CLOUD, false))
        }

    /** Set after sign-in; the next start opens (and if needed adopts) that account's database. */
    fun activate(a: Account, isNewAccount: Boolean) {
        prefs.edit()
            .putString(K_UID, a.uid).putString(K_EMAIL, a.email).putString(K_NAME, a.displayName).putBoolean(K_CLOUD, a.cloud)
            .putBoolean(K_NEW, isNewAccount).putBoolean(K_NEEDS_RESTORE, a.cloud && !isNewAccount)
            .commit() // synchronous: the app restarts right after
        val known = prefs.getStringSet(K_KNOWN, emptySet())!!.toMutableSet().apply { add(a.uid) }
        prefs.edit().putStringSet(K_KNOWN, known).commit()
    }

    fun signOutLocally() { prefs.edit().remove(K_UID).remove(K_EMAIL).remove(K_NAME).remove(K_CLOUD).remove(K_NEW).remove(K_NEEDS_RESTORE).commit() }

    fun updateName(name: String) { prefs.edit().putString(K_NAME, name).apply() }

    /** True right after signing in to an existing cloud account on this phone: pull its data first. */
    var needsRestore: Boolean
        get() = prefs.getBoolean(K_NEEDS_RESTORE, false)
        set(v) { prefs.edit().putBoolean(K_NEEDS_RESTORE, v).commit() }

    val isNewAccount: Boolean get() = prefs.getBoolean(K_NEW, false)
    fun clearNewFlag() { prefs.edit().putBoolean(K_NEW, false).apply() }

    /**
     * Database file for the current state. Before accounts existed, everything lived in `myoza.db`;
     * the first account that signs in on this phone adopts that file (so existing users keep all data).
     */
    fun databaseName(): String {
        val uid = active?.uid ?: return if (legacyUnclaimed()) MyozaDatabase.NAME else "myoza-signed-out.db"
        val name = "myoza-$uid.db"
        if (!ctx.getDatabasePath(name).exists() && legacyUnclaimed()) adoptLegacy(name)
        return name
    }

    private fun legacyUnclaimed() = !prefs.getBoolean(K_LEGACY_CLAIMED, false) && ctx.getDatabasePath(MyozaDatabase.NAME).exists()

    private fun adoptLegacy(target: String) {
        val src = ctx.getDatabasePath(MyozaDatabase.NAME)
        val dst = ctx.getDatabasePath(target)
        for (suffix in listOf("", "-wal", "-shm", "-journal")) {
            val f = File(src.path + suffix)
            if (f.exists()) f.renameTo(File(dst.path + suffix))
        }
        prefs.edit().putBoolean(K_LEGACY_CLAIMED, true).putBoolean(K_NEEDS_RESTORE, false).putBoolean(K_NEW, false).commit()
    }

    /** Accounts that have signed in on this phone (their database files may still be here). */
    fun knownUids(): Set<String> = prefs.getStringSet(K_KNOWN, emptySet())!!.toSet()

    /**
     * Device-bound secrets (API keys, encrypted with this phone's Keystore) of another account on this phone.
     * Used when a local account becomes a cloud account: backups deliberately exclude keys, so they are copied
     * directly from the old database file instead.
     */
    fun secretsOf(uid: String): List<Triple<String, String, Long>> {
        val f = ctx.getDatabasePath("myoza-$uid.db")
        if (!f.exists()) return emptyList()
        return runCatching {
            android.database.sqlite.SQLiteDatabase.openDatabase(f.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT `key`, `value`, `updatedAt` FROM kv WHERE `key` LIKE 'secret.%' AND `value` != ''", null).use { c ->
                    buildList { while (c.moveToNext()) add(Triple(c.getString(0), c.getString(1), c.getLong(2))) }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun deleteLocalData(uid: String) {
        val db = ctx.getDatabasePath("myoza-$uid.db")
        for (suffix in listOf("", "-wal", "-shm", "-journal")) File(db.path + suffix).delete()
        val known = prefs.getStringSet(K_KNOWN, emptySet())!!.toMutableSet().apply { remove(uid) }
        prefs.edit().putStringSet(K_KNOWN, known).commit()
    }

    companion object {
        private const val K_UID = "uid"; private const val K_EMAIL = "email"; private const val K_NAME = "name"; private const val K_CLOUD = "cloud"
        private const val K_NEW = "new_account"; private const val K_NEEDS_RESTORE = "needs_restore"; private const val K_KNOWN = "known"
        private const val K_LEGACY_CLAIMED = "legacy_claimed"
        /** Backup JSON handed from a local account to the cloud account it was moved to (imported on next start). */
        const val PENDING_IMPORT = "pending-account-import.json"
        /** uid of the local account whose data was just moved (its keys are copied over on next start). */
        const val PENDING_KEYS_FROM = "pending-keys-from.txt"

        /** The database is chosen at process start, so switching accounts restarts the app (a second, once). */
        suspend fun restartApp(activity: Activity) {
            // Firebase writes its session to disk asynchronously; give it a moment (without blocking the UI).
            kotlinx.coroutines.delay(900)
            val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)!!
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            activity.startActivity(intent)
            activity.finishAffinity()
            Runtime.getRuntime().exit(0)
        }
    }
}
