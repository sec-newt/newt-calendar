package io.github.secnewt.calendar.data

/**
 * An in-memory [CalendarStore] for tests. Occurrences are given directly (no expansion);
 * writes are recorded so a test can check what the screen asked for.
 */
class FakeCalendarStore(
    var calendarList: List<CalendarInfo> = emptyList(),
    var occurrenceList: List<Occurrence> = emptyList(),
    val events: MutableMap<Long, EventDraft> = mutableMapOf(),
) : CalendarStore {
    data class Saved(val draft: EventDraft, val scope: SeriesScope, val occurrenceBegin: Long?)
    data class Deleted(val eventId: Long, val scope: SeriesScope, val occurrenceBegin: Long?)

    val saved = mutableListOf<Saved>()
    val skipped = mutableListOf<Pair<Long, Long>>()
    val deleted = mutableListOf<Deleted>()
    private val observers = mutableListOf<() -> Unit>()
    private var nextId = 1000L

    override fun calendars() = calendarList

    override fun occurrences(from: Long, to: Long): List<Occurrence> {
        val visible = calendarList.filter { it.visible }.map { it.id }.toSet()
        return occurrenceList.filter { it.calendarId in visible && it.begin < to && it.end > from }.sortedBy { it.begin }
    }

    override fun event(id: Long) = events[id]

    override fun save(draft: EventDraft, scope: SeriesScope, occurrenceBegin: Long?): Long {
        saved += Saved(draft, scope, occurrenceBegin)
        val id = draft.id ?: nextId++
        events[id] = draft.copy(id = id)
        notifyChanged()
        return id
    }

    override fun skip(eventId: Long, occurrenceBegin: Long) {
        skipped += eventId to occurrenceBegin
        notifyChanged()
    }

    override fun delete(eventId: Long, scope: SeriesScope, occurrenceBegin: Long?) {
        deleted += Deleted(eventId, scope, occurrenceBegin)
        notifyChanged()
    }

    override fun observe(onChange: () -> Unit): AutoCloseable {
        observers += onChange
        return AutoCloseable { observers -= onChange }
    }

    fun notifyChanged() = observers.toList().forEach { it() }
}
