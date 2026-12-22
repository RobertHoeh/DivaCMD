package com.robert

import com.github.ajalt.clikt.command.SuspendingCliktCommand
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject

abstract class SuspendingAppCommand(name: String, val help: String) : SuspendingCliktCommand(name) {
    override fun help(context: Context): String = help
    val app by requireObject<App>()
    override suspend fun run() = Unit
}