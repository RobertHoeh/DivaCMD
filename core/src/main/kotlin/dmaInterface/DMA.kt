package com.robert.dmaInterface

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.prepareGet
import io.ktor.http.contentLength
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.remaining
import io.ktor.utils.io.exhausted
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.asSink
import kotlinx.serialization.ExperimentalSerializationApi
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.exists

// In case you're wondering, the DMA stands for Diva Mod Archive
class DMA(
    val downloadDir: Path
) {
    val baseURL = "https://divamodarchive.com/api/v1"

    @ExperimentalSerializationApi
    context(httpClient: HttpClient)
    suspend fun searchSong(query: String, offset: Int = 0, limit: Int = 100): PvSearch =
        httpClient.get("$baseURL/ids/pvs?query=$query&offset=$offset&limit=$limit").body<PvSearch>()

    @OptIn(ExperimentalSerializationApi::class)
    context(httpClient: HttpClient)
    suspend fun searchMod(query: String, limit: Int = 40): List<Post> =
        httpClient.get("$baseURL/posts?query=$query&limit=$limit").body<List<Post>>()

    @OptIn(ExperimentalSerializationApi::class)
    context(httpClient: HttpClient)
    suspend fun getMod(modId: String) =
        httpClient.get("$baseURL/posts/$modId").body<Post>()

    // If you're wondering where these default values came from, I ripped them straight from the website lmao

    context(httpClient: HttpClient)
    suspend fun download(postId: String, fileName: String, fileNum: Int = 0): File {
        downloadDir.createDirectories()
        val saveSpot = downloadDir.resolve(fileName)
        // If file is already downloaded, no need to download it again
        if (saveSpot.exists()) {
            println("File $fileName already exists! Skipping download")
            return saveSpot.toFile()
        }

        val file = withContext(Dispatchers.IO) {
            Files.createTempFile(downloadDir, fileName, "part").toFile()
        }

        val stream = file.outputStream().asSink()
        val bufferSize: Long = 1024 * 1024

        println("Downloading to ${file.path}")

        httpClient.prepareGet("$baseURL/posts/$postId/download/$fileNum") {
            timeout {
                requestTimeoutMillis = null
            }
        }.execute { httpResponse ->
            val channel: ByteReadChannel = httpResponse.body()
            var count = 0L
            stream.use {
                while (!channel.exhausted()) {
                    val chunk = channel.readBuffer(bufferSize)
                    count += chunk.remaining

                    chunk.transferTo(stream)
                    println("Received $count bytes from ${httpResponse.contentLength()}")
                }
            }
        }

        withContext(Dispatchers.IO) {
            Files.move(file.toPath(), saveSpot, StandardCopyOption.REPLACE_EXISTING)
        }

        println("File saved to $saveSpot")
        return saveSpot.toFile()
    }
}