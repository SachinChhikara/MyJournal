package com.myjournal

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.myjournal.data.MarkdownExportFormat

private const val EXPORT_CHANNEL = "data_exports"
private const val EXPORT_NOTIFICATION_ID = 3

object ExportNotifier {
    private fun manager(context: Context): NotificationManager? {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return null
        return context.getSystemService(NotificationManager::class.java).also {
            it.createNotificationChannel(NotificationChannel(EXPORT_CHANNEL, "Data exports", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    fun progress(context: Context) {
        manager(context)?.notify(EXPORT_NOTIFICATION_ID,
            NotificationCompat.Builder(context, EXPORT_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_save)
                .setContentTitle("Exporting journal data")
                .setContentText("Writing your file…")
                .setProgress(0, 0, true)
                .setOngoing(true)
                .build())
    }

    fun complete(context: Context, uri: Uri, format: MarkdownExportFormat) {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull() ?: format.fileName
        manager(context)?.notify(EXPORT_NOTIFICATION_ID,
            NotificationCompat.Builder(context, EXPORT_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_save)
                .setContentTitle("Export complete")
                .setContentText("$name is saved in your chosen location.")
                .setAutoCancel(true)
                .build())
    }

    fun failure(context: Context) {
        manager(context)?.notify(EXPORT_NOTIFICATION_ID,
            NotificationCompat.Builder(context, EXPORT_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_save)
                .setContentTitle("Export failed")
                .setContentText("Open My Journal to see the error.")
                .setAutoCancel(true)
                .build())
    }
}
