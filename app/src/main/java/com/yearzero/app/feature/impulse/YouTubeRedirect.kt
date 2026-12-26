package com.yearzero.app.feature.impulse

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens the distraction video you chose: a YouTube link, or search words. */
object YouTubeRedirect {
    private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    fun urlFor(target: String): String {
        val t = target.trim()
        return if (t.startsWith("http://") || t.startsWith("https://")) t
        else "https://www.youtube.com/results?search_query=" + Uri.encode(t.ifBlank { ImpulseSettings.DEFAULT_TARGET })
    }

    fun open(context: Context, target: String) {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(urlFor(target))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(Intent(view).setPackage(YOUTUBE_PACKAGE))
        } catch (_: ActivityNotFoundException) {
            try {
                context.startActivity(view)
            } catch (_: ActivityNotFoundException) {
            }
        }
    }
}
