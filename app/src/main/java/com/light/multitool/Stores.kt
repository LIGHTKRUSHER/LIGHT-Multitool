package com.light.multitool

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LedgerEntry(val id: Long, val type: String, val amount: Double, val note: String, val ts: Long)

object Ledger {
    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "ledger.json")

    fun load(ctx: Context): List<LedgerEntry> {
        return try {
            val arr = JSONArray(file(ctx).readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LedgerEntry(o.getLong("id"), o.getString("type"), o.getDouble("amount"), o.optString("note"), o.optLong("ts"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, list: List<LedgerEntry>) {
        try {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("type", e.type)
                        .put("amount", e.amount)
                        .put("note", e.note)
                        .put("ts", e.ts)
                )
            }
            file(ctx).writeText(arr.toString())
        } catch (e: Exception) {
            // ignore
        }
    }

    fun add(ctx: Context, type: String, amount: Double, note: String) {
        val now = System.currentTimeMillis()
        save(ctx, load(ctx) + LedgerEntry(now, type, amount, note, now))
    }

    fun remove(ctx: Context, id: Long) {
        save(ctx, load(ctx).filter { it.id != id })
    }
}

data class CaptureItem(val text: String, val ts: Long)

object CaptureStore {
    private fun file(ctx: Context, name: String) = File(ctx.applicationContext.filesDir, name)

    fun load(ctx: Context, name: String): List<CaptureItem> {
        return try {
            val arr = JSONArray(file(ctx, name).readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CaptureItem(o.getString("text"), o.getLong("ts"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(ctx: Context, name: String, text: String) {
        if (text.isBlank()) return
        try {
            val list = (listOf(CaptureItem(text.take(2000), System.currentTimeMillis())) + load(ctx, name)).take(100)
            val arr = JSONArray()
            list.forEach { arr.put(JSONObject().put("text", it.text).put("ts", it.ts)) }
            file(ctx, name).writeText(arr.toString())
        } catch (e: Exception) {
            // ignore
        }
    }

    fun clear(ctx: Context, name: String) {
        try {
            file(ctx, name).delete()
        } catch (e: Exception) {
            // ignore
        }
    }
}

class LightNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val s = sbn ?: return
        try {
            val n = s.notification ?: return
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val line = listOf(title, text).filter { it.isNotBlank() }.joinToString(" — ")
            if (line.isNotBlank()) CaptureStore.add(this, "notifications.json", s.packageName + ": " + line)
        } catch (e: Exception) {
            // ignore
        }
    }
}
