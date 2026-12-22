package com.robert.fileParser

import java.io.File


object FileParser {
    fun parseFile(file: File): Node.Branch {
        return parseString(file.readText())
    }

    fun parsePath(path: String): Node.Branch = parseFile(File(path))

    // This is now less efficient on large files, but it works with strings now, I'll take it
    fun parseString(file: String): Node.Branch {
        val root = Node.Branch()
        file.lines().forEach { line ->
            val parts = line.split("=", limit = 2)
            if (parts.size != 2)
                return@forEach
            val (key, value) = parts
            val path = key.split(".")
            root.put(path, value)
        }

        return root
    }
}