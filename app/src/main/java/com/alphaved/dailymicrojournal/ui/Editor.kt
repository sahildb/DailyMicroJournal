package com.alphaved.dailymicrojournal.ui

import android.Manifest
import android.app.Application
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alphaved.dailymicrojournal.Imports
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.MediaImporter
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.Draft
import com.alphaved.dailymicrojournal.data.EntryWithDetails
import com.alphaved.dailymicrojournal.data.isMoment
import com.alphaved.dailymicrojournal.voice.Dictation
import com.alphaved.dailymicrojournal.voice.addWords
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private fun Draft.toBundle() = Bundle().also {
    it.putString("title", title)
    it.putString("content", content)
    it.putInt("mood", mood ?: 0)
    it.putBoolean("favorite", isFavorite)
    it.putStringArrayList("tags", ArrayList(tags))
    it.putStringArrayList("photos", ArrayList(photos))
}

private fun Bundle.toDraft(): Draft? = if (!containsKey("title")) null else Draft(
    getString("title").orEmpty(),
    getString("content").orEmpty(),
    getInt("mood").takeIf { it != 0 },
    getBoolean("favorite"),
    getStringArrayList("tags").orEmpty(),
    getStringArrayList("photos").orEmpty(),
)

/** Holds the form. Nothing reaches the journal until [save]. */
class EditorViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as JournalApp
    private var storedDay: Long = checkNotNull(saved["day"])

    /** The date on the form. Like the rest of it, a change is stored only by [save]. */
    var day by mutableStateOf(saved["pickedDay"] ?: storedDay)
        private set
    var id: Long = saved["id"] ?: 0L
        private set

    /** Tells apart the media picked for this form from media picked for any other. */
    val session: String = saved["session"] ?: UUID.randomUUID().toString().also { saved["session"] = it }

    var stored by mutableStateOf(Draft())
        private set

    /** Null until the entry has loaded, so typing can never overwrite it. */
    var draft by mutableStateOf<Draft?>(null)
        private set
    var editing by mutableStateOf(false)
        private set

    /** True while picked media is still being copied in. */
    var busy by mutableStateOf(false)
        private set
    var exists by mutableStateOf(id != 0L)
        private set
    private var saving = false

    /** Photos just added and still to be offered for cropping, the next one first. */
    var toCrop by mutableStateOf<List<String>>(saved.get<ArrayList<String>>("toCrop").orEmpty())
        private set

    /** How many were added together, those already dealt with included. */
    var cropTotal by mutableIntStateOf(saved["cropTotal"] ?: 0)
        private set
    var cropping by mutableStateOf(false)
        private set

    /** Speech being listened to. Held here, so that turning the phone does not stop it. */
    var dictation by mutableStateOf<Dictation?>(null)
        private set

    /** How many dictations are still being turned into text. */
    private var unwritten by mutableIntStateOf(0)
    private var lastWritten: Job? = null
    val transcribing get() = unwritten > 0
    val canDictate get() = app.speech.available

    /** True while something is still on its way into the form. */
    val working get() = busy || transcribing

    val dirty get() = draft != null && (draft != stored || day != storedDay || transcribing)

    init {
        // Unsaved typing survives Android closing the app, for example while the camera is open.
        val restored: Bundle? = saved["draft"]
        saved.setSavedStateProvider("draft") { draft?.toBundle() ?: restored ?: Bundle() }
        viewModelScope.launch {
            val existing = if (id == 0L) null else app.repository.find(id)
            if (existing == null) {
                id = 0
                exists = false
            }
            // A prompt's starting text counts as unchanged, so backing out of it asks nothing.
            stored = (existing ?: Draft()).withPrompt(saved["prompt"], day)
            draft = restored?.toDraft() ?: stored
            editing = saved["editing"] ?: (existing == null || saved.get<Boolean>("edit") == true)
            app.imports.collect { imports ->
                if (imports.session != session) return@collect
                busy = imports.busy
                if (imports.files.isNotEmpty()) {
                    change { it.copy(photos = it.photos + imports.files) }
                    val photos = imports.files.filterNot(::isVideo)
                    cropTotal = photos.size
                    saved["cropTotal"] = photos.size
                    offerCrop(photos)
                    app.imports.value = Imports()
                }
            }
        }
    }

    private fun setMode(edit: Boolean) {
        editing = edit
        saved["editing"] = edit
    }

    fun edit() = setMode(true)

    /** True when the form was brought up by Edit on the reading screen, so Back returns there. */
    val openedByEdit get() = saved.get<Boolean>("editing") == true

    /** While reading, the heart is stored at once; in the form it waits for Save. */
    fun toggleFavorite() {
        val current = draft ?: return
        val new = current.copy(isFavorite = !current.isFavorite)
        if (!editing && (new.isEmpty || saving)) return
        draft = new
        if (!editing) save()
    }

    fun change(change: (Draft) -> Draft) {
        draft = change(draft ?: return)
    }

    fun moveTo(newDay: Long) {
        day = newDay
        saved["pickedDay"] = newDay
    }

    fun removeMedia(name: String) {
        change { it.copy(photos = it.photos - name) }
        // Media already saved with the entry is deleted only when the removal is saved.
        if (name !in stored.photos) app.repository.deleteFiles(listOf(name))
    }

    /** Starts listening. False if the microphone cannot be used. */
    fun dictate(): Boolean {
        if (dictation != null) return true
        val next = Dictation(app.speech)
        if (!next.start(app.scope)) return false
        dictation = next
        return true
    }

    /** Stops listening and adds what was said to the end of the text. */
    fun keepDictation() {
        val done = dictation ?: return
        dictation = null
        done.stop()
        unwritten++
        val earlier = lastWritten
        lastWritten = app.scope.launch {
            // In the order they were spoken.
            earlier?.join()
            val words = done.finish()
            change { it.copy(content = addWords(it.content, words)) }
            if (words.isEmpty()) Toast.makeText(app, "No words were heard", Toast.LENGTH_SHORT).show()
            unwritten--
        }
    }

    fun cancelDictation() {
        dictation?.discard()
        dictation = null
    }

    override fun onCleared() = cancelDictation()

    private fun offerCrop(names: List<String>) {
        toCrop = names
        saved["toCrop"] = ArrayList(names)
    }

    /** Puts [part] of the photo, as fractions of it, in its place on the form. */
    fun crop(name: String, part: Rect) {
        if (cropping) return
        cropping = true
        app.scope.launch {
            val cropped = app.repository.cropPhoto(name, part.left, part.top, part.right, part.bottom)
            if (cropped == null) {
                Toast.makeText(app, "The photo could not be cropped", Toast.LENGTH_SHORT).show()
            } else {
                change { draft -> draft.copy(photos = draft.photos.map { if (it == name) cropped else it }) }
                app.repository.deleteFiles(listOf(name))
            }
            keepWhole(name)
            cropping = false
        }
    }

    fun keepWhole(name: String) = offerCrop(toCrop - name)

    fun stopCropping() = offerCrop(emptyList())

    fun save(then: () -> Unit = {}) {
        val new = draft ?: return
        if (new.isEmpty || working || saving) return
        saving = true
        val newDay = day
        app.scope.launch {
            id = app.repository.save(id, newDay, new)
            saved["id"] = id
            stored = new
            storedDay = newDay
            saved["day"] = newDay
            exists = true
            setMode(false)
            saving = false
            then()
        }
    }

    /** Throws away unsaved changes, including media added since the last save. */
    fun discard() {
        app.repository.deleteFiles(draft?.photos.orEmpty() - stored.photos.toSet())
    }

    fun delete() {
        discard()
        app.scope.launch { app.repository.delete(id) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    entries: List<EntryWithDetails>?,
    media: MediaImporter,
    onBack: () -> Unit,
    onOpen: (EntryWithDetails) -> Unit,
) {
    val model: EditorViewModel = viewModel()
    val draft = model.draft
    val editing = model.editing
    var tag by rememberSaveable { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var chooseMedia by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val context = LocalContext.current

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    val speak = rememberPermission(
        Manifest.permission.RECORD_AUDIO,
        title = "Microphone permission needed",
        message = "To speak your text, allow the microphone in Settings.",
    ) {
        if (!model.dictate()) toast("The microphone could not be opened")
    }
    fun recordVoice() {
        focus.clearFocus()
        if (model.canDictate) speak() else toast("Speech to text works in English only for now")
    }
    // Which of the two was chosen, remembered while the permission is being asked for.
    var wantsVideo by rememberSaveable { mutableStateOf(false) }
    val camera = rememberPermission(
        Manifest.permission.CAMERA,
        title = "Camera permission needed",
        message = "To take photos and record videos, allow the camera in Settings.",
    ) {
        if (wantsVideo) media.recordVideo(model.session) else media.takePhoto(model.session)
    }

    fun addTag() {
        val name = tag.trim().removePrefix("#").lowercase()
        if (name.isNotEmpty()) model.change { if (name in it.tags) it else it.copy(tags = it.tags + name) }
        tag = ""
    }

    // Reading and writing are one destination. Opening the entry afresh shows it as last saved.
    fun close() {
        val read = entries.orEmpty().firstOrNull { it.entry.id == model.id }
        if (model.openedByEdit && read != null) onOpen(read) else onBack()
    }

    fun leave() {
        addTag()
        if (model.dirty) confirmLeave = true else close()
    }
    BackHandler(enabled = editing) { leave() }

    if (draft != null && !editing) {
        val all = entries.orEmpty().filter { it.isMoment || it.entry.id == model.id }
        val index = all.indexOfFirst { it.entry.id == model.id }
        fun other(offset: Int) = if (index < 0) null else all.getOrNull(index + offset)?.let { { onOpen(it) } }
        EntryDetail(
            draft = draft,
            day = model.day,
            onBack = onBack,
            onFavorite = model::toggleFavorite,
            onEdit = model::edit,
            onDelete = { confirmDelete = true },
            onViewMedia = { viewing = it },
            // The list is newest first.
            onOlder = other(1),
            onNewer = other(-1),
        )
    } else {
        // A feeling picked on Home is not a memory yet, so writing it up is still "new".
        val isNew = !model.exists || model.stored.isMoodOnly
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = ScreenPadding, top = 20.dp, end = ScreenPadding, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleButton(::leave) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (isNew) "New Memory" else "Edit Memory",
                        style = heading(MaterialTheme.typography.titleLarge).copy(fontSize = 20.sp, lineHeight = 24.sp),
                    )
                }
                val favorite = draft?.isFavorite == true
                CircleButton(model::toggleFavorite) {
                    Icon(
                        heartPainter(favorite),
                        contentDescription = if (favorite) "Remove favorite" else "Mark as favorite",
                        Modifier.size(20.dp),
                        tint = if (favorite) accent().strong else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (draft == null) return@Column
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    Modifier.padding(horizontal = ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Sized like the motto and date on Home.
                    Text("Today, in a few words...", style = heading(MaterialTheme.typography.titleMedium))
                    // A saved memory can be moved to another date. A new one has the day it was started on.
                    if (isNew) {
                        Text(
                            formatDay(model.day),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        DateButton(formatDay(model.day)) {
                            focus.clearFocus()
                            pickDate = true
                        }
                    }
                }
                WritingCard(
                    draft = draft,
                    onTitle = { text -> model.change { it.copy(title = text) } },
                    onContent = { text -> model.change { it.copy(content = text) } },
                    onSpeak = ::recordVoice,
                    transcribing = model.transcribing,
                )
                MoodCard("How did this moment feel?", draft.mood, Modifier.padding(horizontal = ScreenPadding)) { mood ->
                    model.change { it.copy(mood = if (it.mood == mood.value) null else mood.value) }
                }
                MediaSection(
                    photos = draft.photos,
                    busy = model.busy,
                    onAttach = { chooseMedia = true },
                    onView = { viewing = it },
                    onRemove = model::removeMedia,
                )
                Column(
                    Modifier.padding(horizontal = ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Tags", style = MaterialTheme.typography.titleSmall)
                    // Tags used before are offered again; tapping one adds or removes it.
                    val known = entries.orEmpty().flatMap { item -> item.tags.map { it.name } }
                    val offered = (draft.tags + known.sorted()).distinct()
                    if (offered.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            offered.forEach { name ->
                                Pill("#$name", name in draft.tags, accent().soft, MaterialTheme.colorScheme.onSurface) {
                                    model.change {
                                        it.copy(tags = if (name in it.tags) it.tags - name else it.tags + name)
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        tag,
                        { tag = it },
                        Modifier.fillMaxWidth(),
                        placeholder = { Text("Add a tag") },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedBorderColor = accent().line,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addTag() }),
                        trailingIcon = { TextButton(onClick = { addTag() }) { Text("Add", color = accent().strong, textDecoration = TextDecoration.Underline) } },
                    )
                }
            }
            Button(
                onClick = {
                    addTag()
                    focus.clearFocus()
                    model.save()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 10.dp).height(48.dp),
                enabled = draft.title.isNotBlank() && !model.working,
                colors = ButtonDefaults.buttonColors(containerColor = accent().strong, contentColor = accent().onStrong),
            ) { Text("Save Memory") }
        }
    }

    if (chooseMedia) {
        val openCamera = { video: Boolean ->
            wantsVideo = video
            camera()
        }
        MediaSheet(model.session, media, onCamera = openCamera) { chooseMedia = false }
    }
    model.dictation?.let { DictationDialog(it, onDone = model::keepDictation, onCancel = model::cancelDictation) }
    // Not before the entry has loaded again, after Android closed the app with the viewer open.
    val attached = draft?.photos.orEmpty()
    viewing?.takeIf { it in attached }?.let { MediaViewer(attached, it) { viewing = null } }
    model.toCrop.firstOrNull { it in attached }?.let { name ->
        CropDialog(
            name = name,
            number = model.cropTotal - model.toCrop.size + 1,
            total = model.cropTotal,
            busy = model.cropping,
            onCrop = { model.crop(name, it) },
            onKeep = { model.keepWhole(name) },
            onClose = model::stopCropping,
        )
    }
    if (pickDate) DayPickerDialog(model.day, onPick = model::moveTo, onClose = { pickDate = false })

    if (confirmLeave) {
        ChoiceDialog(
            title = "Save changes?",
            message = if (draft?.title.isNullOrBlank()) "A memory needs a title before it can be saved."
            else "This memory has changes that are not saved yet.",
            confirmLabel = "Save",
            onConfirm = {
                confirmLeave = false
                // Saving switches to reading by itself.
                if (model.openedByEdit) model.save() else model.save(onBack)
            },
            dismissLabel = "Discard",
            onDismiss = {
                confirmLeave = false
                model.discard()
                close()
            },
            onClose = { confirmLeave = false },
            confirmColor = accent().strong,
            onConfirmColor = accent().onStrong,
            confirmEnabled = !draft?.title.isNullOrBlank() && !model.working,
        )
    }

    if (confirmDelete) {
        ChoiceDialog(
            title = "Delete this memory?",
            message = "This moment will be permanently removed from your local journal.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                model.delete()
                onBack()
            },
            dismissLabel = "Cancel",
            onDismiss = { confirmDelete = false },
            onClose = { confirmDelete = false },
            confirmColor = DangerRed,
            onConfirmColor = Color.White,
        )
    }
}

/** The entry's date, opening the calendar to change it. */
@Composable
private fun DateButton(date: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(date, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp))
            Icon(
                painterResource(R.drawable.ic_pencil),
                contentDescription = "Change date",
                Modifier.size(14.dp),
                tint = accent().strong,
            )
        }
    }
}

