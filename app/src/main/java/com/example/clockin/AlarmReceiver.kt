package com.example.clockin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.util.Log

class AlarmReceiver : BroadcastReceiver() {

    private val TAG = "AlarmReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Alarm received!")

        // 1. 检查无障碍服务是否开启
        if (!isAccessibilityServiceEnabled(context, MyAccessibilityService::class.java)) {
            Log.e(TAG, "Accessibility Service is not enabled. Cannot perform actions.")
            // 重新安排下一次闹钟，即使用户这次没有开启服务，也确保下次尝试
            MainActivity().scheduleNextWorkdayAlarm(context.applicationContext) // 使用 applicationContext
            return
        }

        // 2. 启动企业微信
        val launchIntent = context.packageManager.getLaunchIntentForPackage(MyAccessibilityService.WXWORK_PACKAGE_NAME)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            Log.d(TAG, "Launched WeWork.")
            // MyAccessibilityService 会在 onAccessibilityEvent 中检测到企业微信启动
        } else {
            Log.e(TAG, "Could not launch WeWork. Is it installed?")
        }

        // 3. 重新设置下一个工作日的闹钟
        // 这里直接调用 MainActivity 中的方法来处理复杂的日期计算和闹钟设置
        // 确保 MainActivity 中的 scheduleNextWorkdayAlarm 是 public 或 internal
        // 并能够通过 context 正确调用。
        // 为了解耦，更好的方式是在 Receiver 中直接实现这个逻辑，或者通过一个专门的 AlarmScheduler 类。
        // 为了简单起见，这里假设 MainActivity 实例可以创建并调用其方法，但这不是最佳实践。
        // 更稳健的方式是:
        // AlarmScheduler(context).scheduleNextWorkdayAlarm()
        // 或者将调度逻辑直接放在 Receiver 中
        scheduleNextWorkdayAlarmLogic(context.applicationContext) // 使用 applicationContext
    }

    // 将调度逻辑直接放在 Receiver 中，避免依赖 Activity 实例
    private fun scheduleNextWorkdayAlarmLogic(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java) // 指向自身
        val pendingIntent = android.app.PendingIntent.getBroadcast(
            context,
            MainActivity().ALARM_REQUEST_CODE, // 使用 MainActivity 中定义的 Request Code
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = java.util.Calendar.getInstance(java.util.TimeZone.getDefault()).apply {
            // 设置为明天的九点开始检查
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)

            // 循环直到找到下一个工作日
            while (true) {
                val dayOfWeek = get(java.util.Calendar.DAY_OF_WEEK)
                if (dayOfWeek != java.util.Calendar.SATURDAY && dayOfWeek != java.util.Calendar.SUNDAY) {
                    break // 找到工作日
                }
                add(java.util.Calendar.DAY_OF_YEAR, 1) // 继续下一天
            }
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            if (!alarmManager.canScheduleExactAlarms()) {
                Log.e(TAG, "Cannot schedule exact alarm for next workday, permission denied.")
                // 考虑发送通知给用户
                return
            }
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(
                android.app.AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        } else {
            alarmManager.setExact(
                android.app.AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        }
        Log.i(TAG, "Next workday alarm has been re-scheduled for: ${calendar.time}")
        android.widget.Toast.makeText(context, "已设置下一个工作日闹钟: ${calendar.time}", android.widget.Toast.LENGTH_LONG).show()
    }


    private fun isAccessibilityServiceEnabled(context: Context, service: Class<*>): Boolean {
        // ... (和 MainActivity 中的实现相同)
        val accessibilityManager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
        val enabledServices = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        if (enabledServices == null || TextUtils.isEmpty(enabledServices)) {
            return false
        }

        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServices)
        while (colonSplitter.hasNext()) {
            val componentName = colonSplitter.next()
            if (componentName.equals(context.packageName + "/" + service.name, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}
