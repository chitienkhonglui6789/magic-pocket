package com.magicpocket.data.backup

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import java.security.MessageDigest

object BackupChecksum {
    const val PREFIX = "sha256:"

    @OptIn(ExperimentalSerializationApi::class)
    private val dataJson =
        Json {
            encodeDefaults = true
            explicitNulls = true
            ignoreUnknownKeys = true
        }

    private val compactJson =
        Json {
            prettyPrint = false
        }

    fun computeDataChecksum(data: BackupDataV2): String {
        val element = dataJson.encodeToJsonElement(data)
        return computeDataElementChecksum(element)
    }

    fun computeDataChecksum(data: BackupDataV1): String {
        val element = dataJson.encodeToJsonElement(data)
        return computeDataElementChecksum(element)
    }

    fun computeDataElementChecksum(dataElement: JsonElement): String {
        val canonical = canonicalize(dataElement)
        val encoded = compactJson.encodeToString(JsonElement.serializer(), canonical)
        val digest = MessageDigest.getInstance("SHA-256").digest(encoded.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
        return "$PREFIX$hex"
    }

    fun canonicalize(element: JsonElement): JsonElement =
        when (element) {
            is JsonObject -> {
                val sorted =
                    element.entries
                        .sortedBy { it.key }
                        .associate { (key, value) -> key to canonicalize(value) }
                JsonObject(sorted)
            }

            is JsonArray -> {
                JsonArray(element.map(::canonicalize))
            }

            is JsonPrimitive, JsonNull -> {
                element
            }
        }
}
