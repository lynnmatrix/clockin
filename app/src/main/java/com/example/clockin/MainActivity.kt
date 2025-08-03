package com.example.clockin

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.widget.Button
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.util.Calendar
import java.util.TimeZone

class MainActivity : AppCompatActivity() {

    private val ALARM_REQUEST_CODE = 123
    private val TAG = "MainActivity"

    // 请求精确闹钟权限 (Android 12+)
    private val requestExactAlarmPermission =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
                if (!alarmManager.canScheduleExactAlarms()) {
                    Toast.makeText(this, "精确闹钟权限未授予，无法设置定时任务", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "精确闹钟权限已授予", Toast.LENGTH_SHORT).show()
                    // 权限授予后，可以尝试重新设置闹钟
                    scheduleDailyAlarm()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main) // 假设你有一个布局文件

        val btnSchedule: Button = findViewById(R.id.btnScheduleAlarm) // 假设你有一个按钮
        val btnOpenAccessibilitySettings: Button = findViewById(R.id.btnOpenAccessibilitySettings)

        btnSchedule.setOnClickListener {
            if (checkAndRequestExactAlarmPermission()) {
                scheduleDailyAlarm()
            }
        }

        btnOpenAccessibilitySettings.setOnClickListener {
            openAccessibilitySettings()
        }

        // 检查无障碍服务是否已启用
        if (!isAccessibilityServiceEnabled(this, MyAccessibilityService::class.java)) {
            Toast.makeText(this, "请开启应用的无障碍服务以实现自动打卡", Toast.LENGTH_LONG).show()
            // 考虑更友好的引导，比如一个对话框
        }
    }

    private fun checkAndRequestExactAlarmPermission(): Boolean {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!alarmManager.canScheduleExactAlarms()) {
                Intent().also { intent ->
                    intent.action = Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                    // 可选：指向你的应用的 URI
                    // intent.data = Uri.parse("package:${packageName}")
                    requestExactAlarmPermission.launch(intent)
                }
                return false
            }
        }
        return true
    }

    private fun scheduleDailyAlarm() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, 9) // 上午9点
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // 如果今天9点已过，则设置为明天9点
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }

        // 判断是否为工作日 (周一到周五)
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
            // 如果是周末，则跳到下周一
            if (dayOfWeek == Calendar.SATURDAY) {
                calendar.add(Calendar.DAY_OF_YEAR, 2)
            } else { // SUNDAY
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }
            // 再次检查跳到下周一后是否还是周末（理论上不会，但保险起见）
            val nextMondayDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
            if (nextMondayDayOfWeek == Calendar.SATURDAY || nextMondayDayOfWeek == Calendar.SUNDAY) {
                Toast.makeText(this, "日期计算错误，无法设置工作日闹钟", Toast.LENGTH_LONG).show()
                return
            }
        }


        // 使用 setExactAndAllowWhileIdle 或 setAlarmClock 以确保准时（注意电量消耗）
        // 对于重复任务，标准做法是设置第一个精确闹钟，然后在 Receiver 中再设置下一个
        // 或者使用 setRepeating，但它不那么精确
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        } else {
            alarmManager.setExact(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        }

        Toast.makeText(this, "已设置闹钟，下次触发时间: ${calendar.time}", Toast.LENGTH_LONG).show()
        Log.d(TAG, "Alarm set for: ${calendar.time}")

        // 注意：为了实现 *每天* 工作日，你需要在 AlarmReceiver 接收到广播后，
        // 重新计算下一个工作日的9点并再次调用 scheduleDailyAlarm 的逻辑（或类似方法）。
        // 这里仅设置了下一次的闹钟。
    }


    // 在 AlarmReceiver 中重新安排下一个闹钟的逻辑可以移到这里，由 Receiver 调用
    fun scheduleNextWorkdayAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = System.currentTimeMillis()
            add(Calendar.DAY_OF_YEAR, 1) // 先移到明天
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            // 循环直到找到下一个工作日
            while (true) {
                val dayOfWeek = get(Calendar.DAY_OF_WEEK)
                if (dayOfWeek != Calendar.SATURDAY && dayOfWeek != Calendar.SUNDAY) {
                    break // 找到工作日
                }
                add(Calendar.DAY_OF_YEAR, 1) // 继续下一天
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!alarmManager.canScheduleExactAlarms()) {
                Log.e(TAG, "Cannot schedule exact alarm for next workday, permission denied.")
                return
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        } else {
            alarmManager.setExact(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        }
        Log.d(TAG, "Next workday alarm set for: ${calendar.time}")
        Toast.makeText(context, "已设置下一个工作日闹钟: ${calendar.time}", Toast.LENGTH_LONG).show()
    }


    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        startActivity(intent)
        Toast.makeText(this, "请在列表中找到并启用 '${getString(R.string.accessibility_service_label)}'", Toast.LENGTH_LONG).show()
    }

    private fun isAccessibilityServiceEnabled(context: Context, service: Class<*>): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
        val enabledServices = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        if (enabledServices == null || TextUtils.isEmpty(enabledServices)) {
            Log.d(TAG, "No accessibility services enabled.")
            return false
        }
        Log.d(TAG, "Enabled services: $enabledServices")

        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServices)
        while (colonSplitter.hasNext()) {
            val componentName = colonSplitter.next()
            Log.d(TAG, "Checking component: $componentName")
            if (componentName.equals(packageName + "/" + service.name, ignoreCase = true)) {
                Log.d(TAG, "Accessibility service IS enabled.")
                return true
            }
        }
        Log.d(TAG, "Accessibility service IS NOT enabled.")
        return false
    }

    // 你可能还需要一个取消闹钟的功能
    private fun cancelAlarm() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE // FLAG_NO_CREATE 用于检查是否存在
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            Toast.makeText(this, "闹钟已取消", Toast.LENGTH_SHORT).show()
            Log.d(TAG, "Alarm cancelled.")
        } else {
            Toast.makeText(this, "没有设置闹钟", Toast.LENGTH_SHORT).show()
        }
    }
}
