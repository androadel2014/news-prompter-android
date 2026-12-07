package com.andrewmetry.newsprompter.cloud

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.andrewmetry.newsprompter.MainActivity
import com.andrewmetry.newsprompter.R

object Notifications {
    const val CHANNEL_ASSIGNMENTS = "assignments"
    const val EXTRA_ASSIGNMENT_ID = "assignment_id"
    const val ACTION_OPEN_ASSIGNMENT = "com.andrewmetry.newsprompter.OPEN_ASSIGNMENT"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ASSIGNMENTS,
            context.getString(R.string.channel_assignments_name),
            NotificationManager.IMPORTANCE_HIGH, // heads-up
        ).apply {
            description = context.getString(R.string.channel_assignments_desc)
            enableVibration(true)
            enableLights(true)
            lightColor = 0xFFFF3D4A.toInt()
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun canPost(context: Context): Boolean {
        val permissionOk = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return permissionOk && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun openAssignmentIntent(context: Context, assignmentId: String): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_ASSIGNMENT
            putExtra(EXTRA_ASSIGNMENT_ID, assignmentId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    fun showAssignment(context: Context, assignmentId: String, headline: String) {
        if (!canPost(context)) return
        val pending = PendingIntent.getActivity(
            context,
            assignmentId.hashCode(),
            openAssignmentIntent(context, assignmentId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ASSIGNMENTS)
            .setSmallIcon(R.drawable.ic_stat_prompter)
            .setColor(0xFFF2B544.toInt())
            .setContentTitle(headline)
            .setContentText("New assignment — tap to open the script and film now")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("New assignment — tap to open the script in the prompter, ready to film.")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(context).notify(assignmentId.hashCode(), notification)
    }
}
