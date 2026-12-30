package com.alphaved.dailymicrojournal

import android.app.Application
import com.alphaved.dailymicrojournal.data.JournalDatabase
import com.alphaved.dailymicrojournal.data.JournalRepository
import com.alphaved.dailymicrojournal.data.SettingsStore
import com.alphaved.dailymicrojournal.reminder.Reminder
import com.alphaved.dailymicrojournal.voice.SpeechToText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Media copied in for the form identified by [session], waiting for it to pick the files up. */
data class Imports(val session: String = "", val busy: Boolean = false, val files: List<String> = emptyList())

class JournalApp : Application() {
    /** Outlives screens, so a save in flight is not cancelled when the user navigates away. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val repository by lazy { JournalRepository(this, JournalDatabase.create(this)) }
    val settings by lazy { SettingsStore(this) }
    val speech by lazy { SpeechToText(this) }
    val imports = MutableStateFlow(Imports())
    val fileTask = MutableStateFlow<FileTask>(FileTask.Idle)

    override fun onCreate() {
        super.onCreate()
        scope.launch { repository.removeOrphans() }
        scope.launch { Reminder.restore(this@JournalApp) }
    }
}
