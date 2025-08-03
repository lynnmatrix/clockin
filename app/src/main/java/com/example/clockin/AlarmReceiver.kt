package com.example.clockin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class AlarmReceiver : BroadcastReceiver() {

    private val TAG = "AlarmReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "Alarm received!")

        // 启动企业微信
        val launchIntent = context.packageManager.getLaunchIntentForPackage(MyAccessibilityService.WXWORK_PACKAGE_NAME)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            Log.d(TAG, "Launched WeWork.")
            // MyAccessibilityService 会在 onAccessibilityEvent 中检测到企业微信启动
        } else {
            Log.e(TAG, "Could not launch WeWork. Is it installed?")
        }

        //  重新设置下一个工作日的闹钟
        // 这里直接调用 MainActivity 中的方法来处理复杂的日期计算和闹钟设置
        // 确保 MainActivity 中的 scheduleNextWorkdayAlarm 是 public 或 internal
        // 并能够通过 context 正确调用。
        // 为了解耦，更好的方式是在 Receiver 中直接实现这个逻辑，或者通过一个专门的 AlarmScheduler 类。
        // 为了简单起见，这里假设 MainActivity 实例可以创建并调用其方法，但这不是最佳实践。
        // 更稳健的方式是:
        // AlarmScheduler(context).scheduleNextWorkdayAlarm()
        // 或者将调度逻辑直接放在 Receiver 中
        // MainActivity().scheduleDailyAlarm(context.applicationContext) // 使用 applicationContext
    }

}
