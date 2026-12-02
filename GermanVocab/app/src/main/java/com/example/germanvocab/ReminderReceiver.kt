package com.example.germanvocab

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

// 每日固定時間提醒複習
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        if (i.action != Intent.ACTION_BOOT_COMPLETED) {
            val now = System.currentTimeMillis()
            val n = Store.words.count { it.n > 0 && it.due <= now }
            if (n > 0 && Store.p.getBoolean("rem", false)) {
                val nm = c.getSystemService(NotificationManager::class.java)
                if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("rev", "複習提醒", NotificationManager.IMPORTANCE_DEFAULT))
                val pi = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).putExtra("review", true),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, "rev") else Notification.Builder(c)
                nm.notify(2, b.setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle("該複習單字了")
                    .setContentText("有 $n 個單字待複習").setContentIntent(pi).setAutoCancel(true).build())
            }
        }
        schedule(c)
    }

    companion object {
        fun schedule(c: Context) {
            Store.init(c)
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(c, 7, Intent(c, ReminderReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            if (!Store.p.getBoolean("rem", false)) { am.cancel(pi); return }
            val t = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, Store.p.getInt("rh", 20)); set(Calendar.MINUTE, Store.p.getInt("rm", 0)); set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.timeInMillis, pi)
        }
    }
}
