package com.edgehybrid.agent

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class EdgeHybridApplication : Application(), Configuration.Provider {

    /**
     * Supplies [HiltWorkerFactory] so `@HiltWorker` workers (e.g. the Smart Album indexer) can be
     * injected. Paired with removing WorkManager's default startup initializer in the manifest —
     * without that override WorkManager would build workers itself and fail to find the factory.
     */
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
