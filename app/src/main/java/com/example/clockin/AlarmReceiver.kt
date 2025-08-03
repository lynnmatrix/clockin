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
            // 你可以在这里发送一个通知给用户，提示他们开启无障碍服务
            // 或者尝试引导用户去设置页面
            val settingsIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            settingsIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            // context.startActivity(settingsIntent) // 这在 Receiver 中直接启动可能不合适，最好通过 Activity
            return
        }


        // 2. 启动企业微信
        val launchIntent = context.packageManager.getLaunchIntentForPackage(MyAccessibilityService.WXWORK_PACKAGE_NAME)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            Log.d(TAG, "Launched WeWork.")

            // 3. (重要) 通知无障碍服务开始操作
            // 由于无障碍服务是独立运行的，直接从 Receiver 调用其方法不直接。
            // 一种方式是，无障碍服务在 onServiceConnected 或 onAccessibilityEvent 中检测到企业微信启动后自行开始。
            // 另一种方式是，通过发送一个本地广播或使用 EventBus/LiveData 等方式通知 Service。
            // 这里我们依赖 MyAccessibilityService 在 onAccessibilityEvent 中检测到企业微信启动并开始操作。
            // MyAccessibilityService.startAutomatedTask() // 无法直接这样调用，因为 Receiver 和 Service 生命周期独立

            // 如果 MyAccessibilityService 已经连接，它应该会收到企业微信启动的 Window Event 并开始操作
            // 为了更可靠，可以考虑在 MyAccessibilityService 中监听特定 Intent Action，然后从这里发送这个 Intent
            // 例如：
            // val serviceIntent = Intent(context, MyAccessibilityService::class.java)
            // serviceIntent.action = "START_AUTOMATION"
            // context.startService(serviceIntent) // 这会确保服务启动，如果它还没运行

        } else {
            Log.e(TAG, "Could not launch WeWork. Is it installed?")
        }

        // 重新设置下一个闹钟 (如果需要每天重复)
        // 这一步通常在 Activity 或 Service 中完成，以确保逻辑集中
        // (MainActivity.kt or a dedicated scheduling service)
        // scheduleNextAlarm(context)
    }

    private fun isAccessibilityServiceEnabled(context: Context, service: Class<*>): Boolean {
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
