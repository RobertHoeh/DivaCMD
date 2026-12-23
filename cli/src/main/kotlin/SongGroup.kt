package com.robert

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.boolean
import com.github.ajalt.clikt.parameters.types.int
import com.robert.dmlInterface.dataFile
import com.robert.dmlInterface.disp
import kotlinx.serialization.ExperimentalSerializationApi

class SongGroup : SuspendingAppCommand(name = "song", help = "Manage individual songs")

val songGroup = SongGroup().subcommands(
    object : SuspendingAppCommand(name = "search", help = "Search a song from Diva Mod Archive") {
        private val songName by argument()
        private val offset by option("-o", "--offset").int().default(0)
        private val limit by option("-l", "--limit").int().default(100)

        @OptIn(ExperimentalSerializationApi::class)
        override suspend fun run() {
            context(app.httpClient) {
                val results = app.manager.searchSong(songName, offset, limit)
                echo(results)
            }
        }
    },
    object : SuspendingAppCommand(name = "install", help = "Install a song from a song pack") {
        private val songId by argument()
        private val modId by argument()
        private val fileNum by option("-f", "--file-number").int().default(0)

        @OptIn(ExperimentalSerializationApi::class)
        override suspend fun run() {
            context(app.httpClient, app.json) {
                val mod = app.manager.getMod(modId)
                val fileName = mod.fileNames.getOrNull(fileNum)
                    ?: error("Mod $modId has no file number $fileNum")
                val result = app.manager.installSong(songId, modId, fileName, fileNum)
                echo("Song installed to $result")
            }
        }
    },
    object : SuspendingAppCommand(name = "uninstall", help = "Uninstall a song from a song pack") {
        private val songId by argument()
        private val deleteMod by option(
            "-d", "--delete-mod",
            help = "Delete mod if uninstalled song is the last song in the pack. Defaults to true"
        ).boolean().default(true)

        override suspend fun run() {
            context(app.json) {
                val modPath =
                    app.paths.dataFile.dataFile().mods
                        .firstOrNull { it.installedSongs.containsKey("pv_$songId") }?.path
                        ?: error("Mod not present in data file! You can only uninstall songs you have installed")
                val result = app.manager.uninstallSong(songId, modPath, deleteMod)
                echo("Song uninstalled ${if (result) "successfully" else "unsuccessfully"}!")
            }
        }
    },
    object : SuspendingAppCommand(name = "enable", help = "Enable a song from a song pack") {
        private val songId by argument()
        override suspend fun run() {
            context(app.json) {
                val modPath =
                    app.paths.dataFile.dataFile().mods
                        .firstOrNull { it.installedSongs.containsKey("pv_$songId") }?.path
                        ?: error("Mod not present in data file! Please report this bug if you encountered it")
                app.manager.enableSong(songId, modPath)
                echo("Song enabled!")
            }
        }
    },
    object : SuspendingAppCommand(name = "disable", help = "Disable a song from a song pack") {
        private val songId by argument()
        override suspend fun run() {
            context(app.json) {
                val modPath =
                    app.paths.dataFile.dataFile().mods
                        .firstOrNull { it.installedSongs.containsKey("pv_$songId") }?.path
                        ?: error("Mod not present in data file! Please report this bug if you encountered it")
                app.manager.disableSong(songId, modPath)
                echo("Song disabled!")
            }
        }
    },
    object : SuspendingAppCommand(name = "all", help = "Lists all installed songs") {
        override suspend fun run() {
            context(app.toml) {
                echo(app.manager.getInstalledSongs().disp())
            }
        }
    }
)