/** Title and text on one sheet. */
@Composable
private fun WritingCard(
    draft: Draft,
    onTitle: (String) -> Unit,
    onContent: (String) -> Unit,
    onSpeak: () -> Unit,
    transcribing: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    val titleStyle = heading(MaterialTheme.typography.titleMedium).copy(fontSize = 18.sp, lineHeight = 22.sp)
    // The fields' underlines serve as the dividers inside the card.
    val fieldColors = TextFieldDefaults.colors(
        unfocusedContainerColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        unfocusedIndicatorColor = colors.outlineVariant,
        focusedIndicatorColor = accent.line,
    )
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextField(
                draft.title,
                onTitle,
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                textStyle = titleStyle,
                placeholder = { Text("Give this memory a name…", style = titleStyle) },
                singleLine = true,
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            // The microphone sits in the bottom right corner of the text.
            Column {
                TextField(
                    draft.content,
                    onContent,
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    placeholder = { Text("Start with a little thought… What happened today?", style = MaterialTheme.typography.bodyMedium) },
                    // As tall as what is written. Two lines at least, which the placeholder takes, so
                    // the card does not jump when typing starts.
                    minLines = 2,
                    // Nothing follows the text, so no divider under it.
                    colors = fieldColors.copy(
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (transcribing) "Turning speech into text…" else "",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    // A Surface, not an IconButton: that one draws its background as large as the touch area.
                    Surface(onClick = onSpeak, modifier = Modifier.size(32.dp), shape = CircleShape, color = accent.strong) {
                        Icon(
                            painterResource(R.drawable.ic_mic),
                            contentDescription = "Speak to write",
                            Modifier.padding(6.dp),
                            tint = accent.onStrong,
                        )
                    }
                }
            }
        }
    }
}

