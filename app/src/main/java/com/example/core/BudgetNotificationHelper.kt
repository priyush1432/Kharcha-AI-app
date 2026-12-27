package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.viewmodel.BudgetAlertLevel
import com.example.viewmodel.BudgetStatus
import kotlin.math.roundToInt

object BudgetNotificationHelper {
    private const val CHANNEL_ID = "kharchxai_budget_alerts"
    private const val CHANNEL_NAME = "Budget Alerts"
    private const val CHANNEL_DESC = "Notifications when spending approaches or exceeds category budgets."

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = CHANNEL_DESC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyIfCrossed(
        context: Context,
        status: BudgetStatus,
        currencyCode: String,
    ) {
        if (status.alertLevel == BudgetAlertLevel.SAFE) return
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val isOver = status.alertLevel == BudgetAlertLevel.EXCEEDED
        val title = if (isOver) {
            "${status.rule.category} budget exceeded!"
        } else {
            "${status.rule.category} nearing budget limit"
        }
        val spentText = FormatUtils.formatMoney(status.spent, currencyCode)
        val limitText = FormatUtils.formatMoney(status.rule.monthlyLimit, currencyCode)
        val body = if (isOver) {
            "You spent $spentText vs $limitText (${status.percentUsed.roundToInt()}%). Tap KHARCHXAI to review."
        } else {
            "You've used ${status.percentUsed.roundToInt()}% ($spentText of $limitText)."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(
                (status.rule.category.lowercase() + "_" + status.alertLevel.name).hashCode(),
                notification,
            )
        } catch (_: SecurityException) {
            // Permission revoked between check and post; ignore gracefully.
        }
    }
}
