package io.kmmagent.tools

import io.kmmagent.api.AgentTool
import io.kmmagent.models.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class EchoTool : AgentTool {
    override val name: String = "echo"
    override val description: String = "Echo back the input message"
    
    override val schema: JsonObject = kotlinx.serialization.json.JsonObject(
        mapOf(
            "type" to kotlinx.serialization.json.JsonPrimitive("object"),
            "properties" to kotlinx.serialization.json.JsonObject(
                mapOf(
                    "message" to kotlinx.serialization.json.JsonObject(
                        mapOf(
                            "type" to kotlinx.serialization.json.JsonPrimitive("string"),
                            "description" to kotlinx.serialization.json.JsonPrimitive("Message to echo back")
                        )
                    )
                )
            )
        )
    )

    override suspend fun execute(input: JsonObject): ToolResult {
        val message = input["message"]?.jsonPrimitive?.content ?: "no message"
        return ToolResult(output = "Echo: $message")
    }
}

class CalculatorTool : AgentTool {
    override val name: String = "calculator"
    override val description: String = "Perform basic arithmetic operations"
    
    override val schema: JsonObject = kotlinx.serialization.json.JsonObject(
        mapOf(
            "type" to kotlinx.serialization.json.JsonPrimitive("object"),
//            "required" to kotlinx.serialization.json.buildJsonArray {
//                add("operation")
//                add("a")
//            },
            "properties" to kotlinx.serialization.json.JsonObject(
                mapOf(
                    "operation" to kotlinx.serialization.json.JsonObject(
                        mapOf(
                            "type" to kotlinx.serialization.json.JsonPrimitive("string"),
                            "description" to kotlinx.serialization.json.JsonPrimitive("Operation: add, subtract, multiply, divide, power, sqrt")
                        )
                    ),
                    "a" to kotlinx.serialization.json.JsonObject(
                        mapOf(
                            "type" to kotlinx.serialization.json.JsonPrimitive("number"),
                            "description" to kotlinx.serialization.json.JsonPrimitive("First number")
                        )
                    ),
                    "b" to kotlinx.serialization.json.JsonObject(
                        mapOf(
                            "type" to kotlinx.serialization.json.JsonPrimitive("number"),
                            "description" to kotlinx.serialization.json.JsonPrimitive("Second number")
                        )
                    )
                )
            )
        )
    )

    override suspend fun execute(input: JsonObject): ToolResult {
        val operation = input["operation"]?.jsonPrimitive?.content 
            ?: return ToolResult(output = "Error: Missing operation", isError = true)
        
        val aStr = input["a"]?.jsonPrimitive?.content 
            ?: return ToolResult(output = "Error: Missing number 'a'", isError = true)
        
        val a = aStr.toDoubleOrNull() 
            ?: return ToolResult(output = "Error: Invalid number 'a': $aStr", isError = true)

        val result = when (operation) {
            "add" -> {
                val bStr = input["b"]?.jsonPrimitive?.content ?: return ToolResult(output = "Error: Missing number 'b'", isError = true)
                val b = bStr.toDoubleOrNull() ?: return ToolResult(output = "Error: Invalid number 'b'", isError = true)
                a + b
            }
            "subtract" -> {
                val bStr = input["b"]?.jsonPrimitive?.content ?: return ToolResult(output = "Error: Missing number 'b'", isError = true)
                val b = bStr.toDoubleOrNull() ?: return ToolResult(output = "Error: Invalid number 'b'", isError = true)
                a - b
            }
            "multiply" -> {
                val bStr = input["b"]?.jsonPrimitive?.content ?: return ToolResult(output = "Error: Missing number 'b'", isError = true)
                val b = bStr.toDoubleOrNull() ?: return ToolResult(output = "Error: Invalid number 'b'", isError = true)
                a * b
            }
            "divide" -> {
                val bStr = input["b"]?.jsonPrimitive?.content ?: return ToolResult(output = "Error: Missing number 'b'", isError = true)
                val b = bStr.toDoubleOrNull() ?: return ToolResult(output = "Error: Invalid number 'b'", isError = true)
                if (b == 0.0) return ToolResult(output = "Error: Division by zero", isError = true)
                a / b
            }
//            "power" -> {
//                val bStr = input["b"]?.jsonPrimitive?.content ?: return ToolResult(output = "Error: Missing number 'b'", isError = true)
//                val b = bStr.toDoubleOrNull() ?: return ToolResult(output = "Error: Invalid number 'b'", isError = true)
//                Math.pow(a, b)
//            }
            "sqrt" -> {
                if (a < 0) return ToolResult(output = "Error: Cannot take square root of negative number", isError = true)
                kotlin.math.sqrt(a)
            }
            else -> return ToolResult(output = "Error: Unknown operation: $operation", isError = true)
        }

        return ToolResult(output = result.toString())
    }
}

