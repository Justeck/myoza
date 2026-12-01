package app.myoza.phone.ai

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.*
import app.myoza.phone.AppContainer
import app.myoza.phone.MainActivity
import app.myoza.phone.Notifications
import app.myoza.phone.R
import app.myoza.phone.MyozaApp
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.util.UUID
import java.util.concurrent.TimeUnit

object Net {
    /** A validated internet connection (gym basements often have "Wi-Fi" without internet). */
    fun online(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}

/**
 * Offline-first AI: anything that needs the internet and is asked while offline (or fails because the
 * connection dropped) is stored here and run automatically as soon as the phone is back online. The user
 * gets a notification with the answer; nothing is lost and nothing blocks the workout.
 */
object AiQueue {
    @Serializable
    data class Job(val id: String, val kind: String, val ref: String, val extra: String = "", val createdAt: Long = System.currentTimeMillis(), val attempts: Int = 0)

    const val COACH_CHAT = "coach_chat"          // ref = thread id (answers the last user message)
    const val EXERCISE_Q = "exercise_q"          // ref = exercise id (thread "ex-<id>")
    const val MACHINE_SCAN = "machine_scan"      // ref = machine id, extra = exercise id
    const val SCALE_SCAN = "scale_scan"          // ref = scale profile id
    const val PLAN_REVIEW = "plan_review"        // ref = plan import id
    const val FEEDBACK = "feedback"              // ref = feedback id

    private const val KEY = "ai.queue"
    private val lock = Mutex()
    private val ser = ListSerializer(Job.serializer())

    suspend fun all(c: AppContainer): List<Job> = c.kv.get(KEY, ser) ?: emptyList()
    suspend fun pending(c: AppContainer, kind: String, ref: String) = all(c).any { it.kind == kind && it.ref == ref }

    suspend fun enqueue(c: AppContainer, kind: String, ref: String, extra: String = "") = lock.withLock {
        val jobs = all(c).filterNot { it.kind == kind && it.ref == ref } + Job(UUID.randomUUID().toString(), kind, ref, extra)
        c.kv.put(KEY, ser, jobs)
        schedule(c.appContext)
    }

    private suspend fun remove(c: AppContainer, id: String) = lock.withLock { c.kv.put(KEY, ser, all(c).filterNot { it.id == id }) }
    private suspend fun bump(c: AppContainer, id: String) = lock.withLock { c.kv.put(KEY, ser, all(c).map { if (it.id == id) it.copy(attempts = it.attempts + 1) else it }) }

    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "myoza_ai_queue", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<AiQueueWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build(),
        )
    }

    /** Runs every queued job once. Returns true if anything is still waiting. */
    suspend fun drain(c: AppContainer): Boolean {
        for (job in all(c)) {
            val done: Boolean? = runCatching { run(c, job) }.onFailure { Log.w(AiService.TAG, "Queued ${job.kind} failed: ${it.message}") }.getOrNull()
            when {
                done == true -> remove(c, job.id)
                job.attempts >= 6 -> remove(c, job.id) // give up quietly after repeated non-network failures
                else -> bump(c, job.id)
            }
        }
        return all(c).isNotEmpty()
    }

    /** true = finished (or obsolete), false/throw = try again later. */
    private suspend fun run(c: AppContainer, j: Job): Boolean = when (j.kind) {
        COACH_CHAT -> if (j.ref.startsWith("plan-")) PlanReview.chat(c, j.ref.removePrefix("plan-"), null).let { err -> if (err == null) { notify(c, c.appContext.getString(R.string.queued_reply_ready), null); true } else false }
            else app.myoza.phone.ui.coach.CoachChat.answer(c, j.ref).let { err -> if (err == null) { notify(c, c.appContext.getString(R.string.queued_reply_ready), j.ref); true } else false }
        EXERCISE_Q -> QuickAi.answerExerciseThread(c, j.ref).also { if (it) notify(c, c.appContext.getString(R.string.queued_answer_ready), null) }
        MACHINE_SCAN -> PhotoScan.applyQueuedMachine(c, j.ref, j.extra).also { if (it) notify(c, c.appContext.getString(R.string.queued_machine_ready), null) }
        SCALE_SCAN -> PhotoScan.applyQueuedScale(c, j.ref).also { if (it) notify(c, c.appContext.getString(R.string.queued_scale_ready), null) }
        PLAN_REVIEW -> PlanReview.runQueued(c, j.ref).also { if (it) notify(c, c.appContext.getString(R.string.queued_plan_ready), null) }
        FEEDBACK -> app.myoza.phone.feedback.FeedbackService.deliver(c, j.ref)
        else -> true
    }

    private fun notify(c: AppContainer, text: String, thread: String?) {
        val ctx = c.appContext
        val intent = Intent(ctx, MainActivity::class.java).apply { thread?.let { putExtra(MainActivity.EXTRA_CHAT_THREAD, it) } }
        val pi = PendingIntent.getActivity(ctx, text.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, Notifications.CHANNEL_REPORTS).setSmallIcon(R.drawable.ic_stat_myoza)
            .setContentTitle(ctx.getString(R.string.app_name)).setContentText(text).setAutoCancel(true).setContentIntent(pi).build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(Notifications.REPORT_ID + 50 + (text.hashCode() and 0xff), n) }
    }
}

class AiQueueWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as MyozaApp).container
        return if (AiQueue.drain(c)) Result.retry() else Result.success()
    }
}
