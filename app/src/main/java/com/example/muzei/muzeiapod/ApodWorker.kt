package com.example.muzei.muzeiapod

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.muzei.muzeiapod.net.ApodEngine
import com.google.android.apps.muzei.api.provider.Artwork
import com.google.android.apps.muzei.api.provider.ProviderContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ApodWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val item = ApodEngine.resolveLatestPhoto() ?: return@withContext Result.retry()

            val providerClient = ProviderContract.getProviderClient(
                applicationContext,
                "com.example.muzei.muzeiapod"
            )

            val lastArtwork = providerClient.lastAddedArtwork
            if (lastArtwork != null && lastArtwork.token == item.token) {
                Log.d("ApodWorker", "APOD already current: ${item.token}")
                return@withContext Result.success()
            }

            val artwork = Artwork.Builder()
                .token(item.token)
                .title(item.title)
                .byline(item.author)
                .attribution(item.token)
                .persistentUri(item.imageUri)
                .webUri(item.webUri)
                .build()

            providerClient.setArtwork(artwork)
            Log.d("ApodWorker", "Successfully loaded APOD: ${item.title} (${item.imageUri})")
            Result.success()
        } catch (e: Exception) {
            Log.e("ApodWorker", "Failed to update artwork", e)
            Result.retry()
        }
    }
}
