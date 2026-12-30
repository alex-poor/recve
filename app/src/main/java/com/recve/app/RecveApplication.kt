package com.recve.app

import android.app.Application
import com.recve.app.di.ServiceLocator
import com.recve.app.work.Notifier
import com.recve.app.work.RefreshWorker

class RecveApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        Notifier.ensureChannel(this)
        RefreshWorker.schedule(this)
    }
}
