package app.multishell.browser

import android.view.KeyEvent
import android.view.WindowInsets
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class BrowserFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun waitForKeyboardToClose() {
        // The system IME can still be animating even after Compose becomes idle.
        ui.waitUntil(timeoutMillis = 5000) {
            ui.runOnIdle {
                ui.activity.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == false
            }
        }
        ui.waitForIdle()
    }

    private fun enterProfileName(name: String) {
        val field = ui.onAllNodes(hasSetTextAction())[0]
        field.performTextInput(name)
        ui.runOnUiThread { ui.activity.window.insetsController?.hide(WindowInsets.Type.ime()) }
        waitForKeyboardToClose()
    }

    private fun storageMarkers(): List<String> {
        val result = java.util.concurrent.CompletableFuture<String>()
        fun findWeb(view: android.view.View): android.webkit.WebView? {
            if (view is android.webkit.WebView) return view
            if (view is android.view.ViewGroup) {
                for (index in 0 until view.childCount) findWeb(view.getChildAt(index))?.let { return it }
            }
            return null
        }
        ui.runOnUiThread {
            val web = findWeb(ui.activity.window.decorView)
            if (web == null) result.complete("[]")
            else web.evaluateJavascript(
                "['cookie','storage','database'].map(id => document.getElementById(id)?.textContent || '')"
            ) { result.complete(it) }
        }
        val values = org.json.JSONArray(result.get(5, java.util.concurrent.TimeUnit.SECONDS))
        return List(values.length()) { values.getString(it) }
    }

    private fun awaitStorageMarkers(): List<String> {
        var markers = emptyList<String>()
        ui.waitUntil(timeoutMillis = 15000) {
            markers = storageMarkers()
            markers.size == 3 && markers.all { it.matches(Regex("[0-9A-F]{8}-[0-9A-F]{4}")) }
        }
        return markers
    }

    @Test
    fun siteDataSurvivesExitAndActivityRecreationUntilManualClear() {
        val name = "Keep-" + System.nanoTime().toString().takeLast(6)
        ui.onNodeWithText("新建环境").performClick()
        enterProfileName(name)
        ui.onNodeWithText("创建环境").performClick()
        waitForKeyboardToClose()
        ui.onNodeWithContentDescription(name + "的环境自检").performScrollTo().performClick()
        val first = awaitStorageMarkers()
        ui.onNodeWithContentDescription("返回环境列表").performClick()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithContentDescription(name + "的环境自检").performScrollTo().performClick()
        org.junit.Assert.assertEquals(first, awaitStorageMarkers())
        ui.onNodeWithContentDescription("返回环境列表").performClick()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("清除网站数据").performClick()
        ui.onNodeWithText("确认清除网站数据").performClick()
        ui.onNodeWithContentDescription(name + "的环境自检").performScrollTo().performClick()
        val cleared = awaitStorageMarkers()
        first.indices.forEach { org.junit.Assert.assertNotEquals(first[it], cleared[it]) }
        ui.onNodeWithContentDescription("返回环境列表").performClick()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("删除环境").performClick()
        ui.onNodeWithText("确认删除环境").performClick()
    }

    @Test
    fun engineManagerAndLanguageSwitch() {
        ui.onNodeWithContentDescription("内核管理").performClick()
        ui.onNodeWithText("内核类型").performClick()
        ui.onNodeWithText("Firefox · Gecko").performClick()
        ui.onNodeWithText("内核版本").performClick()
        ui.onNodeWithText("161.0 · 可下载").performClick()
        ui.onNodeWithText("下载 161.0").assertExists()
        ui.onNodeWithText("内核版本").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("152")
        ui.onNodeWithText("152.0 · 可下载").performClick()
        ui.onNodeWithText("从本地导入 ZIP").assertExists()
        ui.onNodeWithText("下载 152.0").assertExists()
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithText("EN").performClick()
        ui.onNodeWithText("New profile").assertExists()
        ui.onNodeWithText("中").performClick()
        ui.onNodeWithText("新建环境").assertExists()
    }

    @Test
    fun choosePresetAndCreateWithoutTypingAgent() {
        val name = "中文环境" + System.nanoTime().toString().takeLast(6)
        ui.onNodeWithText("新建环境").performClick()
        enterProfileName(name)
        ui.onNodeWithText("User-Agent").performScrollTo().performClick()
        ui.onNodeWithText("Pixel 9 · Android 15").performScrollTo().performClick()
        ui.onNodeWithText("Android").assertExists()
        ui.onNodeWithText("创建环境").performClick()
        waitForKeyboardToClose()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("删除环境").performClick()
        ui.onNodeWithText("确认删除环境").performClick()
        ui.onNodeWithText(name).assertDoesNotExist()
    }

    @Test
    fun filterPhonesByBrandAndCodeAndOpenTheSavedModel() {
        val name = "Phone-" + System.nanoTime().toString().takeLast(6)
        ui.onNodeWithText("新建环境").performClick()
        enterProfileName(name)
        ui.onNodeWithText("User-Agent").performScrollTo().performClick()
        ui.onNodeWithText("三星").performClick()
        ui.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("sms938b")
        ui.onNodeWithText("Galaxy S25 Ultra · Android 15").performClick()
        waitForKeyboardToClose()
        ui.onNodeWithText("Android").assertExists()
        ui.onNodeWithText("创建环境").performClick()
        waitForKeyboardToClose()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("编辑环境").performClick()
        ui.onNodeWithText("Galaxy S25 Ultra · Android 15").performScrollTo().assertIsDisplayed()
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("删除环境").performClick()
        ui.onNodeWithText("确认删除环境").performClick()
    }

    @Test
    fun repeatedEnterAfterAddressSubmissionDoesNotExit() {
        val name = "Enter-" + System.nanoTime().toString().takeLast(6)
        ui.onNodeWithText("新建环境").performClick()
        enterProfileName(name)
        ui.onNodeWithText("创建环境").performClick()
        waitForKeyboardToClose()
        ui.onNodeWithText(name).performScrollTo().performClick()
        val input = InstrumentationRegistry.getInstrumentation()
        // An early key before the editor takes focus must not activate "All profiles".
        ui.onNodeWithContentDescription("地址栏").assertExists()
        repeat(2) { input.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER) }
        ui.onNodeWithContentDescription("返回环境列表").assertExists().assert(!isFocused())
        for (code in listOf(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)) {
            if (ui.onAllNodesWithContentDescription("地址栏").fetchSemanticsNodes().isNotEmpty()) {
                ui.onNodeWithContentDescription("地址栏").performClick()
            }
            ui.onNodeWithContentDescription("编辑网址").assertIsFocused().performTextReplacement(Address.CHECK)
            input.sendKeyDownUpSync(code)
            ui.onNodeWithContentDescription("地址栏").assertTextEquals(Address.CHECK)
            ui.onNodeWithContentDescription("返回环境列表").assertExists().assert(!isFocused())
            input.sendKeyDownUpSync(code)
            ui.onNodeWithContentDescription("地址栏").assertTextEquals(Address.CHECK)
        }
        ui.onNodeWithContentDescription("返回环境列表").performClick()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("删除环境").performClick()
        ui.onNodeWithText("确认删除环境").performClick()
    }

    @Test
    fun changingVendorReplacesRendererAndFiltersTheList() {
        ui.onNodeWithText("新建环境").performClick()
        ui.onNodeWithText("隐私图形").performClick()
        ui.onNodeWithText("WebGL").performClick()
        ui.onNodeWithText("选择厂商和渲染器").performClick()
        ui.onNodeWithText("厂商").performClick()
        ui.onNodeWithText("NVIDIA Corporation").performScrollTo().performClick()
        ui.onNodeWithText("NVIDIA GeForce RTX 3060").assertExists()
        ui.onNodeWithText("渲染器").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("4070")
        ui.onNodeWithText("NVIDIA GeForce RTX 4070").performClick()
        ui.onNodeWithText("厂商").performClick()
        ui.onNodeWithText("ARM").performClick()
        ui.onNodeWithText("Mali-G715").assertExists()
        ui.onNodeWithText("NVIDIA GeForce RTX 4070").assertDoesNotExist()
        ui.onNodeWithText("渲染器").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("4070")
        ui.onNodeWithText("没有匹配项").assertExists()
    }

    @Test
    fun webAndInterfaceLanguagesShareTheSearchableCatalog() {
        ui.onNodeWithText("新建环境").performClick()
        ui.onNodeWithText("地区显示").performClick()
        ui.onNodeWithText("跟随网页语言").assertExists()
        for ((title, tag) in listOf("网页语言" to "ja-JP", "界面语言" to "fr-FR")) {
            ui.onNodeWithText(title).performScrollTo().performClick()
            ui.onNode(hasSetTextAction()).performTextInput(tag)
            ui.onNode(hasText(tag, substring = true) and hasClickAction() and !hasSetTextAction()).performClick()
        }
        ui.onNodeWithText("ja-JP", substring = true).assertExists()
        ui.onNodeWithText("fr-FR", substring = true).assertExists()
    }

    @Test
    fun setDevicePreviewAndCheckFromEditor() {
        val name = "Device-" + System.nanoTime().toString().takeLast(6)
        ui.onNodeWithText("新建环境").performClick()
        enterProfileName(name)
        ui.onNodeWithText("设备特征").performClick()
        ui.onNodeWithText("选择设备模板").performClick()
        ui.onNodeWithText("Pixel 9 · Android 15").performScrollTo().performClick()
        ui.onNodeWithText("特征摘要").performClick()
        ui.onNodeWithText("412 × 915").assertExists()
        ui.onNodeWithText("Linux; Android 15; Pixel 9").assertExists()
        ui.onNodeWithText("完成").performClick()
        ui.onNodeWithText("保存并自检").performClick()
        ui.onNodeWithContentDescription("地址栏").assertTextEquals(Address.CHECK)
        ui.onNodeWithContentDescription("返回环境列表").performClick()
        ui.onNodeWithContentDescription(name + "的环境自检").performScrollTo().performClick()
        ui.onNodeWithContentDescription("地址栏").assertTextEquals(Address.CHECK)
        ui.onNodeWithContentDescription("返回环境列表").performClick()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("删除环境").performClick()
        ui.onNodeWithText("确认删除环境").performClick()
    }

    @Test
    fun createBrowseReplaceAddressAndDelete() {
        val name = "Test-" + System.currentTimeMillis()
        ui.onNodeWithText("新建环境").performClick()
        enterProfileName(name)
        ui.onNodeWithText("创建环境").performClick()
        waitForKeyboardToClose()
        ui.onNodeWithText(name).performScrollTo().assertIsDisplayed().performClick()
        ui.onNodeWithText("环境自检").performClick()
        ui.onNodeWithContentDescription("地址栏").assertTextEquals(Address.CHECK).performClick()
        val editor = ui.onNodeWithContentDescription("编辑网址")
        editor.assertIsFocused()
        editor.performTextInput("check.multishell.invalid/test")
        editor.assertTextEquals("check.multishell.invalid/test")
        editor.performImeAction()
        ui.onNodeWithContentDescription("地址栏").assertTextEquals(Address.CHECK + "test")
        ui.onNodeWithContentDescription("添加书签").performClick()
        ui.onNodeWithContentDescription("主页").performClick()
        ui.onNodeWithText("check.multishell.invalid/test").assertExists()
        ui.onNodeWithContentDescription("返回环境列表").performClick()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("删除环境").performClick()
        ui.onNodeWithText("确认删除环境").performClick()
        ui.onNodeWithText(name).assertDoesNotExist()
    }
}
