package fitness.vibe

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

class RoundDevice : Application() {
    override fun onCreate() {
        super.onCreate()
        shadowOf(packageManager).setSystemFeature(PackageManager.FEATURE_WATCH,true)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = RoundDevice::class, qualifiers = "ru-rRU-w220dp-h220dp-round-watch-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatchFlowTest {
    @get:Rule val ui = createAndroidComposeRule<WatchActivity>()

    private fun find(text: String): SemanticsNodeInteraction {
        ui.waitUntil(15000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNodeWithText(text)
    }
    private fun tap(text: String) = find(text).performScrollTo().performClick()
    private fun capture(fileName: String) {
        ui.waitForIdle()
        ui.runOnIdle {
            val root = ui.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            val folder = File("build/screens").apply { mkdirs() }
            File(folder,fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
    }

    @Test fun offline() {
        val store = Store.get(ui.activity)
        find("Подключить")
        assertEquals(Side.WATCH, store.side)
        store.update { State(profile = Profile(name = "Алекс"), epoch = uid()) }
        find("Начать").assertIsDisplayed()
        capture("watch-home.png")
        tap("Начать")
        find("Разминка")
        val target = store.state.value!!.active!!.current!!.reps + 5
        tap("+")
        ui.onAllNodesWithText("$target с").assertCountEquals(2)
        tap("Таймер")
        find("Сброс").assertIsDisplayed()
        val timer = store.state.value!!.active!!
        assertEquals(target, timer.timerSeconds)
        assertTrue(timer.timerUntil > timer.started)
        ui.onNodeWithText("Всего · ", substring = true).assertIsDisplayed()
        capture("watch-timer.png")
        tap("Техника")
        find("Назад")
        ui.onNodeWithText("Таймер · ", substring = true).assertIsDisplayed()
        tap("Назад")
        tap("Пауза")
        find("Продолжить").assertIsDisplayed()
        ui.onNodeWithText("Сброс").assertDoesNotExist()
        ui.onNodeWithText("Всего · ", substring = true).assertDoesNotExist()
        val paused = store.state.value!!.active!!
        assertTrue(paused.pausedAt > 0)
        assertEquals(paused.timerLeft(paused.pausedAt), paused.timerLeft(paused.pausedAt + 90_000))
        tap("Продолжить")
        tap("Сброс")
        find("Таймер")
        assertEquals(0L, store.state.value!!.active!!.timerUntil)
        tap("Таймер")
        find("Сброс")
        tap("Готово")
        find("Сложность")
        capture("watch.png")
        val work = store.state.value!!.active!!
        assertEquals(target, work.logs.single().reps)
        assertEquals(0L, work.timerUntil)
        tap("Техника")
        find("Исходная поза").assertIsDisplayed()
        capture("watch-guide.png")
        find("Движение").performScrollTo().assertIsDisplayed()
        tap("Назад")
        find("Сложность")
        assertEquals(work, store.state.value?.active)
        tap("Готово")
        find("Отдых")
        assertEquals(Side.WATCH,store.state.value?.active?.owner)
        val rest = store.state.value!!.active!!
        tap("Техника")
        find("Назад")
        ui.onNodeWithText("Отдых · ", substring = true).assertIsDisplayed()
        tap("Назад")
        find("Отдых")
        assertEquals(rest, store.state.value?.active)
        tap("Завершить")
        find("Завершить занятие и сохранить результат?")
        tap("Завершить")
        find("Занятие завершено")
        val saved = store.state.value!!.history.single()
        assertTrue(saved.earnedXp > 0)
        assertEquals(Side.WATCH, saved.owner)
        assertNull(store.state.value?.active)
        find("+${saved.earnedXp} XP").assertIsDisplayed()
        capture("watch-reward.png")
        tap("Готово")
        find("Начать")
        assertEquals(1, store.state.value!!.history.size)
    }
}
