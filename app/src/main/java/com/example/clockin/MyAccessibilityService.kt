package com.example.clockin

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class MyAccessibilityService : AccessibilityService() {

    private val TAG = "MyAccessibilityService"
    private val handler = Handler(Looper.getMainLooper())
    private var step = 0 // 0: initial, 1: clicked 工作台, 2: clicked 打卡

    companion object {
        const val WXWORK_PACKAGE_NAME = "com.tencent.wework"
        // 注意：这些文本和ID可能会因企业微信版本更新而改变
        const val TEXT_WORKSPACE = "工作台"
        const val TEXT_CLOCK_IN = "打卡" // 或者企业微信中实际的打卡按钮文本或ID
        // 你可能需要使用 Android Studio 的 Layout Inspector 工具来查找这些ID
        // 例如： const val ID_CLOCK_IN_BUTTON = "com.tencent.wework:id/kq_punch_card_btn"
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName != WXWORK_PACKAGE_NAME) {
            return
        }
        Log.d(TAG, "onAccessibilityEvent: ${event?.eventType}, step: $step")

//        if (event.eventType !=  AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) {
//            return
//        }

        val rootNode = rootInActiveWindow ?: return
        Log.d(TAG, "Root node: ${rootNode.className}")

        when (step) {
            0 -> { // 寻找并点击 "工作台"
                val found =  findAndClickNodeByText(rootNode, TEXT_WORKSPACE) {
                    step = 1
                    Log.d(TAG, "Clicked 工作台")
                }
                if (!found) {
                    Log.w(TAG, "Failed to find and click 工作台, try action back")

                    performGlobalAction(GLOBAL_ACTION_BACK) // 返回
                }
            }
            1 -> { // 寻找并点击 "打卡"
                // 延迟一小段时间，等待页面加载
                handler.postDelayed({
                    val currentRootNode = rootInActiveWindow ?: return@postDelayed
                    findAndClickNodeByText(currentRootNode, TEXT_CLOCK_IN, true) {
                        step = 2
                        Log.d(TAG, "Clicked 打卡")
                        // 打卡后可以考虑退出或返回
                        performGlobalAction(GLOBAL_ACTION_BACK) // 返回
                        // 或者直接关闭服务，等待下一次触发
                        // disableSelf() // 如果你只想执行一次然后关闭
                    }
                }, 1500) // 延迟1.5秒，根据实际情况调整
            }

            2 -> {
                // 操作完成，可以考虑返回桌面或关闭企业微信（更复杂）
                Log.d(TAG, "All steps completed. Returning to home.")
                // 模拟返回到主屏幕
                performGlobalAction(GLOBAL_ACTION_HOME)

                // 重置状态，以便下次闹钟触发时能重新开始
                resetOperation()

                // 可选：禁用服务直到下次需要
                // disableSelf()
            }
        }
        rootNode.recycle()
    }

    private fun findAndClickNodeByText(rootNode: AccessibilityNodeInfo, text: String, exactMatch: Boolean = true, onClicked: () -> Unit): Boolean {
        val nodes = if (exactMatch) {
            rootNode.findAccessibilityNodeInfosByText(text)
        } else {
            // 备用方案：通过内容描述查找，或者部分文本匹配
            // rootNode.findAccessibilityNodeInfosByViewId("view_id_here") // 通过ID查找
            findNodesByPartialText(rootNode, text)
        }

        if (nodes != null && nodes.isNotEmpty()) {
            for (node in nodes) {
                Log.d(TAG, "Found node: ${node.text}, ${node.viewIdResourceName}, clickable: ${node.isClickable}")
                if (node.isClickable) {
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    onClicked()
                    node.recycle()
                    return true // 点击一个后就返回
                } else {
                    // 如果节点本身不可点击，尝试点击其可点击的父节点
                    var parent = node.parent
                    while (parent != null) {
                        if (parent.isClickable) {
                            parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                            onClicked()
                            parent.recycle()
                            node.recycle()
                            return true
                        }
                        val tempParent = parent.parent
                        parent.recycle()
                        parent = tempParent
                    }
                }
                node.recycle()
            }
            Log.w(TAG, "Found node(s) with text '$text' but none were clickable.")
            return false
        } else {
            Log.w(TAG, "Node with text '$text' not found.")
            return false
        }
    }

    // 辅助函数，用于部分文本匹配（如果需要）
    private fun findNodesByPartialText(rootNode: AccessibilityNodeInfo, partialText: String): List<AccessibilityNodeInfo> {
        val matchingNodes = mutableListOf<AccessibilityNodeInfo>()
        fun findRecursive(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.text != null && node.text.toString().contains(partialText, ignoreCase = true)) {
                matchingNodes.add(AccessibilityNodeInfo.obtain(node)) // 创建副本
            }
            if (node.contentDescription != null && node.contentDescription.toString().contains(partialText, ignoreCase = true)) {
                if (!matchingNodes.any { it==node }) { // 避免重复添加
                    matchingNodes.add(AccessibilityNodeInfo.obtain(node))
                }
            }
            for (i in 0 until node.childCount) {
                findRecursive(node.getChild(i))
            }
        }
        findRecursive(rootNode)
        return matchingNodes
    }


    override fun onInterrupt() {
        Log.e(TAG, "Accessibility service interrupted.")
        resetOperation()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "Accessibility service connected.")
        // 服务连接后，可以重置操作步骤，以防上次未完成
        resetOperation()
        // 你可以在这里配置服务，例如：
        // val info = AccessibilityServiceInfo()
        // info.eventTypes = AccessibilityEvent.TYPES_ALL_MASK // 监听所有事件类型，调试用
        // info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        // info.packageNames = arrayOf(WXWORK_PACKAGE_NAME)
        // info.notificationTimeout = 100
        // serviceInfo = info
    }

    // 当闹钟触发并启动企业微信后，调用此方法开始自动化流程
    fun startAutomatedTask() {
        Log.d(TAG, "startAutomatedTask called")
        resetOperation() // 确保从第一步开始
        // 实际的点击操作会在 onAccessibilityEvent 中根据 step 进行
    }

    private fun resetOperation() {
        step = 0
        Log.d(TAG, "Operation reset. Step is 0.")
    }

    // 模拟点击屏幕坐标（如果无法通过节点查找） - 不太推荐，因为屏幕适配性差
    private fun performTap(x: Float, y: Float) {
        Log.d(TAG, "Performing tap at x=$x, y=$y")
        val path = Path()
        path.moveTo(x, y)
        val gestureBuilder = GestureDescription.Builder()
        gestureBuilder.addStroke(GestureDescription.StrokeDescription(path, 0, 100L)) // 100ms duration
        dispatchGesture(gestureBuilder.build(), object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                super.onCompleted(gestureDescription)
                Log.d(TAG, "Gesture completed.")
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                super.onCancelled(gestureDescription)
                Log.w(TAG, "Gesture cancelled.")
            }
        }, null)
    }
}
