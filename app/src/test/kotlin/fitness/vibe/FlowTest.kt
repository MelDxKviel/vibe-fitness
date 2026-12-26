package fitness.vibe

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-rRU-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun find(label: String): SemanticsNodeInteraction {
        ui.waitUntil(15_000) {
            ui.onAllNodesWithText(label, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
        return ui.onNodeWithText(label, ignoreCase = true)
    }

    private fun tap(label: String) = find(label).performScrollTo().performClick()

    @OptIn(ExperimentalTestApi::class)
    private fun screen(name: String) {
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        val bitmap = ui.runOnIdle {
            val root = ui.activity.window.decorView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun createTrainAndFinish() {
        val store = Store.get(ui.activity)
        fun state() = requireNotNull(store.state.value)

        find("Создай персонажа").assertIsDisplayed()
        screen("01-setup")
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("Алекс")
        repeat(3) { tap("Далее") }
        tap("Создать персонажа")

        find("Начать тренировку")
        assertEquals("Алекс", state().profile.name)
        assertTrue(state().epoch.isNotBlank())
        screen("02-home")
        tap("Начать тренировку")

        find("Разминка").assertIsDisplayed()
        val id = requireNotNull(state().active).id
        assertEquals(Phase.WARMUP, state().active?.current?.phase)
        tap("Выполнено")
        find("2–3")
        assertEquals(Phase.WORK, state().active?.current?.phase)
        screen("03-work")
        tap("2–3")
        tap("Выполнено")
        find("Закончить отдых")
        assertEquals(2, state().active?.work?.single()?.rir)
        screen("04-rest")

        tap("Завершить")
        find("Подтвердить").performClick()
        find("Тренировка завершена").assertIsDisplayed()
        assertNull(state().active)
        val saved = state().history.single()
        assertEquals(id, saved.id)
        assertEquals(2, saved.logs.size)
        assertEquals(1, saved.work.size)
        assertTrue(saved.earnedXp > 0)
        assertTrue(saved.ended >= saved.started)
        screen("05-results")
        tap("На главную")
        ui.onNodeWithText("Дневник").performClick()
        tap("Отчёт для ChatGPT")
        find("Скопировать отчёт для ChatGPT").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Главная").performClick()
        ui.onNodeWithContentDescription("Настройки").performScrollTo().performClick()
        tap("Тёмная")
        ui.waitUntil(10000) {
            ui.onAllNodesWithText("Тёмная").fetchSemanticsNodes().isNotEmpty() && state().settings.theme == 2
        }
        tap("  Назад")
        find("Начать тренировку")
        screen("06-dark")
        tap("Восстановление мышц")
        find("Спереди").assertIsDisplayed()
        screen("07-recovery")
    }
}
