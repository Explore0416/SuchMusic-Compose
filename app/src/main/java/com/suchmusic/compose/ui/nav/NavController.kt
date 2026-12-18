package com.suchmusic.compose.ui.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.nexioui.navstack.NavStackDirection

/**
 * 极简页面栈：配合 `NexioNavStack` 做预测性返回与弹簧转场。
 *
 * 只有 push / pop 两个动作；所有方法只在主线程（UI 事件回调）调用。
 */
class NavController {

    private val stack = mutableStateListOf<AppRoute>()

    /** 只读栈快照：末位为栈顶。 */
    val routes: List<AppRoute> get() = stack

    var direction: NavStackDirection by mutableStateOf(NavStackDirection.Push)
        private set

    /** 刚出栈的页面：已不在栈里，但退场动画还需要把它画完。 */
    var lastPopped: AppRoute? by mutableStateOf(null)
        private set

    val canPop: Boolean get() = stack.isNotEmpty()

    fun push(route: AppRoute) {
        if (stack.lastOrNull() == route) return
        stack.add(route)
        direction = NavStackDirection.Push
        lastPopped = null
    }

    fun pop() {
        if (stack.isEmpty()) return
        lastPopped = stack.removeAt(stack.lastIndex)
        direction = NavStackDirection.Pop
    }

    fun popToMain() {
        if (stack.isEmpty()) return
        lastPopped = stack.removeAt(stack.lastIndex)
        while (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        direction = NavStackDirection.Pop
    }
}
