package com.robert

import com.akuleshov7.ktoml.Toml
import com.akuleshov7.ktoml.TomlInputConfig
import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.command.main
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.obj
import com.github.ajalt.clikt.core.subcommands
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

class App(
    val manager: ModManager,
    val json: Json,
    val toml: Toml,
    val httpClient: HttpClient,
    val paths: IProjectPath
)

class DivaCMD(private val app: App) : SuspendingCliktCommand(name = "divacmd") {
    override fun help(context: Context): String = "Manage Project Diva Mega Mix+ Mods and Songs"
    override suspend fun run() {
        currentContext.obj = app
    }
}

suspend fun main(args: Array<String>) {
    val json = Json {
        useAlternativeNames = true
        ignoreUnknownKeys = true
    }

    HttpClient(CIO) {
        expectSuccess = true
        install(ContentNegotiation) {
            json(json)
        }
    }.use { client ->
        val toml = Toml(inputConfig = TomlInputConfig(ignoreUnknownNames = true))
        val manager = ModManager(ProjectPaths)
        val app = App(manager, json, toml, client, ProjectPaths)

        DivaCMD(app).subcommands(
            songGroup,
            modGroup,
        ).main(args)
    }
}