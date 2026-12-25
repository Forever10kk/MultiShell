package app.multishell.browser

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class BrowserFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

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
        ui.onAllNodes(hasSetTextAction())[0].performTextInput(name)
        ui.onNodeWithText("User-Agent").performScrollTo().performClick()
        ui.onNodeWithText("Pixel 9 · Android 15").performScrollTo().performClick()
        ui.onNodeWithText("Android").assertExists()
        ui.onNodeWithText("创建环境").performClick()
        ui.onNodeWithContentDescription(name + "的更多操作").performScrollTo().performClick()
        ui.onNodeWithText("删除环境").performClick()
        ui.onNodeWithText("确认删除环境").performClick()
        ui.onNodeWithText(name).assertDoesNotExist()
    }

    @Test
    fun createBrowseReplaceAddressAndDelete() {
        val name = "Test-" + System.currentTimeMillis()
        ui.onNodeWithText("新建环境").performClick()
        ui.onAllNodes(hasSetTextAction())[0].performTextInput(name)
        ui.onNodeWithText("创建环境").performClick()
        ui.onNodeWithText(name).performScrollTo().performClick()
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
