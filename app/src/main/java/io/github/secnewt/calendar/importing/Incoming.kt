package io.github.secnewt.calendar.importing

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.data.EventDraft
import io.github.secnewt.calendar.nav.Destination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** A real invite is a few KB; this leaves room for a big series. */
const val MAX_FILE_BYTES = 512 * 1024

/**
 * What other apps sent, kept while the phone turns: the link or file being shown, a file still
 * being read, and a file's events still being added. It lives as long as the app's screen,
 * not in the saved state, so a big file never has to fit in Android's saved-state limit.
 */
class IncomingModel : ViewModel() {
    var destination by mutableStateOf<Destination>(Destination.Start)
        private set
    var key by mutableIntStateOf(0)

    /** False until MainActivity has set this up once, so a rebuilt screen doesn't open the link again. */
    var started = false
    val saver = BatchSaver(viewModelScope)

    /** Bumped by every link and every file read, so a slow read that was overtaken is dropped. */
    private var latest = 0

    fun show(to: Destination) {
        latest++
        destination = to
        key++
    }

    /** Reads a calendar file off the main thread, then shows its one event or its list. */
    fun read(uri: Uri, resolver: ContentResolver, zone: ZoneId) {
        val asked = ++latest
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { readCalendarFile(resolver, uri, zone) }
            // Something else came in while this file was read (another link, another file): it wins.
            if (latest != asked) return@launch
            show(if (file.events.size == 1 && file.problem == null) Destination.New(file.events.single()) else Destination.Import(file))
        }
    }
}

/** The events in a calendar file another app handed over; a plain problem if it can't be read. */
fun readCalendarFile(resolver: ContentResolver, uri: Uri, zone: ZoneId): IcsImport = try {
    val bytes = resolver.openInputStream(uri)?.use { it.readNBytes(MAX_FILE_BYTES + 1) }
    when {
        bytes == null -> IcsImport(emptyList(), "Couldn't open that file.")
        bytes.size > MAX_FILE_BYTES -> IcsImport(emptyList(), "That file is too big to be a calendar invite.")
        else -> parseIcs(bytes.toString(Charsets.UTF_8), zone)
    }
} catch (_: Exception) {
    // A file gone, a permission taken back, a provider that throws: all the same to the person.
    IcsImport(emptyList(), "Couldn't open that file.")
}

/**
 * Saves a file's events off the main thread, one run at a time. [running] stays true until
 * it ends, even if the screen is rebuilt, so "Add" can't be tapped twice. [done] holds the
 * first event's day, or the failure, for the import that started it; that screen clears it
 * with [consume].
 */
class BatchSaver(private val scope: CoroutineScope) {
    /** What a run ended with, for the import ([session]) that started it. */
    data class Done(val session: Int, val result: Result<LocalDate>)

    var running by mutableStateOf(false)
        private set

    /** The import that started the run going now, so only its screen shows "Adding…". */
    var runningSession by mutableIntStateOf(-1)
        private set
    var done by mutableStateOf<Done?>(null)
        private set

    fun start(session: Int, store: CalendarStore, drafts: List<EventDraft>) {
        if (running || drafts.isEmpty()) return
        running = true
        runningSession = session
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    drafts.forEach { store.save(it) }
                    drafts.minOf { it.start }.toLocalDate()
                }
            }
            running = false
            done = Done(session, r)
        }
    }

    fun consume() {
        done = null
    }
}
