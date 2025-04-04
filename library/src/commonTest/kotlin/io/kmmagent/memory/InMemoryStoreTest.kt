package io.kmmagent.memory

import io.kmmagent.models.MemoryEntry
import io.kmmagent.models.ToolCall
import io.kmmagent.models.ToolResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class InMemoryStoreTest {

    @Test
    fun `append adds entry to store`() = runBlocking {
        val store = InMemoryStore()
        store.append(MemoryEntry.userMessage("Hello"))
        
        val history = store.getHistory()
        assertEquals(1, history.size)
        assertEquals("Hello", history.first().content)
    }

    @Test
    fun `getHistory returns limited entries`() = runBlocking {
        val store = InMemoryStore()
        repeat(100) { i ->
            store.append(MemoryEntry.userMessage("Message $i"))
        }
        
        val history = store.getHistory(limit = 10)
        assertEquals(10, history.size)
    }

    @Test
    fun `search finds matching entries`() = runBlocking {
        val store = InMemoryStore()
        store.append(MemoryEntry.userMessage("Hello world"))
        store.append(MemoryEntry.userMessage("Goodbye"))
        store.append(MemoryEntry.userMessage("Hello friend"))
        
        val results = store.search("Hello", topK = 5)
        assertTrue(results.size >= 1)
    }

    @Test
    fun `clear removes all entries`() = runBlocking {
        val store = InMemoryStore()
        store.append(MemoryEntry.userMessage("Test"))
        store.clear()
        
        val history = store.getHistory()
        assertTrue(history.isEmpty())
    }

    @Test
    fun `append assigns unique ids`() = runBlocking {
        val store = InMemoryStore()
        store.append(MemoryEntry.userMessage("First"))
        store.append(MemoryEntry.userMessage("Second"))
        store.append(MemoryEntry.userMessage("Third"))
        
        val history = store.getHistory()
        assertEquals(3, history.size)
        // Check that IDs are different
        val ids = history.map { it.id }.toSet()
        assertEquals(3, ids.size)
    }

    @Test
    fun `search is case insensitive`() = runBlocking {
        val store = InMemoryStore()
        store.append(MemoryEntry.userMessage("HELLO world"))
        store.append(MemoryEntry.userMessage("hello again"))
        
        val results = store.search("hello", topK = 5)
        assertEquals(2, results.size)
    }

    @Test
    fun `getHistory returns entries in order`() = runBlocking {
        val store = InMemoryStore()
        store.append(MemoryEntry.userMessage("First"))
        store.append(MemoryEntry.userMessage("Second"))
        store.append(MemoryEntry.userMessage("Third"))
        
        val history = store.getHistory()
        
        // Last entry should be most recent
        assertEquals("Third", history.last().content)
    }
}

class MemoryEntryTest {

    @Test
    fun `userMessage creates correct entry`() {
        val entry = MemoryEntry.userMessage("Hello")
        
        assertEquals(MemoryEntry.EntryType.USER_MESSAGE, entry.type)
        assertEquals("Hello", entry.content)
    }

    @Test
    fun `assistantMessage creates correct entry`() {
        val entry = MemoryEntry.assistantMessage("Hi there")
        
        assertEquals(MemoryEntry.EntryType.ASSISTANT_MESSAGE, entry.type)
        assertEquals("Hi there", entry.content)
    }

    @Test
    fun `toolUse creates correct entry`() {
        val toolCall = ToolCall("call_1", "echo", buildJsonObject { put("message", "hello") })
        val result = ToolResult(output = "executed: hello")
        val entry = MemoryEntry.toolUse(toolCall, result)
        
        assertEquals(MemoryEntry.EntryType.TOOL_USE, entry.type)
        assertTrue(entry.content.contains("echo"))
        assertEquals("executed: hello", entry.metadata["result"])
    }

    @Test
    fun `entries have different types`() {
        val types = MemoryEntry.EntryType.entries
        
        assertTrue(types.contains(MemoryEntry.EntryType.USER_MESSAGE))
        assertTrue(types.contains(MemoryEntry.EntryType.ASSISTANT_MESSAGE))
        assertTrue(types.contains(MemoryEntry.EntryType.TOOL_USE))
        assertTrue(types.contains(MemoryEntry.EntryType.TOOL_RESULT))
    }
}