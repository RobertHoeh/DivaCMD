package com.robert

import com.akuleshov7.ktoml.Toml
import com.robert.dmaInterface.DMA
import com.robert.dmaInterface.Post
import com.robert.dmlInterface.DML
import com.robert.dmlInterface.Mod
import com.robert.dmlInterface.dataFile
import com.robert.fileParser.FileParser
import com.robert.fileParser.unzip
import io.ktor.client.HttpClient
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import java.nio.file.Path
import kotlin.io.path.moveTo
import kotlin.io.path.name

class ModManager(
    val dmaInterface: DMA,
    val dmlInterface: DML,
    val paths: IProjectPath
) {
    constructor(projectPaths: IProjectPath) : this(
        DMA(projectPaths.downloads),
        DML(projectPaths.modDir),
        projectPaths
    )

    @OptIn(ExperimentalSerializationApi::class)
    context(httpClient: HttpClient)
    suspend fun searchSong(songName: String, offset: Int = 0, limit: Int = 100) =
        dmaInterface.searchSong(songName, offset, limit)

    @OptIn(ExperimentalSerializationApi::class)
    context(httpClient: HttpClient)
    suspend fun searchMod(modName: String, limit: Int = 40): List<Post> =
        dmaInterface.searchMod(modName, limit)

    @OptIn(ExperimentalSerializationApi::class)
    context(httpClient: HttpClient)
    suspend fun getMod(modId: String) =
        dmaInterface.getMod(modId)

    context(json: Json, httpClient: HttpClient)
    suspend fun installMod(modId: String, fileName: String, fileNum: Int = 0): Path {
        val modZip = dmaInterface.download(modId, fileName, fileNum)
        val modPath = modZip.unzip(paths.downloads.resolve(fileName.substringBeforeLast(".")))
        val installPath = dmlInterface.installMod(modPath)

        val songs = mutableMapOf<String, String>()
        val pvDbFile = installPath.resolve("rom").resolve("mod_pv_db.txt").toFile()
        if (pvDbFile.exists()) {
            val pvDb = FileParser.parseFile(pvDbFile)
            for (key in pvDb.children.keys) {
                // Skip if it's not a pv entry
                if (!key.startsWith("pv_")) continue
                // Otherwise record it
                songs[key] = pvDb.trim(key.removePrefix("pv_")).toString()
            }
        }

        paths.dataFile.dataFile()
            .removeMod { it.id == modId }
            .addMod(Mod(modId, installPath.name, installPath, songs))
            .writeToFile(paths.dataFile)

        return installPath
    }

    context(json: Json, httpClient: HttpClient)
    suspend fun installSong(songId: String, modId: String, fileName: String, fileNum: Int = 0): Path {
        val modZip = dmaInterface.download(modId, fileName, fileNum)
        val extracted = modZip.unzip(paths.downloads.resolve(fileName.substringBeforeLast(".")))
        val modPath = dmlInterface.findModRoot(extracted)
        val modName = modPath.name
        paths.staging.toFile().deleteRecursively()

        val modFiles = dmlInterface.getModFiles(modPath)
        val songFiles = dmlInterface.getSongFiles(songId, modPath)
        val allFiles = listOf(modFiles, songFiles).flatten()

        paths.staging.toFile().mkdirs()

        val installFiles = allFiles.zip(allFiles.map {
            paths.staging
                .toFile()
                .resolve(modName)
                .resolve(it.relativeTo(modPath.toFile()))
        }).toMutableList()

        val modPvDb = installFiles.firstOrNull { (first, _) -> first.name.contains("pv_db") }
            ?: error("Somehow, installSong screwed up so bad it didn't even get the mod_pv_db.txt.")

        // We handle the mod_pv_db.txt file different to not overwrite it, so I'll remove it here to not do that
        installFiles.remove(modPvDb)

        installFiles.forEach { (from, to) ->
            to.parentFile.mkdirs()
            from.toPath().moveTo(to.toPath(), true)
        }

        val installedDir = paths.modDir.resolve(modName)
        val installedPvDb = installedDir.resolve("rom").resolve("mod_pv_db.txt").toFile()

        val trimmed = FileParser.parseFile(modPvDb.first).trim(songId)

        val merged = if (installedPvDb.exists()) {
            FileParser.parseFile(installedPvDb).also {
                it["pv_$songId"] = trimmed["pv_$songId"]
                    ?: error("pv_$songId missing from the mod's mod_pv_db.txt")
            }
        } else {
            trimmed
        }

        modPvDb.second.parentFile.mkdirs()
        modPvDb.second.writeText(merged.toString())

        val staged = paths.staging.resolve(modName).toFile()
        staged.copyRecursively(installedDir.toFile(), overwrite = true)
        staged.deleteRecursively()

        extracted.toFile().deleteRecursively()

        val dataFile = paths.dataFile.dataFile()
        // if mod is not in the data file, add it
        if (dataFile.mods.find { it.id == modId } == null)
            dataFile.addMod(
                Mod(
                    modId,
                    modName,
                    installedDir,
                    mutableMapOf("pv_$songId" to trimmed.toString())
                )
            ).writeToFile(paths.dataFile)
        // otherwise we only need to add the song to the proper mod
        else {
            requireNotNull(dataFile.mods.find { it.id == modId }).installedSongs["pv_$songId"] = trimmed.toString()
            dataFile.writeToFile(paths.dataFile)
        }

        return installedDir
    }

    context(json: Json)
    fun uninstallMod(modPath: Path): Boolean {
        if (!dmlInterface.uninstallMod(modPath)) return false

        paths.dataFile.dataFile()
            .removeMod { it.path == modPath }
            .writeToFile(paths.dataFile)

        return true
    }

    context(json: Json)
    fun uninstallSong(songId: String, modPath: Path, uninstallMod: Boolean = true): Boolean {
        if (!dmlInterface.uninstallSong(songId, modPath)) return false

        val dataFile = paths.dataFile.dataFile()
        val mod = dataFile.mods
            .find { it.path == modPath }
        mod?.installedSongs?.remove("pv_$songId")

        if ((mod?.installedSongs?.isEmpty() ?: false) && uninstallMod)
            dataFile.mods.remove(mod)
        dataFile.writeToFile(paths.dataFile)

        val pvDbFile = modPath.resolve("rom").resolve("mod_pv_db.txt").toFile()
        val parsedPvDb = FileParser.parseFile(pvDbFile)
        parsedPvDb.children.remove("pv_$songId")
        pvDbFile.writeText(parsedPvDb.toString())

        if ((modPath.resolve("rom").resolve("script").toFile().listFiles()?.isEmpty() ?: true) && uninstallMod) {
            println("Uninstalled song was last in mod. Uninstalling mod!")
            uninstallMod(modPath)
        }

        return true
    }

    // We really don't need to track enabling/ disabling mods from the data file, so this will do just fine.
    context(toml: Toml)
    fun enableMod(modFolder: Path) =
        dmlInterface.setModEnabled(modFolder, true)

    context(json: Json)
    fun enableSong(songID: String, modFolder: Path) {
        val modPvDbFile = modFolder.resolve("rom").resolve("mod_pv_db.txt").toFile()
        val parsedPvDb = FileParser.parseFile(modPvDbFile)
        if (parsedPvDb.children.containsKey("pv_$songID")) {
            println("song id $songID already enabled!")
            return
        }

        val dataFile = paths.dataFile.dataFile()
        val song = dataFile.getAllSongs()
            .firstNotNullOfOrNull { (key, value) -> if (key == "pv_$songID") value else null }
            ?: error(
                "Song id $songID not found in the datafile. You probably tried to enable a song you don't have " +
                        "downloaded."
            )

        val parsedSong = FileParser.parseString(song)
        parsedPvDb["pv_$songID"] = parsedSong["pv_$songID"]
            ?: error("Somehow, the string containing the song's pv_db entry did not contain the song's pv_db entry")

        modPvDbFile.writeText(parsedPvDb.toString())
    }

    context(toml: Toml)
    fun disableMod(modFolder: Path) =
        dmlInterface.setModEnabled(modFolder, false)

    context(json: Json)
    fun disableSong(songID: String, modFolder: Path) {
        val modPvDbFile = modFolder.resolve("rom").resolve("mod_pv_db.txt").toFile()
        val parsedPvDb = FileParser.parseFile(modPvDbFile)
        if (!parsedPvDb.children.containsKey("pv_$songID")) {
            println("song id $songID already disabled!")
            return
        }

        val dataFile = paths.dataFile.dataFile()
        val song = dataFile.getAllSongs()
            .firstNotNullOfOrNull { (key, value) -> if (key == "pv_$songID") value else null }

        if (song == null) {
            println("song id $songID not found in datafile. Saving it there first to be safe")
            val mod = dataFile.mods.find { it.path == modFolder }
                ?: error("$modFolder is not in data file, so song cannot be safely disabled.")
            mod.installedSongs["pv_$songID"] = parsedPvDb.trim(songID).toString()
            dataFile.writeToFile(paths.dataFile)
        }

        parsedPvDb.children.remove("pv_$songID")

        modPvDbFile.writeText(parsedPvDb.toString())
    }

    context(toml: Toml)
    fun getInstalledSongs() =
        dmlInterface.getAllInstalledSongs()
}
