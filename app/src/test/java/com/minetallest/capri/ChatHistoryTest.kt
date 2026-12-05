package com.minetallest.capri

import com.minetallest.capri.data.ChatHistory
import com.minetallest.capri.data.StoredMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ChatHistoryTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun conversationSurvivesARestart() {
        val file = File(tmp.root, "chat.json")
        val turns = listOf(
            StoredMessage(user = true, text = "hello"),
            StoredMessage(user = false, text = "hi, how can I help?"),
            StoredMessage(user = true, text = "plan my week"),
            StoredMessage(user = false, text = "Refused the key", error = true),
        )
        ChatHistory.save(file, turns)
        assertTrue(file.exists())
        val back = ChatHistory.load(file)
        assertEquals(turns, back)
        assertEquals(false, back[1].user)
        assertEquals(true, back[3].error)
    }

    @Test fun blankTurnsAreDroppedAndAMissingFileIsEmpty() {
        val file = File(tmp.root, "chat.json")
        ChatHistory.save(file, listOf(StoredMessage(true, "kept"), StoredMessage(false, "   ")))
        assertEquals(listOf(StoredMessage(true, "kept")), ChatHistory.load(file))
        assertEquals(emptyList<StoredMessage>(), ChatHistory.load(File(tmp.root, "nope.json")))
    }

    @Test fun acorruptFileDoesNotCrashTheLaunch() {
        val file = File(tmp.root, "chat.json").apply { writeText("{ not json") }
        assertEquals(emptyList<StoredMessage>(), ChatHistory.load(file))
    }

    @Test fun theWriteLandsWholeAndLeavesNoTempBehind() {
        val file = File(tmp.root, "chat.json")
        ChatHistory.save(file, listOf(StoredMessage(true, "one"), StoredMessage(false, "two")))
        // The temp file is renamed into place, so nothing is left for the next read to trip over
        assertFalse(File(tmp.root, "chat.json.tmp").exists())
        assertEquals(2, ChatHistory.load(file).size)
        // A second save replaces the first completely
        ChatHistory.save(file, listOf(StoredMessage(true, "three")))
        assertEquals(listOf(StoredMessage(true, "three")), ChatHistory.load(file))
    }

    @Test fun aKillDuringTheWriteKeepsThePreviousConversation() {
        val file = File(tmp.root, "chat.json")
        ChatHistory.save(file, listOf(StoredMessage(true, "before")))
        // Simulating a kill between writing the temp file and the rename: the half-written temp is all that is left
        File(tmp.root, "chat.json.tmp").writeText("""{"messages":[{"user":true,"text":"hal""")
        assertEquals(listOf(StoredMessage(true, "before")), ChatHistory.load(file))
        // ...and the next save still works, overwriting the abandoned temp
        ChatHistory.save(file, listOf(StoredMessage(true, "after")))
        assertEquals(listOf(StoredMessage(true, "after")), ChatHistory.load(file))
    }
}