/** What is attached to the entry, or an invitation to attach something. */
@Composable
private fun MediaSection(
    photos: List<String>,
    busy: Boolean,
    onAttach: () -> Unit,
    onView: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.padding(horizontal = ScreenPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Photos & videos", style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surfaceContainerLow.copy(alpha = 0.7f))
                .drawBehind {
                    drawRoundRect(
                        accent.line.copy(alpha = 0.6f),
                        cornerRadius = CornerRadius(24.dp.toPx()),
                        style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                    )
                }
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (photos.isEmpty()) {
                Box(
                    Modifier.size(52.dp).background(accent.soft, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_add_photo), contentDescription = null, Modifier.size(22.dp), tint = accent.strong) }
                Column(
                    Modifier.padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "Keep a photo or clip with this note",
                        style = heading(MaterialTheme.typography.titleSmall),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "Your words are enough on their own, or add a quiet visual whenever you'd like.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                // Full width, so that they start at the left, as far in as from the top.
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    photos.forEach { name ->
                        Box {
                            MediaThumbnail(name, 80.dp) { onView(name) }
                            Surface(
                                onClick = { onRemove(name) },
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp),
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.6f),
                                contentColor = Color.White,
                            ) { Icon(Icons.Filled.Close, contentDescription = "Remove from entry", Modifier.padding(4.dp)) }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onAttach,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp).height(44.dp),
                border = BorderStroke(1.dp, colors.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.surfaceContainerLow,
                    contentColor = colors.onSurface,
                ),
            ) {
                Icon(painterResource(R.drawable.ic_photos), contentDescription = null, Modifier.size(18.dp))
                Text(if (busy) "Adding…" else "Choose media", Modifier.padding(start = 8.dp))
            }
        }
    }
}
