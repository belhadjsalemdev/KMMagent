package io.kmmagent.tools

import io.kmmagent.api.AgentTool
import io.kmmagent.models.ToolResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToolTest {

    @Test
    fun `echo tool returns message with prefix`() = runBlocking {
        val tool = EchoTool()
        val input = buildJsonObject { put("message", "Hello World") }
        
        val result = tool.execute(input)
        
        assertEquals("Echo: Hello World", result.output)
        assertTrue(!result.isError)
    }

    @Test
    fun `echo tool handles missing message`() = runBlocking {
        val tool = EchoTool()
        val input = buildJsonObject { }
        
        val result = tool.execute(input)
        
        assertEquals("Echo: no message", result.output)
    }

    @Test
    fun `calculator tool adds correctly`() = runBlocking {
        val tool = CalculatorTool()
        val input = buildJsonObject {
            put("operation", "add")
            put("a", "5")
            put("b", "3")
        }
        
        val result = tool.execute(input)
        
        assertEquals("8.0", result.output)
    }

    @Test
    fun `calculator tool subtracts correctly`() = runBlocking {
        val tool = CalculatorTool()
        val input = buildJsonObject {
            put("operation", "subtract")
            put("a", "10")
            put("b", "4")
        }
        
        val result = tool.execute(input)
        
        assertEquals("6.0", result.output)
    }

    @Test
    fun `calculator tool multiplies correctly`() = runBlocking {
        val tool = CalculatorTool()
        val input = buildJsonObject {
            put("operation", "multiply")
            put("a", "6")
            put("b", "7")
        }
        
        val result = tool.execute(input)
        
        assertEquals("42.0", result.output)
    }

    @Test
    fun `calculator tool divides correctly`() = runBlocking {
        val tool = CalculatorTool()
        val input = buildJsonObject {
            put("operation", "divide")
            put("a", "20")
            put("b", "4")
        }
        
        val result = tool.execute(input)
        
        assertEquals("5.0", result.output)
    }

    @Test
    fun `calculator tool handles division by zero`() = runBlocking {
        val tool = CalculatorTool()
        val input = buildJsonObject {
            put("operation", "divide")
            put("a", "10")
            put("b", "0")
        }
        
        val result = tool.execute(input)
        
        assertTrue(result.isError)
        assertTrue(result.output.contains("zero"))
    }

    @Test
    fun `calculator tool handles invalid operation`() = runBlocking {
        val tool = CalculatorTool()
        val input = buildJsonObject {
            put("operation", "modulo")
            put("a", "10")
            put("b", "3")
        }
        
        val result = tool.execute(input)
        
        assertTrue(result.isError)
        assertTrue(result.output.contains("Unknown"))
    }

    @Test
    fun `always fail tool returns error`() = runBlocking {
        val tool = AlwaysFailTool()
        val input = buildJsonObject { }
        
        val result = tool.execute(input)
        
        assertTrue(result.isError)
    }

    @Test
    fun `tool has correct schema`() = runBlocking {
        val tool = EchoTool()
        
        assertTrue(tool.schema.containsKey("properties"))
    }

    @Test
    fun `mock tool executes custom function`() = runBlocking {
        val tool = MockTool(
            name = "custom",
            description = "Custom mock tool",
            executeFn = { input -> ToolResult(output = "Custom: ${input["value"]?.jsonPrimitive?.content}") }
        )
        
        val input = buildJsonObject { put("value", "test") }
        val result = tool.execute(input)
        
        assertTrue(result.output.contains("test"))
    }
}