package app.multishell.browser

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.webkit.WebView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class BrowserTabsTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun createProfile(): String {
        val name = "Tabs-" + System.nanoTime().toString().takeLast(6)
        ui.onNodeWithText("新建环境").performClick()
        ui.onAllNodes(hasSetTextAction())[0].performTextInput(name)
        ui.runOnUiThread { ui.activity.window.insetsController?.hide(WindowInsets.Type.ime()) }
        ui.waitUntil(5000) { ui.runOnIdle {
            ui.activity.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == false
        } }
        ui.onNodeWithText("创建环境").performClick()
        ui.onNodeWithContentDescription(name + "的环境自检").performScrollTo().performClick()
        return name
    }

    private fun webs(): List<WebView> = ui.runOnIdle {
        fun collect(view: View): List<WebView> = when (view) {
            is WebView -> listOf(view)
            is ViewGroup -> (0 until view.childCount).flatMap { collect(view.getChildAt(it)) }
            else -> emptyList()
        }
        collect(ui.activity.window.decorView)
    }

    private fun js(web: WebView, script: String): String {
        val result = CompletableFuture<String>()
        ui.runOnUiThread { web.evaluateJavascript(script) { result.complete(it) } }
        return result.get(5, TimeUnit.SECONDS)
    }

    private fun loaded(web: WebView) {
        ui.waitUntil(15000) { js(web, "document.readyState==='complete' && !!document.getElementById('cookie')") == "true" }
    }

    private fun menu(label: String) {
        ui.onNodeWithContentDescription("浏览菜单").performClick()
        ui.onNodeWithText(label).performClick()
    }

    private fun count(value: Int) {
        ui.waitUntil(5000) {
            ui.onAllNodes(hasContentDescription("标签页") and hasText(value.toString()))
                .fetchSemanticsNodes().size == 1
        }
    }

    private fun tap(web: WebView) {
        ui.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 40f, 40f, 0)
            val up = MotionEvent.obtain(now, now + 80, MotionEvent.ACTION_UP, 40f, 40f, 0)
            web.dispatchTouchEvent(down)
            web.dispatchTouchEvent(up)
            down.recycle()
            up.recycle()
        }
    }

    private fun deleteProfile(name: String) {
        ui.onNodeWithContentDescription("返回环境列表").performClick()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("删除环境").performClick()
        ui.onNodeWithText("确认删除环境").performClick()
    }

    @Test fun switchingRetainsTheNativePageAndTabsShareOnlyTheirProfileStore() {
        val name = createProfile()
        val original = webs().single()
        loaded(original)
        ui.onNodeWithContentDescription("地址栏").performClick()
        ui.onNodeWithContentDescription("编辑网址").performTextReplacement(Address.CHECK + "tab-history")
        ui.onNodeWithContentDescription("编辑网址").performImeAction()
        ui.waitUntil(5000) { js(original, "location.pathname") == "\"/tab-history\"" }
        loaded(original)
        js(original, """
            document.title='Original'; window.tabValue='kept';
            document.body.innerHTML+='<input id="tab-form" value="unsent">';
            localStorage.setItem('tabs-probe','shared');
        """.trimIndent())
        menu("新标签页")
        count(2)
        ui.onNodeWithText("环境自检").performClick()
        ui.waitUntil(5000) { webs().size == 2 }
        val second = webs().single { it !== original }
        loaded(second)
        assertEquals("\"shared\"", js(second, "localStorage.getItem('tabs-probe')"))
        ui.onNodeWithContentDescription("标签页").performClick()
        ui.onNodeWithText("1. Original").performClick()
        assertTrue(webs().any { it === original })
        assertEquals("[\"kept\",\"unsent\",\"/tab-history\"]",
            js(original, "[window.tabValue,document.getElementById('tab-form').value,location.pathname]"))
        ui.waitUntil(5000) { ui.runOnIdle { original.canGoBack() } }
        ui.onNodeWithContentDescription("前进").assertIsNotEnabled()
        ui.onNodeWithContentDescription("后退").performClick()
        ui.waitUntil(5000) { js(original, "location.pathname") == "\"/\"" }
        ui.onNodeWithContentDescription("标签页").performClick()
        ui.onNodeWithContentDescription("关闭标签页 2").performClick()
        ui.onNodeWithText("完成").performClick()
        count(1)
        ui.waitUntil(5000) { webs().size == 1 }
        menu("关闭标签页")
        count(1)
        ui.onNodeWithText("搜索或输入网址").assertExists()
        ui.waitUntil(5000) { webs().isEmpty() }
        deleteProfile(name)
    }

    @Test fun userPopupKeepsOpenerAndCanCloseWithoutLosingTheParent() {
        val name = createProfile()
        val original = webs().single()
        loaded(original)
        js(original, """
            document.title='Parent'; window.parentValue='alive';
            window.unsolicited=window.open('${Address.CHECK}');
        """.trimIndent())
        count(1)
        assertEquals("true", js(original, "window.unsolicited===null"))
        js(original, """
            let a=document.createElement('a');a.href='${Address.CHECK}';a.target='_blank';
            a.style='position:fixed;inset:0;z-index:2147483647;background:white';
            a.textContent='Open';document.body.appendChild(a);
        """.trimIndent())
        tap(original)
        count(2)
        ui.waitUntil(5000) { webs().size == 2 }
        val child = webs().single { it !== original }
        loaded(child)
        // Use window.open explicitly for an opener relationship (modern anchors
        // use implicit noopener); the target=_blank link above still opens a tab.
        js(child, "window.close()")
        count(1)
        assertEquals("\"alive\"", js(original, "window.parentValue"))
        js(original, """
            document.querySelector('a').remove();
            let b=document.createElement('button');b.style='position:fixed;inset:0;z-index:2147483647';
            b.onclick=()=>window.open('${Address.CHECK}','_blank','width=240,height=320');document.body.appendChild(b);
        """.trimIndent())
        tap(original)
        count(2)
        ui.waitUntil(5000) { webs().size == 2 }
        val popup = webs().single { it !== original }
        loaded(popup)
        assertEquals("\"alive\"", js(popup, "window.opener.parentValue"))
        js(popup, "window.close()")
        count(1)
        deleteProfile(name)
    }
}
