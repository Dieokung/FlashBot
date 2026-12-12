package com.flashbot.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object ProductLauncher {
    fun isValidUrl(url: String): Boolean {
        val u = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return false
        val scheme = u.scheme?.lowercase() ?: return false
        val host = u.host?.lowercase().orEmpty()
        return when (scheme) {
            "http", "https" -> host.contains("shopee") || host == "shp.ee" || host.endsWith(".shp.ee")
            "shopee" -> true
            else -> false
        }
    }

    fun buildIntent(url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Opens the product page. The Shopee app handles its own links; otherwise the browser does. */
    fun open(ctx: Context, url: String): Boolean = try {
        ctx.startActivity(buildIntent(url)); AutoBuy.arm(ctx); true
    } catch (e: ActivityNotFoundException) { false }
}
