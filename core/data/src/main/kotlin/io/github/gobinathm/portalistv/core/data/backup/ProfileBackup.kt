package io.github.gobinathm.portalistv.core.data.backup

import io.github.gobinathm.portalistv.core.data.ProfileRepository
import io.github.gobinathm.portalistv.core.data.ViewerRepository
import io.github.gobinathm.portalistv.core.data.normalized
import io.github.gobinathm.portalistv.core.data.validate
import io.github.gobinathm.portalistv.core.model.Profile
import io.github.gobinathm.portalistv.core.security.PasswordCipher
import io.github.gobinathm.portalistv.core.security.UnsupportedFormatException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

/** What an import changed. Invalid entries are skipped rather than failing the whole file. */
data class ImportResult(val added: Int, val replaced: Int, val skipped: Int)

/**
 * Exports all portals ([Profile]) and viewers to a password-encrypted file and imports them back,
 * on this or another device. Imported entries replace those with the same uuid and are added
 * otherwise. Portals are saved all in one go: if that fails, the device keeps everything it had.
 * The viewers come after them. Results count portals only.
 */
class ProfileBackup(
    private val repository: ProfileRepository,
    private val viewers: ViewerRepository,
    private val cipher: PasswordCipher,
    private val clock: () -> Long,
) {
    @Inject
    constructor(repository: ProfileRepository, viewers: ViewerRepository) :
        this(repository, viewers, PasswordCipher(), System::currentTimeMillis)

    /** @return the number of profiles written. */
    suspend fun export(output: OutputStream, password: CharArray): Int {
        val profiles = repository.profiles.first()
        val document = BackupDocument(
            version = BackupDocument.CURRENT_VERSION,
            exportedAtMillis = clock(),
            profiles = profiles.map { it.toBackup() },
            viewers = viewers.viewers.first().map { it.toBackup() },
        )
        val plaintext = json.encodeToString(BackupDocument.serializer(), document).encodeToByteArray()
        // Key derivation is deliberately slow; keep it off the main thread.
        val encrypted = withContext(Dispatchers.Default) { cipher.encrypt(plaintext, password) }
        plaintext.fill(0)
        withContext(Dispatchers.IO) { output.write(encrypted) }
        return profiles.size
    }

    /**
     * @throws io.github.gobinathm.portalistv.core.security.WrongPasswordException for a wrong password.
     * @throws UnsupportedFormatException for files that are not backups, too large, or too new.
     */
    suspend fun import(input: InputStream, password: CharArray): ImportResult {
        val data = withContext(Dispatchers.IO) { input.readBounded() }
        val plaintext = withContext(Dispatchers.Default) { cipher.decrypt(data, password) }
        val document = try {
            json.decodeFromString(BackupDocument.serializer(), plaintext.decodeToString())
        } catch (e: SerializationException) {
            throw UnsupportedFormatException("Backup contents are damaged").apply { initCause(e) }
        } finally {
            plaintext.fill(0)
        }
        if (document.version > BackupDocument.CURRENT_VERSION) {
            throw UnsupportedFormatException("Backup was made by a newer version of the app")
        }
        var added = 0
        var replaced = 0
        var skipped = 0
        // By uuid, so a portal listed twice is saved once, as its last entry.
        val incomingByUuid = LinkedHashMap<String, Profile>()
        for (entry in document.profiles) {
            val incoming = entry.toModel().normalized()
            if (incoming.validate().isNotEmpty()) {
                skipped++
                continue
            }
            val existing = repository.getByUuid(incoming.uuid)
            if (existing == null && incoming.uuid !in incomingByUuid) added++ else replaced++
            incomingByUuid[incoming.uuid] = incoming.copy(id = existing?.id ?: 0)
        }
        repository.saveAll(incomingByUuid.values.toList())
        importViewers(document.viewers)
        return ImportResult(added, replaced, skipped)
    }

    private suspend fun importViewers(entries: List<BackupViewer>) {
        for (entry in entries.filter { it.name.isNotBlank() }) {
            val existing = viewers.getByUuid(entry.uuid)
            viewers.save(entry.toModel().copy(id = existing?.id ?: 0))
        }
    }

    private fun InputStream.readBounded(): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_BYTES)
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_BACKUP_BYTES) throw UnsupportedFormatException("File is too large to be a backup")
        }
        return out.toByteArray()
    }

    private companion object {
        /** Thousands of profiles fit in far less; the cap guards against reading a huge file into memory. */
        const val MAX_BACKUP_BYTES = 4 * 1024 * 1024
        const val BUFFER_BYTES = 8 * 1024

        val json = Json {
            // Lets an older app read a same-version backup that gained optional fields.
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
