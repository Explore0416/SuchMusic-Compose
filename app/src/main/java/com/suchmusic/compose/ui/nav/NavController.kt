package com.suchmusic.compose.ui.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.haooz.nexioui.navstack.NavStackDirection

/**
 * 极简页面栈（ARCH D3：不用 navigation-compose，配合 `NexioNavStack` 的预测性返回）。
 *
 * 只有 push / pop / popTo 三个动作，方向与「刚出栈的那一页」直接喂给 `NexioNavStack`。
 * 所有方法都只在主线程调用（Compose 事件回调 / UI 层）。
 */
class NavController {

    private val stack = mutableStateListOf<AppRoute>()

    /** 只读栈快照：下标 0 = 最深子页，末位 = 栈顶。 */
    val routes: List<AppRoute> get() = stack

    /** 最近一次导航方向，决定转场方向。 */
    var direction: NavStackDirection by mutableStateOf(NavStackDirection.Push)
        private set

    /** 最近一次出栈的页面：已不在栈里，但退场动画还要把它画完。 */
    var lastPopped: AppRoute? by mutableStateOf(null)
        private set

    /** 栈空即主界面。 */
    val currentRoute: AppRoute get() = stack.lastOrNull() ?: AppRoute.Main

    val canPop: Boolean get() = stack.isNotEmpty()

    /**
     * 入栈。同一个路由重复 push 时不叠加（避免连点进两层同页）。
     */
    fun push(route: AppRoute) {
        if (stack.lastOrNull() == route) return
        stack.add(route)
        direction = NavStackDirection.Push
        lastPopped = null
    }

    /** 出栈；栈空时无事发生。 */
    fun pop() {
        if (stack.isEmpty()) return
        lastPopped = stack.removeAt(stack.lastIndex)
        direction = NavStackDirection.Pop
    }

    /** 退到指定路由（含），再保留它之前的栈内容。页内跳转（如详情 → 设置）用不上，留给返回首页。 */
    fun popTo(target: AppRoute) {
        val index = stack.indexOf(target)
        if (index < 0) return
        while (stack.lastIndex > index) {
            lastPopped = stack.removeAt(stack.lastIndex)
        }
        direction = NavStackDirection.Pop
    }

    /** 一次性清空（退出应用前的清理 / 调试用）。 */
    fun popToMain() {
        while (stack.isNotEmpty()) {
            lastPopped = stack.removeAt(stack.lastIndex)
        }
        direction = NavStackDirection.Pop
    }
}
