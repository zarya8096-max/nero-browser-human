package com.nero.browser

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicLong

class ShieldEngine(context: Context) {
    private val blockedHosts: HashSet<String> = HashSet()
    private val totalBlocked = AtomicLong(0)
    @Volatile var enabled: Boolean = true

    init {
        try {
            context.assets.open("shield-rules.txt").bufferedReader().useLines { lines ->
                lines.forEach { raw ->
                    val line = raw.trim()
                    if (line.isNotEmpty() && !line.startsWith("#")) {
                        val host = line.substringBefore("/").lowercase()
                        if (host.isNotEmpty()) blockedHosts.add(host)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun ruleCount(): Int = blockedHosts.size

    fun blockedTotal(): Long = totalBlocked.get()

    fun shouldBlock(uri: Uri?): Boolean {
        if (!enabled || uri == null) return false
        val host = uri.host?.lowercase() ?: return false
        var candidate = host
        while (true) {
            if (blockedHosts.contains(candidate)) {
                totalBlocked.incrementAndGet()
                return true
            }
            val dot = candidate.indexOf('.')
            if (dot == -1) break
            val rest = candidate.substring(dot + 1)
            if (!rest.contains('.')) break
            candidate = rest
        }
        return false
    }

    fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", 200, "Blocked", mapOf("X-Nero-Shield" to "blocked"), ByteArrayInputStream(ByteArray(0)))
}
