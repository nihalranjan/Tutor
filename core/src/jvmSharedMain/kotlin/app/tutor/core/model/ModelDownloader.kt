package app.tutor.core.model

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

sealed interface DownloadState {
    data class Progress(val downloadedBytes: Long, val totalBytes: Long) : DownloadState {
        val fraction: Float get() = if (totalBytes <= 0) 0f else (downloadedBytes.toDouble() / totalBytes).toFloat()
    }
    data object Verifying : DownloadState
    data class Done(val file: File) : DownloadState
    data class Failed(val message: String, val retryable: Boolean) : DownloadState
}

/**
 * Downloads a model file after install. Resumes from a `.part` file using HTTP Range requests,
 * so a dropped connection on a 1-5 GB file does not start over, and verifies SHA-256 before the
 * file is ever loaded.
 */
class ModelDownloader(
    private val client: HttpClient,
    private val modelsDir: File,
) {
    fun finalFile(spec: ModelSpec) = File(modelsDir, "${spec.id}.gguf")
    private fun partFile(spec: ModelSpec) = File(modelsDir, "${spec.id}.gguf.part")

    fun isInstalled(spec: ModelSpec): Boolean = finalFile(spec).let { it.exists() && it.length() == spec.sizeBytes }

    fun download(spec: ModelSpec): Flow<DownloadState> = channelFlow {
        modelsDir.mkdirs()
        val target = finalFile(spec)
        if (isInstalled(spec)) {
            send(DownloadState.Done(target))
            return@channelFlow
        }
        val part = partFile(spec)
        var have = if (part.exists()) part.length() else 0L
        if (have > spec.sizeBytes) {
            part.delete()
            have = 0
        }

        if (have < spec.sizeBytes) {
            try {
                client.prepareGet(spec.url) {
                    if (have > 0) header(HttpHeaders.Range, "bytes=$have-")
                }.execute { response ->
                    if (!response.status.isSuccess()) {
                        send(DownloadState.Failed("Server answered ${response.status.value}", retryable = response.status.value >= 500))
                        return@execute
                    }
                    // A server that ignores Range sends the whole file again: start over.
                    val append = have > 0 && response.status == HttpStatusCode.PartialContent
                    if (!append) have = 0
                    val channel = response.bodyAsChannel()
                    FileOutputStream(part, append).use { out ->
                        val buf = ByteArray(256 * 1024)
                        var lastReport = 0L
                        while (true) {
                            val n = channel.readAvailable(buf, 0, buf.size)
                            if (n == -1) break
                            if (n == 0) continue
                            out.write(buf, 0, n)
                            have += n
                            if (have - lastReport >= 4 * 1024 * 1024 || have == spec.sizeBytes) {
                                lastReport = have
                                send(DownloadState.Progress(have, spec.sizeBytes))
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                send(DownloadState.Failed(e.message ?: "Network error", retryable = true))
                return@channelFlow
            }
        }

        if (part.length() != spec.sizeBytes) {
            if (part.length() > spec.sizeBytes) part.delete()
            send(DownloadState.Failed("Download incomplete (${part.length()} of ${spec.sizeBytes} bytes)", retryable = true))
            return@channelFlow
        }

        send(DownloadState.Verifying)
        val actual = sha256(part)
        if (!actual.equals(spec.sha256, ignoreCase = true)) {
            part.delete()
            send(DownloadState.Failed("Checksum mismatch: the file was corrupted, please download again", retryable = true))
            return@channelFlow
        }
        if (!part.renameTo(target)) {
            send(DownloadState.Failed("Could not move the model into place", retryable = false))
            return@channelFlow
        }
        send(DownloadState.Done(target))
    }.flowOn(Dispatchers.IO)

    /** Removes downloaded models other than [keep], to free storage after a tier change. */
    fun removeOthers(keep: ModelSpec) {
        modelsDir.listFiles()?.filter { it.name.endsWith(".gguf") && it != finalFile(keep) }?.forEach { it.delete() }
    }

    companion object {
        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            RandomAccessFile(file, "r").use { raf ->
                val buf = ByteArray(1024 * 1024)
                while (true) {
                    val n = raf.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
