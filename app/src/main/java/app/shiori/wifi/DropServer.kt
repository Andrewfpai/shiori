package app.shiori.wifi

import android.content.Context
import app.shiori.data.Library
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

/**
 * A small web server that runs only while the "Add from laptop" screen is open.
 * The laptop opens http://<phone address>:<port>, enters the PIN, and drags files in.
 */
class DropServer(
    context: Context,
    port: Int,
    val pin: String,
    private val onReceived: (String) -> Unit,
) : NanoHTTPD(port) {

    private val page: String = context.assets.open("drop.html").bufferedReader().use { it.readText() }
    private var failures = 0
    private var lockedUntil = 0L

    override fun serve(session: IHTTPSession): Response = try {
        val uri = session.uri
        when {
            uri == "/" || uri == "/index.html" -> html(page)
            uri == "/api/check" -> guarded(session) { json(JSONObject().put("ok", true)) }
            uri == "/api/folders" -> guarded(session) {
                json(JSONObject().put("folders", JSONArray(Library.state.value.allFolders)))
            }
            uri == "/api/upload" && session.method == Method.POST -> guarded(session) { upload(session) }
            uri == "/api/backup.zip" -> guarded(session) { backup() }
            else -> newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
        }
    } catch (e: Exception) {
        error(Response.Status.INTERNAL_ERROR, e.message ?: "Something went wrong")
    }

    private fun guarded(session: IHTTPSession, block: () -> Response): Response {
        val now = System.currentTimeMillis()
        if (now < lockedUntil) return error(Response.Status.FORBIDDEN, "Too many wrong PINs. Wait a minute and try again.")
        val given = session.headers["x-pin"] ?: session.parameters["pin"]?.firstOrNull()
        if (given != pin) {
            failures++
            if (failures >= 8) {
                failures = 0
                lockedUntil = now + 60_000
            }
            return error(Response.Status.UNAUTHORIZED, "Wrong PIN")
        }
        failures = 0
        return block()
    }

    private fun upload(session: IHTTPSession): Response {
        val files = HashMap<String, String>()
        session.parseBody(files)
        val tmp = files["file"] ?: return error(Response.Status.BAD_REQUEST, "No file was sent")
        val name = session.parameters["file"]?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: session.parameters["name"]?.firstOrNull() ?: "file"
        val folder = session.parameters["folder"]?.firstOrNull() ?: ""
        val saved = runBlocking { Library.importFile(File(tmp), name, folder) }
        onReceived(saved.name)
        return json(JSONObject().put("ok", true).put("name", saved.name))
    }

    private fun backup(): Response {
        val input = PipedInputStream(256 * 1024)
        val output = PipedOutputStream(input)
        val entries = Library.backupFiles()
        thread(name = "shiori-backup") {
            try {
                ZipOutputStream(output).use { zip ->
                    for ((file, path) in entries) {
                        zip.putNextEntry(ZipEntry(path).apply { time = file.lastModified() })
                        file.inputStream().use { it.copyTo(zip, 64 * 1024) }
                        zip.closeEntry()
                    }
                }
            } catch (_: Exception) {
                runCatching { output.close() }
            }
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return newChunkedResponse(Response.Status.OK, "application/zip", input).apply {
            addHeader("Content-Disposition", "attachment; filename=\"Shiori-backup-$stamp.zip\"")
        }
    }

    private fun html(body: String) = newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", body)

    private fun json(o: JSONObject) = newFixedLengthResponse(Response.Status.OK, "application/json", o.toString())

    private fun error(status: Response.Status, message: String) =
        newFixedLengthResponse(status, "application/json", JSONObject().put("ok", false).put("error", message).toString())

    companion object {
        /** Starts on the first free port from 8080. */
        fun start(context: Context, onReceived: (String) -> Unit): DropServer {
            val pin = (1000..9999).random().toString()
            var last: Exception? = null
            for (port in 8080..8090) {
                try {
                    val s = DropServer(context, port, pin, onReceived)
                    s.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                    return s
                } catch (e: Exception) {
                    last = e
                }
            }
            throw last ?: IllegalStateException("No free port")
        }

        /** The phone's address on the local network (Wi-Fi or its own hotspot), or null. */
        fun localAddress(): String? = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .sortedBy { if (it.name.startsWith("wlan")) 0 else if (it.name.startsWith("ap") || it.name.startsWith("swlan")) 1 else 2 }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        } catch (e: Exception) {
            null
        }
    }
}
