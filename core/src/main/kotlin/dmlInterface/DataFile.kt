package com.robert.dmlInterface

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Path

object PathSerializer : KSerializer<Path> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("com.robert", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Path) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): Path = Path.of(decoder.decodeString())
}

context(json: Json)
fun File.dataFile(): DataFile =
    DataFile.getDataFile(this)

@Serializable
data class DataFile(
    val mods: MutableList<Mod>
) {
    context(json: Json)
    fun writeToFile(dataFile: File) {
        val jsonText = json.encodeToString(this)
        dataFile.writeText(jsonText)
    }

    fun addMod(mod: Mod): DataFile {
        mods.add(mod)
        return this
    }

    fun removeMod(mod: Mod): DataFile {
        mods.remove(mod)
        return this
    }

    fun removeMod(func: (Mod) -> Boolean): DataFile {
        val index = mods.indexOfFirst(func)
        if (index != -1) mods.removeAt(index)
        return this
    }

    fun getAllSongs(): MutableMap<String, String> {
        val result = mutableMapOf<String, String>()
        mods.forEach { mod -> mod.installedSongs.forEach { (key, value) -> result[key] = value } }
        return result
    }

    companion object {
        context(json: Json)
        fun getDataFile(dataFile: File): DataFile {
            if (dataFile.exists()) {
                val jsonText = dataFile.readText()

                return if (jsonText.isEmpty()) DataFile(mutableListOf())
                else json.decodeFromString(jsonText)
            }
            else {
                return DataFile(mutableListOf())
            }
        }
    }
}

@Serializable
data class Mod(
    val id: String,
    val name: String,
    @Serializable(with = PathSerializer::class)
    val path: Path,
    val installedSongs: MutableMap<String, String>
)
