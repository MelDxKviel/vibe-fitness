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
import org.robolectric.Shadows.shadowOf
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
    private fun screen(name: String, guide: Boolean = false) {
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        val bitmap = ui.runOnIdle {
            val root = if (guide) requireNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog().window).decorView
                else ui.activity.window.decorView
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
        tap("Запустить отсчёт")
        find("Сбросить отсчёт")
        screen("19-timer")
        assertTrue(requireNotNull(state().active).timerUntil > 0)
        tap("Пауза")
        tap("Продолжить")
        tap("Сбросить отсчёт")
        find("Запустить отсчёт")
        assertEquals(0L, state().active?.timerUntil)
        tap("Техника")
        find(techniqueGuides.getValue("warm").setup)
        ui.onNodeWithContentDescription("Закрыть технику").performClick()
        val id = requireNotNull(state().active).id
        assertEquals(Phase.WARMUP, state().active?.current?.phase)
        tap("Выполнено")
        find("2–3")
        assertEquals(Phase.WORK, state().active?.current?.phase)
        screen("03-work")
        tap("2–3")
        val originalSlot = requireNotNull(state().active?.current)
        val technique = techniqueGuides.getValue(originalSlot.exercise.id)
        ui.onAllNodesWithText("+")[0].performClick()
        ui.onAllNodesWithText("+")[1].performClick()
        tap("Техника")
        find(technique.setup)
        screen("15-guide",true)
        ui.onNodeWithContentDescription("Увеличить · Движение").performClick()
        find("Оба кадра")
        screen("16-zoom",true)
        ui.onNodeWithContentDescription("Сменить фазу").performClick()
        find(technique.setup)
        tap("Оба кадра")
        tap("Источники")
        find(technique.sources.first().label).performScrollTo().assertIsDisplayed()
        ui.onNodeWithContentDescription("Закрыть технику").performClick()
        assertEquals(originalSlot, state().active?.current)
        find((originalSlot.reps + 1).toString()).assertIsDisplayed()
        tap("Выполнено")
        find("Закончить отдых")
        assertEquals(2, state().active?.work?.single()?.rir)
        val logged = requireNotNull(state().active).work.single()
        assertEquals(originalSlot.reps + 1, logged.reps)
        assertTrue(logged.kg > 0)
        screen("04-rest")
        val resting = requireNotNull(state().active)
        tap("Техника")
        find(techniqueGuides.getValue(resting.current!!.exercise.id).move)
        ui.onNodeWithContentDescription("Закрыть технику").performClick()
        assertEquals(resting, state().active)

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
        find("Проверить обновления").performScrollTo().assertIsDisplayed()
        screen("20-settings")
        tap("Данные и резервная копия")
        find("Подключить хранилище").assertIsDisplayed()
        find("Восстановить из облака").assertIsDisplayed()
        screen("21-backup")
        tap("  Назад")
        tap("Тёмная")
        ui.waitUntil(10000) {
            ui.onAllNodesWithText("Тёмная").fetchSemanticsNodes().isNotEmpty() && state().settings.theme == 2
        }
        tap("  Назад")
        find("Посмотреть план")
        screen("06-dark")
        tap("Восстановление мышц")
        find("Спереди").assertIsDisplayed()
        screen("07-recovery")
        tap("  Назад")
        tap("В норме")
        find("✓  В норме   ·   Изменить")
        assertTrue(state().checks.last().daily)
        exploreSeason(store, state())
    }

    private fun exploreSeason(store: Store, initial: State) {
        val now = System.currentTimeMillis()
        val day = 86400000L
        val lifts = Coach.catalog.filter { !it.timed && it.step > 0 }.take(4)
        var sample = initial.copy(history = emptyList(), profile = initial.profile.copy(created = now - 110*day))
        repeat(36) { i ->
            val t = now - (36-i)*3*day
            val slots = List(6 + i/6 + i%3) { j -> Slot(lifts[j%lifts.size],8+i%4,10.0 + (i/5)*2.5) }
            val workout = Session(t - 1800000, slots, ended = t, logs = slots.map { Log(it,t,rir = 3) })
            val entry = workout.copy(earnedXp = Progress.award(sample,workout))
            sample = sample.copy(history = sample.history + entry)
        }
        val checks = listOf(CheckIn(now - day*55,cardioSeconds = 600),
            CheckIn(now - day*2,daily = true),
            CheckIn(now - day, cardioSeconds = 535, mobility = mapOf(Muscle.BACK to 2,
                Muscle.SHOULDERS to 1, Muscle.GLUTES to 1, Muscle.LEGS to 1)))
        store.update { sample.copy(checks = checks + sample.checks) }
        find("Над облаками")
        tap("  Мой герой")
        tap("Она")
        ui.onNodeWithContentDescription("Неоновая крыша").performScrollTo().performClick()
        tap("Сохранить стиль")
        find("Стиль сохранён")
        assertEquals(Look(true,-1,2),store.state.value?.look)
        find("Мой герой").performScrollTo()
        screen("08-style")
        tap("Мой сезон")
        find("Задания")
        screen("09-season")
        tap("Коллекция")
        find("Путь по побережью")
        screen("10-unlocks")
        tap("  Назад")
        find("Неоновая крыша")
        ui.onNodeWithText("Навыки").performClick()
        find("Дерево способностей")
        tap("Подтвердить")
        find("Снять отметку")
        ui.onNodeWithContentDescription("Дальний маршрут · порог 75").performClick()
        find("Дальний маршрут")
        screen("11-tree")
        ui.onNodeWithText("Дневник").performClick()
        tap("Всё время")
        find("36 / 36")
        ui.onAllNodesWithText("←")[0].performClick()
        find("35 / 36")
        screen("12-history")
        ui.onNodeWithText("Зал").performClick()
        tap("Почему так?")
        find("Ближайшая цель").performScrollTo()
        screen("13-coach")
        tap("Каталог")
        find("Добавить в план")
        screen("17-library")
        ui.onNode(hasSetTextAction()).performTextInput("присед с гант")
        ui.onNodeWithContentDescription("Техника · Присед с гантелью").performScrollTo().performClick()
        find(techniqueGuides.getValue("goblet").move)
        screen("18-goblet",true)
        ui.onNodeWithContentDescription("Закрыть технику").performClick()

        // A complete first plan crosses the first XP threshold.
        val sessions = List(3) { Slot(lifts[it],8,10.0) }
        val finalSet = Session(now - 1200000L, sessions,
            logs = sessions.take(2).map { Log(it,now-120000L,rir = 3) })
        store.update { initial.copy(history = emptyList(), active = finalSet) }
        tap("2–3")
        tap("Выполнено")
        find("Новый уровень!").assertIsDisplayed()
        assertEquals(1, store.state.value?.history?.single()?.levelAfter)
        screen("14-level")
        tap("На главную")
        ui.onAllNodesWithText("Готово")[0].performScrollTo().performClick()
        find("Прибой")
        assertEquals(1, journey(requireNotNull(store.state.value),System.currentTimeMillis()).outfit(-1))
        store.update { initial.copy(epoch = uid(), revision = 900) }
        ui.waitUntil(10_000) {
            ui.waitForIdle()
            (store.state.value?.revision ?: 0) >= 901L
        }
        assertEquals(901L, store.state.value?.revision)
        assertEquals(initial.history, store.state.value?.history)
        verifyNotifications(store)
    }

    private fun verifyNotifications(store: Store) {
        val app = ui.activity.application as PhoneApp
        val notifications = app.getSystemService(android.app.NotificationManager::class.java)
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        shadowOf(app).denyPermissions(permission)
        store.update { it.copy(settings = it.settings.copy(workoutNotifications = true)) }
        ui.waitUntil(10_000) {
            ui.waitForIdle()
            store.state.value!!.settings.workoutNotifications
        }
        store.dispatch(Action(Kind.START))
        tap("Запустить отсчёт")
        find("Сбросить отсчёт")
        assertTrue(notifications.activeNotifications.isEmpty())
        shadowOf(app).grantPermissions(permission)
        ui.runOnIdle { app.refreshAlerts() }
        val live = notifications.activeNotifications.single().notification
        assertTrue(live.extras.getBoolean(android.app.Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(live.extras.getBoolean(android.app.Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        tap("Пауза")
        find("Продолжить")
        assertFalse(notifications.activeNotifications.single().notification.extras
            .getBoolean(android.app.Notification.EXTRA_SHOW_CHRONOMETER))
        store.dispatch(Action(Kind.FINISH))
        ui.waitUntil(10_000) {
            ui.waitForIdle()
            store.state.value?.active == null && notifications.activeNotifications.isEmpty()
        }
    }
}