class StringTool : AgentTool {
    override val name: String = "string"
    override val description: String = "Perform string operations"
    
    override val schema: JsonObject = kotlinx.serialization.json.JsonObject(
        mapOf(
            "type" to kotlinx.serialization.json.JsonPrimitive("object"),
            "properties" to kotlinx.serialization.json.JsonObject(
                mapOf(
                    "operation" to kotlinx.serialization.json.JsonObject(
                        mapOf(
                            "type" to kotlinx.serialization.json.JsonPrimitive("string"),
                            "description" to kotlinx.serialization.json.JsonPrimitive("Operation: uppercase, lowercase, length, reverse")
                        )
                    ),
                    "text" to kotlinx.serialization.json.JsonObject(
                        mapOf(
                            "type" to kotlinx.serialization.json.JsonPrimitive("string"),
                            "description" to kotlinx.serialization.json.JsonPrimitive("Input text")
                        )
                    )
                )
            )
        )
    )

    override suspend fun execute(input: JsonObject): ToolResult {
        val operation = input["operation"]?.jsonPrimitive?.content 
            ?: return ToolResult(output = "Error: Missing operation", isError = true)
        
        val text = input["text"]?.jsonPrimitive?.content 
            ?: return ToolResult(output = "Error: Missing text", isError = true)

        val result = when (operation) {
            "uppercase" -> text.uppercase()
            "lowercase" -> text.lowercase()
            "length" -> text.length.toString()
            "reverse" -> text.reversed()
            "trim" -> text.trim()
            else -> return ToolResult(output = "Error: Unknown operation: $operation", isError = true)
        }

        return ToolResult(output = "Result: $result")
    }
}

class RandomTool : AgentTool {
    override val name: String = "random"
    override val description: String = "Generate random numbers"
    
    override val schema: JsonObject = kotlinx.serialization.json.JsonObject(
        mapOf(
            "type" to kotlinx.serialization.json.JsonPrimitive("object"),
            "properties" to kotlinx.serialization.json.JsonObject(
                mapOf(
                    "min" to kotlinx.serialization.json.JsonObject(
                        mapOf(
                            "type" to kotlinx.serialization.json.JsonPrimitive("number"),
                            "description" to kotlinx.serialization.json.JsonPrimitive("Minimum value (default: 0)")
                        )
                    ),
                    "max" to kotlinx.serialization.json.JsonObject(
                        mapOf(
                            "type" to kotlinx.serialization.json.JsonPrimitive("number"),
                            "description" to kotlinx.serialization.json.JsonPrimitive("Maximum value (default: 100)")
                        )
                    )
                )
            )
        )
    )

    override suspend fun execute(input: JsonObject): ToolResult {
        val min = input["min"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
        val max = input["max"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 100.0
        
        if (min >= max) return ToolResult(output = "Error: min must be less than max", isError = true)

        val random = kotlin.random.Random.nextDouble(min, max)
        return ToolResult(output = "Random number: $random")
    }
}