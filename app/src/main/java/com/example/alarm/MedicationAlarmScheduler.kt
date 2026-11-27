package com.example.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.DoctorAppointment
import com.example.model.MedicationItem
import com.example.util.CareDate
import com.example.util.formatTime12Hour
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object MedicationAlarmScheduler {

    const val CHANNEL_PILL_ALARMS = "carepulse_pill_alarms"
    const val CHANNEL_DAILY_REGIMEN = "carepulse_daily_regimen"
    const val CHANNEL_APPOINTMENTS = "carepulse_appointments"
    const val CHANNEL_LOW_STOCK_REFILL = "carepulse_low_stock_refill"

    const val ACTION_PILL_ALARM = "com.example.carepulse.ACTION_PILL_ALARM"
    const val ACTION_DAILY_CHECKIN = "com.example.carepulse.ACTION_DAILY_CHECKIN"
    const val ACTION_APPOINTMENT_ALERT = "com.example.carepulse.ACTION_APPOINTMENT_ALERT"
    const val ACTION_SNOOZE_PILL = "com.example.carepulse.ACTION_SNOOZE_PILL"

    const val EXTRA_MED_NAME = "extra_med_name"
    const val EXTRA_MED_DOSAGE = "extra_med_dosage"
    const val EXTRA_MED_TIME = "extra_med_time"
    const val EXTRA_APPT_TITLE = "extra_appt_title"
    const val EXTRA_APPT_DETAIL = "extra_appt_detail"
    const val EXTRA_REQUEST_CODE = "extra_request_code"

    private const val PREFS_NAME = "carepulse_alarm_schedule"
    private const val KEY_SAVED_ALARMS = "saved_alarms_json"

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val pillChannel = NotificationChannel(
            CHANNEL_PILL_ALARMS,
            "Medication Ringing Alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Loud ringing alerts when it is time to take prescribed medication"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 800)
            setSound(alarmSound, audioAttr)
        }

        val dailyChannel = NotificationChannel(
            CHANNEL_DAILY_REGIMEN,
            "Daily Regimen Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Daily check-in notifications to help you stay on track with your medications"
            enableVibration(true)
        }

        val apptChannel = NotificationChannel(
            CHANNEL_APPOINTMENTS,
            "Doctor Appointment Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Upcoming doctor visit and lab checkup reminders"
            enableVibration(true)
        }

        val lowStockChannel = NotificationChannel(
            CHANNEL_LOW_STOCK_REFILL,
            "Gentle Refill Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Calm, non-alarm notifications when medication stock is running low"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 120, 180)
        }

        nm.createNotificationChannel(pillChannel)
        nm.createNotificationChannel(dailyChannel)
        nm.createNotificationChannel(apptChannel)
        nm.createNotificationChannel(lowStockChannel)
    }

    fun showGentleLowStockNotification(
        context: Context,
        medId: String,
        medName: String,
        remainingPills: Int,
        dosesLeft: Int
    ) {
        ensureNotificationChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
        }
        val notifId = ("LOW_STOCK_$medId").hashCode()
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = if (remainingPills <= 0) {
            "$medName has 0 pills left. Please refill your supply when convenient."
        } else {
            "Only $remainingPills pill(s) of $medName remaining (~$dosesLeft scheduled dose(s)). Consider refilling soon."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_LOW_STOCK_REFILL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Low Stock · $medName")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    fun cancelLowStockNotification(context: Context, medId: String) {
        val notifId = ("LOW_STOCK_$medId").hashCode()
        NotificationManagerCompat.from(context).cancel(notifId)
    }

    fun syncMedicationAlarms(context: Context, medications: List<MedicationItem>) {
        ensureNotificationChannels(context)
        val arr = JSONArray()
        medications.filter { it.alarmEnabled }.forEach { med ->
            scheduleDailyMedicationAlarm(
                context = context,
                medId = med.id,
                name = med.name,
                dosage = med.dosage,
                hour = med.hour,
                minute = med.minute
            )
            arr.put(
                JSONObject().apply {
                    put("id", med.id)
                    put("name", med.name)
                    put("dosage", med.dosage)
                    put("hour", med.hour)
                    put("minute", med.minute)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVED_ALARMS, arr.toString())
            .apply()
    }

    fun rescheduleSavedAlarmsAfterBoot(context: Context) {
        ensureNotificationChannels(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SAVED_ALARMS, null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                scheduleDailyMedicationAlarm(
                    context = context,
                    medId = obj.getString("id"),
                    name = obj.getString("name"),
                    dosage = obj.getString("dosage"),
                    hour = obj.getInt("hour"),
                    minute = obj.getInt("minute")
                )
            }
            val dailyHour = prefs.getInt("daily_hour", 20)
            val dailyMinute = prefs.getInt("daily_minute", 30)
            scheduleDailyRegimenNotification(context, dailyHour, dailyMinute)
        } catch (_: Exception) {
        }
    }

    fun scheduleDailyMedicationAlarm(
        context: Context,
        medId: String,
        name: String,
        dosage: String,
        hour: Int,
        minute: Int
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val reqCode = ("PILL_$medId").hashCode()
        val timeLabel = formatTime12Hour(hour, minute)
        val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            action = ACTION_PILL_ALARM
            putExtra(EXTRA_MED_NAME, name)
            putExtra(EXTRA_MED_DOSAGE, dosage)
            putExtra(EXTRA_MED_TIME, timeLabel)
            putExtra(EXTRA_REQUEST_CODE, reqCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = nextOccurrenceMillis(hour, minute)
        scheduleExactOrFallback(alarmManager, triggerAt, pi)
    }

    fun scheduleSnoozeAlarm(context: Context, name: String, dosage: String, timeLabel: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val reqCode = ("SNOOZE_${name}_$timeLabel").hashCode()
        val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            action = ACTION_PILL_ALARM
            putExtra(EXTRA_MED_NAME, name)
            putExtra(EXTRA_MED_DOSAGE, dosage)
            putExtra(EXTRA_MED_TIME, "$timeLabel (Snoozed)")
            putExtra(EXTRA_REQUEST_CODE, reqCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + 10 * 60 * 1000L
        scheduleExactOrFallback(alarmManager, triggerAt, pi)
    }

    fun scheduleDailyRegimenNotification(context: Context, hour: Int, minute: Int) {
        ensureNotificationChannels(context)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("daily_hour", hour)
            .putInt("daily_minute", minute)
            .apply()

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val reqCode = 900101
        val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            action = ACTION_DAILY_CHECKIN
            putExtra(EXTRA_REQUEST_CODE, reqCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = nextOccurrenceMillis(hour, minute)
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            AlarmManager.INTERVAL_DAY,
            pi
        )
    }

    fun syncAppointmentAlerts(context: Context, appointments: List<DoctorAppointment>) {
        ensureNotificationChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        appointments.filter { it.alertEnabled }.forEach { appt ->
            val date = CareDate.parseOrNull(appt.dateIso) ?: return@forEach
            val cal = date.toCalendar().apply {
                set(Calendar.HOUR_OF_DAY, appt.hour)
                set(Calendar.MINUTE, appt.minute)
                add(Calendar.HOUR_OF_DAY, -24) // Alert 24h before appointment
            }
            val triggerAt = if (cal.timeInMillis > now) {
                cal.timeInMillis
            } else {
                // If within 24h, alert 2 hours before appointment if still in future
                date.toCalendar().apply {
                    set(Calendar.HOUR_OF_DAY, appt.hour)
                    set(Calendar.MINUTE, appt.minute)
                    add(Calendar.HOUR_OF_DAY, -2)
                }.timeInMillis
            }
            if (triggerAt > now) {
                val reqCode = ("APPT_${appt.id}").hashCode()
                val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
                    action = ACTION_APPOINTMENT_ALERT
                    putExtra(EXTRA_APPT_TITLE, "Doctor Visit: ${appt.doctorName}")
                    putExtra(
                        EXTRA_APPT_DETAIL,
                        "${appt.dateIso} at ${formatTime12Hour(appt.hour, appt.minute)} · ${appt.clinic}"
                    )
                    putExtra(EXTRA_REQUEST_CODE, reqCode)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                scheduleExactOrFallback(alarmManager, triggerAt, pi)
            }
        }
    }

    private fun scheduleExactOrFallback(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun nextOccurrenceMillis(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }
        return target.timeInMillis
    }
}
