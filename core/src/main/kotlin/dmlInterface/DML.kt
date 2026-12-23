package com.robert.dmlInterface

import com.akuleshov7.ktoml.Toml
import com.robert.fileParser.FileParser
import com.robert.fileParser.ModConfig
import com.robert.fileParser.Node
import java.io.File
import java.nio.file.Files
import java.nio.file.FileAlreadyExistsException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.nio.file.Path
import kotlin.io.path.absolute
import kotlin.io.path.exists
import kotlin.io.path.name

// In case you're wondering, the DML stands for Diva Mod Loader
class DML(
    val modDir: Path,
) {
    fun installMod(modPath: Path): Path {
        var fromPath = modPath
        if (modPath.toFile().listFiles()?.size == 1)
            fromPath = modPath.toFile().listFiles()?.get(0)?.toPath() ?: modPath

        val toPath: Path = modDir.resolve(fromPath.name)

        try {
            Files.move(fromPath, toPath)
        } catch (_: FileAlreadyExistsException) {
            println("File already in install directory! Skipping")
        }

        // If original folder did not get deleted (one of its subfolders was moved) delete the original
        if (modPath.exists()) {
            modPath.toFile().deleteRecursively()
        }
        return toPath
    }

    fun uninstallMod(modPath: Path) =
        modPath.toFile().deleteRecursively()

    fun uninstallSong(songId: String, modPath: Path): Boolean =
        getSongFiles(songId, modPath)
            .all { it.delete() }

    context(toml: Toml)
    fun setModEnabled(modFolder: Path, enabled: Boolean): Path {
        val configToml = modFolder.resolve("config.toml").toFile()
        val modConfig = toml.decodeFromString<ModConfig>(configToml.readText())

        if (modConfig.enabled != enabled)
            configToml.readText().replace("enabled = ${!enabled}", "enabled = $enabled")

        return modFolder
    }

    context(toml: Toml)
    fun getAllInstalledSongs(): List<SongInfoDisp> {
        val songs = mutableListOf<SongInfoDisp>()
        val modFolders = requireNotNull(modDir.toFile().listFiles())

        for (currentFolder in modFolders) {
            val configToml = currentFolder.resolve("config.toml")
            // If config.toml does not exist, this directory definitely is not a song mod, skip it
            if (!configToml.exists()) continue

            val modConfig = toml.decodeFromString<ModConfig>(configToml.readText())
            // I'm only gonna consider songs with one include at the root and hope that works for everything
            if (modConfig.include.size != 1 && modConfig.include[0] != ".") continue

            val modPvDb = currentFolder.resolve("rom").resolve("mod_pv_db.txt")
            // If mod_pv_db.txt does not exist, there's not any songs in here, so skip it
            if (!modPvDb.exists()) continue

            val parsedDb = FileParser.parseFile(modPvDb)
            for ((key, node) in parsedDb.children) {
                // If it doesn't start with pv, it isn't a song, so skip it
                if (!key.startsWith("pv")) continue

                node as Node.Branch
                val songName = (node["song_name"] as Node.Leaf).value
                val songNameEn = (node["song_name_en"] as Node.Leaf).value

                songs.add(
                    SongInfoDisp(
                        key.removePrefix("pv_"),
                        songName,
                        songNameEn,
                        modConfig.enabled,
                        currentFolder.name
                    )
                )
            }
        }
        return songs
    }

    /*
    I'm only gonna call this in the final install song method to use less disc operations,
    so know that before you use the other methods.
    */
    context(toml: Toml)
    fun ensurePaths(songId: String, folder: Path) {
        val configToml = folder.resolve("config.toml").toFile()
        require(configToml.exists())

        val modConfig = toml.decodeFromString<ModConfig>(configToml.readText())
        require(modConfig.include.size == 1 && modConfig.include[0] == ".")

        val romFolder = folder.resolve("rom")
        require(romFolder.exists())

        val modPvDb = romFolder.resolve("mod_pv_db.txt").toFile()
        require(modPvDb.exists())

        val parsedDb = FileParser.parseFile(modPvDb)
        val songPrefix = "pv_$songId"
        require(parsedDb.children.containsKey(songPrefix))
    }

    fun getSongFiles(songId: String, modFolder: Path): List<File> {
        val folder = if (modFolder.parent != modDir) modDir.resolve(modFolder)
        else modFolder.absolute()

        val text = (object {}.javaClass.getResource("/requiredFiles/2dRequiredFilesSong.json")?.readText()
            ?: error("2dRequiredFilesMod.json not found on classpath"))
            .replace("%pvId", songId)

        val paths = Json.parseToJsonElement(text)
            .toPaths(folder)
            .filter { it.exists() }

        return paths
    }

    fun getModFiles(modFolder: Path): List<File> {
        val folder = if (modFolder.parent != modDir) modDir.resolve(modFolder)
        else modFolder.absolute()

        val text = (object {}.javaClass.getResource("/requiredFiles/2dRequiredFilesMod.json")?.readText()
            ?: error("2dRequiredFilesMod.json not found on classpath"))

        val paths = Json.parseToJsonElement(text)
            .toPaths(folder)
            .filter { it.exists() }
            .toMutableList()

        // Some mods include additional dlls / other stuff in the root and rom files,
        // so we should make sure to include that as well

        paths.addAll(folder.toFile().listFiles()?.filter { !it.isDirectory } ?: listOf())
        paths.addAll(folder.resolve("rom").toFile().listFiles()?.filter { !it.isDirectory } ?: listOf())

        return paths.distinct()
    }

    fun findModRoot(extracted: Path): Path =
        extracted.toFile()
            .walk()
            .maxDepth(3)
            .firstOrNull { it.isFile && it.name == "config.toml" }
            ?.parentFile?.toPath()
            ?: error("No config.toml found in $extracted")
}

data class SongInfoDisp(
    val id: String,
    val songName: String,
    val songNameEn: String,
    val enabled: Boolean,
    val modName: String
)

fun List<SongInfoDisp>.disp(): String {
    val idLen = this.maxOf { it.id.length }
    val songNameLen = this.maxOf { it.songName.length }
    val songNameEnLen = this.maxOf { it.songNameEn.length }
    val modNameLen = this.maxOf { it.modName.length }

    return this.sortedBy { it.id.toInt() }
        .joinToString("\n"){
        "${it.id.padEnd(idLen)} | " +
                "${it.songName.padEnd(songNameLen)} | " +
                "${it.songNameEn.padEnd(songNameEnLen)} | " +
                "${if (it.enabled) "true " else "false"} | " +
                it.modName.padEnd(modNameLen)
    }
}
