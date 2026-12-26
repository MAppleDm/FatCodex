package dev.dietapp.data.sync

import android.app.Notification
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.dietapp.data.TestEnv
import dev.dietapp.data.domain.AgentStatus
import dev.dietapp.data.domain.AgentStep
import dev.dietapp.data.domain.MessageSource
import dev.dietapp.data.local.AppMode
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentWorkTest {
    private lateinit var env: TestEnv

    @Before fun setUp() {
        env = TestEnv()
        env.mode.set(AppMode.Local)
        env.secrets.saveKey("sk-local-test-key-123456")
    }

    @After fun tearDown() = env.close()

    @Test fun `each job reads the oldest message and an extra wakeup cannot replay one`() = runBlocking {
        val now = ZonedDateTime.now(env.clock)
        for (text in listOf("first", "second")) {
            env.diary.sendMessage(text, null, now.toLocalDate(), now, MessageSource.Text)
            env.clock.advanceSeconds(1)
            env.enqueue(200, """{"choices":[{"message":{"content":"ok"}}]}""")
        }
        env.localEngine.run(limit = 1)
        assertEquals("second", env.db.outbox().queued().single().text)
        env.localEngine.run(limit = 1)
        env.localEngine.run(limit = 1)
        assertTrue(env.db.outbox().queued().isEmpty())
        assertEquals(env.journal.read(), 2, env.server.requestCount)
        assertEquals(2, env.db.notes().forDay(now.toLocalDate().toString()).size)
    }

    @Test fun `ongoing notification hides details, shows retries and disappears on completion`() = runTest {
        val notifications = AgentNotifications(env.context, env.activity)
        val manager = env.context.getSystemService(NotificationManager::class.java)
        fun current() = manager.activeNotifications.single().notification
        notifications.duringProcessing(foreground = false) {
            yield()
            env.activity.report("private", AgentStatus(AgentStep.ReadPage, "private.site"))
            yield()
            assertTrue(current().flags and Notification.FLAG_ONGOING_EVENT != 0)
            assertFalse(current().extras.getString(Notification.EXTRA_TEXT)!!.contains("private"))
            env.activity.report("private", AgentStatus(AgentStep.Retrying, "2/3"))
            yield()
            assertTrue(current().extras.getString(Notification.EXTRA_TEXT)!!.contains("2/3"))
            env.activity.clear("private")
        }
        assertTrue(manager.activeNotifications.isEmpty())
    }
}
