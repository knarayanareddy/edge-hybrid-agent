package com.edgehybrid.agent.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatCascadeInstrumentedTest {
    @Test
    fun deletingSessionCascadesOnlyItsMessages() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, ChatDatabase::class.java).build()
        try {
            db.openHelper.readableDatabase.query("PRAGMA foreign_keys").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals("Room must enforce foreign keys", 1, cursor.getInt(0))
            }
            val dao = db.chatDao()
            dao.insertSession(ChatSessionEntity(id = "a", title = "A"))
            dao.insertSession(ChatSessionEntity(id = "b", title = "B"))
            dao.insertMessage(ChatMessageEntity(id = "1", sessionId = "a", role = "user", content = "one"))
            dao.insertMessage(ChatMessageEntity(id = "2", sessionId = "b", role = "user", content = "two"))
            dao.deleteSession("a")
            assertEquals(0, dao.getMessagesListForSession("a").size)
            assertEquals(1, dao.getMessagesListForSession("b").size)
        } finally {
            db.close()
        }
    }
}
