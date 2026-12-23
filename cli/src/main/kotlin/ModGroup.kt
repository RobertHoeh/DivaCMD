package com.robert

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.robert.dmlInterface.dataFile
import kotlinx.serialization.ExperimentalSerializationApi

class ModGroup : SuspendingAppCommand(name = "mod", help = "Manage individual mods")

val modGroup = ModGroup().subcommands(
    object : SuspendingAppCommand(name = "search", help = "Search for a mod on Diva Mod Archive") {
        private val query by argument()
        private val limit by option("-l", "--limit").int().default(100)

        @OptIn(ExperimentalSerializationApi::class)
        override suspend fun run() {
            context(app.httpClient) {
                val results = app.manager.searchMod(query, limit)
                echo(results)
            }
        }
    },
    object : SuspendingAppCommand(name = "install", help = "Install a mod from Diva Mod Archive") {
        private val modId by argument()
        private val fileNum by option("-f", "--file-number").int().default(0)

        @OptIn(ExperimentalSerializationApi::class)
        override suspend fun run() {
            context(app.httpClient, app.json) {
                val mod = app.manager.getMod(modId)
                val fileName = mod.fileNames.getOrNull(fileNum)
                    ?: error("Mod $modId has no file number $fileNum")
                val result = app.manager.installMod(modId, fileName, fileNum)
                echo("Mod installed to $result")
            }
        }
    },
    object : SuspendingAppCommand(name = "Uninstall", help = "Uninstall a mod") {
        private val modId by argument()

        override suspend fun run() {
            context(app.json) {
                val modPath = app.paths.dataFile.dataFile().mods
                    .firstOrNull { it.id == modId }?.path
                    ?: error("No mod with id $modId found in data file")
                val result = app.manager.uninstallMod(modPath)
                echo("Mod uninstalled ${if (result) "successfully" else "unsuccessfully"}")
            }
        }
    },
    object : SuspendingAppCommand(name = "enable", help = "Enable an installed mod") {
        private val modId by argument()

        override suspend fun run() {
            context(app.json, app.toml) {
                val modPath = app.paths.dataFile.dataFile().mods
                    .firstOrNull { it.id == modId }?.path
                    ?: error("No mod with id $modId found in data file")
                val result = app.manager.enableMod(modPath)
                echo("Mod $modId enabled")
            }
        }
    },
    object : SuspendingAppCommand(name = "disable", help = "Disable an installed mod") {
        private val modId by argument()

        override suspend fun run() {
            context(app.json, app.toml) {
                val modPath = app.paths.dataFile.dataFile().mods
                    .firstOrNull { it.id == modId }?.path
                    ?: error("No mod with id $modId found in data file")
                val result = app.manager.disableMod(modPath)
                echo("mod $modId disabled")
            }
        }
    },
)
