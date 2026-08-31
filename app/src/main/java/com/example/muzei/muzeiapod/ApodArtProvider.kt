package com.example.muzei.muzeiapod

import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.muzei.muzeiapod.net.ApodEngine
import com.google.android.apps.muzei.api.provider.Artwork
import com.google.android.apps.muzei.api.provider.MuzeiArtProvider
import okhttp3.Request
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

class ApodArtProvider : MuzeiArtProvider() {

    override fun onLoadRequested(initial: Boolean) {
        val context = context ?: return

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val immediateWork = OneTimeWorkRequestBuilder<ApodWorker>()
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "ApodWorkerSync",
            ExistingWorkPolicy.REPLACE,
            immediateWork
        )

        val periodicWork = PeriodicWorkRequestBuilder<ApodWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "ApodWorkerPeriodic",
            ExistingPeriodicWorkPolicy.KEEP,
            periodicWork
        )
    }

    override fun openFile(artwork: Artwork): InputStream {
        val uri = artwork.persistentUri ?: throw IOException("Artwork persistentUri is null")
        val req = Request.Builder()
            .url(uri.toString())
            .header("User-Agent", "Mozilla/5.0 (Android; Linux)")
            .build()

        val res = ApodEngine.client.newCall(req).execute()
        if (!res.isSuccessful) {
            throw IOException("Failed to download image: HTTP ${res.code}")
        }
        return res.body?.byteStream() ?: throw IOException("Empty image response body")
    }
}
