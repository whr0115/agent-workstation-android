package com.whr.agentworkstation

import android.app.Application
import com.whr.agentworkstation.capability.CapabilityHub
import com.whr.agentworkstation.data.AppStore
import com.whr.agentworkstation.scheduler.Scheduler

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppStore.init(this)
        CapabilityHub.refresh(this)
        Scheduler.rescheduleAll(this)
    }
}
