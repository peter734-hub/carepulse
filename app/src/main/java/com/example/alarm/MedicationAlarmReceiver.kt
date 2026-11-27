package com.example.alarm

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class MedicationAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        MedicationAlarmScheduler.ensureNotificationChannels(context)
        when (intent.action) {
            MedicationAlarmScheduler.ACTION_PILL_ALARM -> handlePillAlarm(context, intent)
            MedicationAlarmScheduler.ACTION_DAILY_CHECKIN -> handleDailyCheckIn(context)
            MedicationAlarmScheduler.ACTION_APPOINTMENT_ALERT -> handleAppointmentAlert(context, intent)
            MedicationAlarmScheduler.ACTION_SNOOZE_PILL -> {
                val name = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_MED_NAME) ?: "Medication"
                val dosage = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_MED_DOSAGE) ?: ""
                val time = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_MED_TIME) ?: ""
                val reqCode = intent.getIntExtra(MedicationAlarmScheduler.EXTRA_REQUEST_CODE, 100)
                NotificationManagerCompat.from(context).cancel(reqCode)
                MedicationAlarmScheduler.scheduleSnoozeAlarm(context, name, dosage, time)
            }
        }
    }

    private fun handlePillAlarm(context: Context, intent: Intent) {
        val name = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_MED_NAME) ?: "Scheduled Medication"
        val dosage = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_MED_DOSAGE) ?: ""
        val time = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_MED_TIME) ?: ""
        val reqCode = intent.getIntExtra(MedicationAlarmScheduler.EXTRA_REQUEST_CODE, 101)

        val ringIntent = Intent(context, MedicationRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MedicationAlarmScheduler.EXTRA_MED_NAME, name)
            putExtra(MedicationAlarmScheduler.EXTRA_MED_DOSAGE, dosage)
            putExtra(MedicationAlarmScheduler.EXTRA_MED_TIME, time)
            putExtra(MedicationAlarmScheduler.EXTRA_REQUEST_CODE, reqCode)
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            reqCode,
            ringIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            action = MedicationAlarmScheduler.ACTION_SNOOZE_PILL
            putExtra(MedicationAlarmScheduler.EXTRA_MED_NAME, name)
            putExtra(MedicationAlarmScheduler.EXTRA_MED_DOSAGE, dosage)
            putExtra(MedicationAlarmScheduler.EXTRA_MED_TIME, time)
            putExtra(MedicationAlarmScheduler.EXTRA_REQUEST_CODE, reqCode)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            reqCode + 1,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, MedicationAlarmScheduler.CHANNEL_PILL_ALARMS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Time for $name ($time)")
            .setContentText("Please take $dosage. Tap to open full-screen alert.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(0, "Snooze 10m", snoozePi)
            .build()

        postIfPermitted(context, reqCode, notification)
    }

    private fun handleDailyCheckIn(context: Context) {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            900101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, MedicationAlarmScheduler.CHANNEL_DAILY_REGIMEN)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Daily CarePulse Regimen Check-in")
            .setContentText("Please review today's pill schedule and confirm your doses in CarePulse.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        postIfPermitted(context, 900101, notification)
    }

    private fun handleAppointmentAlert(context: Context, intent: Intent) {
        val title = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_APPT_TITLE) ?: "Upcoming Doctor Visit"
        val detail = intent.getStringExtra(MedicationAlarmScheduler.EXTRA_APPT_DETAIL) ?: "Check CarePulse for details"
        val reqCode = intent.getIntExtra(MedicationAlarmScheduler.EXTRA_REQUEST_CODE, 8001)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            reqCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, MedicationAlarmScheduler.CHANNEL_APPOINTMENTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detail)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        postIfPermitted(context, reqCode, notification)
    }

    private fun postIfPermitted(context: Context, id: Int, notification: android.app.Notification) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
