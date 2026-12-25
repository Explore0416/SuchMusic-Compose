package com.suchmusic.compose.ui

import com.haooz.nexioui.navstack.NavStackDirection
import com.suchmusic.compose.model.CollectionKind
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavControllerTest {

    @Test
    fun `push and pop keep stack consistent`() {
        val nav = NavController()
        assertFalse(nav.canPop)
        nav.push(AppRoute.Settings)
        assertTrue(nav.canPop)
        assertEquals(listOf<AppRoute>(AppRoute.Settings), nav.routes)
        assertEquals(NavStackDirection.Push, nav.direction)

        // 同一页重复 push 被忽略
        nav.push(AppRoute.Settings)
        assertEquals(1, nav.routes.size)

        nav.push(AppRoute.Collection(CollectionKind.Liked))
        assertEquals(2, nav.routes.size)

        nav.pop()
        assertEquals(NavStackDirection.Pop, nav.direction)
        assertEquals(AppRoute.Collection(CollectionKind.Liked), nav.lastPopped)
        assertEquals(listOf<AppRoute>(AppRoute.Settings), nav.routes)

        nav.pop()
        assertEquals(AppRoute.Settings, nav.lastPopped)
        assertTrue(nav.routes.isEmpty())
        assertFalse(nav.canPop)
    }

    @Test
    fun `popToMain clears entire stack`() {
        val nav = NavController()
        nav.push(AppRoute.Player)
        nav.push(AppRoute.Settings)
        nav.push(AppRoute.About)
        nav.popToMain()
        assertTrue(nav.routes.isEmpty())
        assertEquals(AppRoute.About, nav.lastPopped)
        // 空栈再调用安全忽略
        nav.pop()
        assertTrue(nav.routes.isEmpty())
    }
}
