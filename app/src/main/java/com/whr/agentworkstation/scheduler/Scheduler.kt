package com.whr.agentworkstation.scheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.whr.agentworkstation.agent.AgentEngine
import com.whr.agentworkstation.data.AppStore
import com.whr.agentworkstation.data.ScheduledTask
import java.util.Calendar
import java.util.concurrent.TimeUnit

class TaskWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        AppStore.init(applicationContext)
        val taskId = inputData.getString("taskId") ?: return Result.failure()
        val task = AppStore.state.value.scheduled.firstOrNull { it.id == taskId } ?: return Result.success()
        if (!task.enabled) return Result.success()
        return try {
            val sessionId = AppStore.newSession(title = "定时 · ${task.title}")
            AgentEngine.run(sessionId, task.prompt, background = true)
            val last = AppStore.state.value.sessions.firstOrNull { it.id == sessionId }
                ?.messages?.lastOrNull()?.content ?: ""
            AppStore.updateScheduled(
                task.copy(lastRunAt = System.currentTimeMillis(), lastResult = last.take(200))
            )
            if (task.enabled) Scheduler.schedule(applicationContext, task)
            Result.success()
        } catch (e: Throwable) {
            Result.success()
        }
    }
}

object Scheduler {
    fun schedule(context: Context, task: ScheduledTask) {
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, task.hour)
            set(Calendar.MINUTE, task.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_YEAR, 1)
        }
        val delay = next.timeInMillis - now.timeInMillis
        val req = OneTimeWorkRequestBuilder<TaskWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("taskId" to task.id))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("task-${task.id}", ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(context: Context, taskId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("task-$taskId")
    }

    fun rescheduleAll(context: Context) {
        AppStore.state.value.scheduled.filter { it.enabled }.forEach { schedule(context, it) }
    }
}
