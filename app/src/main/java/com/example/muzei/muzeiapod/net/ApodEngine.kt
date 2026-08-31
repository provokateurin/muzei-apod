package com.example.muzei.muzeiapod.net

import android.net.Uri
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class ApodPayload(
    val token: String,
    val title: String,
    val author: String,
    val description: String,
    val imageUri: Uri,
    val webUri: Uri
)

object ApodEngine {
    private const val TAG = "ApodEngine"
    private const val BASE_URL = "https://apod.nasa.gov/apod/"
    private const val ARCHIVE_URL = "https://apod.nasa.gov/apod/archivepix.html"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /**
     * Directly resolves the latest high-resolution APOD photo from the master archive.
     * Skips video days automatically. Zero API keys, zero rate limits.
     */
    fun resolveLatestPhoto(): ApodPayload? {
        return try {
            // 1. Fetch Archive index (contains recent days)
            val archiveReq = Request.Builder()
                .url(ARCHIVE_URL)
                .header("User-Agent", "Mozilla/5.0 (Android; Linux)")
                .build()

            val archiveHtml = client.newCall(archiveReq).execute().use { it.body?.string() } 
                ?: throw IOException("Empty archive response")

            // Extract the 5 most recent APOD page links (e.g. ap260831.html, ap260830.html)
            val pageMatcher = Pattern.compile("href=\"(ap\\d{6}\\.html)\"", Pattern.CASE_INSENSITIVE).matcher(archiveHtml)
            val candidatePages = mutableListOf<String>()
            while (pageMatcher.find() && candidatePages.size < 5) {
                candidatePages.add(pageMatcher.group(1)!!)
            }

            // 2. Scan recent pages for the newest static image
            for (page in candidatePages) {
                val pageReq = Request.Builder()
                    .url(BASE_URL + page)
                    .header("User-Agent", "Mozilla/5.0 (Android; Linux)")
                    .build()

                val pageHtml = client.newCall(pageReq).execute().use { it.body?.string() } ?: continue

                // Check for high-resolution <a> image link
                val imgMatcher = Pattern.compile("<a\\s+href=\"(image/[^\"]+\\.(?:jpg|jpeg|png))\"", Pattern.CASE_INSENSITIVE).matcher(pageHtml)
                if (imgMatcher.find()) {
                    val highResImg = BASE_URL + imgMatcher.group(1)

                    // Extract Title: <b> Title </b>
                    val titleMatcher = Pattern.compile("<b>\\s*([^<]+)\\s*</b>", Pattern.CASE_INSENSITIVE).matcher(pageHtml)
                    val title = if (titleMatcher.find()) titleMatcher.group(1)?.trim() ?: "Astronomy Picture of the Day" else "APOD"

                    // Extract Date from page token (e.g. ap260830 -> 2026-08-30)
                    val yy = page.substring(2, 4)
                    val mm = page.substring(4, 6)
                    val dd = page.substring(6, 8)
                    val formattedDate = "20$yy-$mm-$dd"

                    Log.d(TAG, "Resolved APOD photo: $title ($formattedDate) -> $highResImg")

                    return ApodPayload(
                        token = page,
                        title = title,
                        author = "NASA APOD",
                        description = "Astronomy Picture of the Day for $formattedDate",
                        imageUri = Uri.parse(highResImg),
                        webUri = Uri.parse(BASE_URL + page)
                    )
                }
            }

            Log.w(TAG, "No direct image found in recent archive pages.")
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve APOD archive", e)
            null
        }
    }
}
