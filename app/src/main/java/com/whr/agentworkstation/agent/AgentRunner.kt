package com.whr.agentworkstation.agent

import com.whr.agentworkstation.data.AppStore
import com.whr.agentworkstation.data.ApprovalGate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

object AgentRunner {
    private var job: Job? = null

    fun start(sessionId: String, text: String, attachments: String = "", images: List<String> = emptyList()) {
        ApprovalGate.cancelAll()
        job?.cancel()
        job = AppStore.scope.launch {
            AgentEngine.run(sessionId, text, attachments, images)
        }
    }

    fun stop() {
        ApprovalGate.cancelAll()
        job?.cancel()
        AppStore.runningSession.value = null
    }
}
