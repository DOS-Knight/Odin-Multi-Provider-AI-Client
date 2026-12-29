package com.aura.ai.presentation.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import com.aura.ai.data.local.AttachmentEntity
import com.aura.ai.data.local.AssistantEntity
import com.aura.ai.media.DraftAttachment
import com.aura.ai.media.SpeechInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.ai.R
import com.aura.ai.core.chat.ComposerRules
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.data.local.ConversationEntity
import com.aura.ai.data.local.MessageEntity
import com.aura.ai.data.local.MessageStatus
import com.aura.ai.design.*
import com.aura.ai.presentation.common.MarkdownView
import com.aura.ai.presentation.common.errorMessage
import kotlinx.coroutines.launch

class ChatNav(
    val providers: () -> Unit,
    val models: (providerId: String) -> Unit,
    val settings: () -> Unit,
    val typography: () -> Unit,
    val history: () -> Unit,
    val assistants: () -> Unit,
    val prompts: () -> Unit,
    val memory: () -> Unit,
    val recorder: () -> Unit,
    val bookmarks: () -> Unit,
)

@Composable
fun ChatScreen(nav: ChatNav, vm: ChatViewModel = hiltViewModel()) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val currentId by vm.currentConversationId.collectAsStateWithLifecycle()
    val newTitle = stringResource(R.string.new_chat)

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            DrawerContent(
                conversations, currentId, query, vm::setQuery,
                onNew = { vm.newChat(); scope.launch { drawer.close() } },
                onOpen = { vm.select(it); scope.launch { drawer.close() } },
                onRename = vm::rename, onFavorite = vm::toggleFavorite, onDelete = vm::delete,
                nav = nav,
            )
        },
    ) {
        ChatContent(vm, nav, newTitle, onMenu = { scope.launch { drawer.open() } })
    }
}

@Composable
private fun DrawerContent(
    convList: List<ConversationEntity>, currentId: String?, query: String, onQuery: (String) -> Unit,
    onNew: () -> Unit, onOpen: (String) -> Unit, onRename: (String, String) -> Unit,
    onFavorite: (String) -> Unit, onDelete: (String) -> Unit, nav: ChatNav,
) {
    val c = Aura
    var renaming by remember { mutableStateOf<ConversationEntity?>(null) }
    var deleting by remember { mutableStateOf<ConversationEntity?>(null) }
    ModalDrawerSheet(drawerContainerColor = c.bgBottom, drawerContentColor = c.text, modifier = Modifier.widthIn(max = 340.dp)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.glowA.copy(0.25f), c.bgBottom))).statusBarsPadding().padding(horizontal = Space.md, vertical = Space.lg)) {
            Row(Modifier.padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(Brush.linearGradient(listOf(c.accent, c.accent2))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.AutoAwesome, null, tint = c.onAccent, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(Space.md))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = c.text)
            }
            Spacer(Modifier.height(Space.lg))
            AuraButton(stringResource(R.string.new_chat), onNew, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
            Spacer(Modifier.height(Space.md))
            AuraTextField(query, onQuery, stringResource(R.string.search_chats), trailing = if (query.isNotEmpty()) ({ Icon(Icons.Default.Close, stringResource(R.string.cancel), tint = c.textMuted, modifier = Modifier.size(18.dp).clickable { onQuery("") }) }) else null)
            SectionHeader(stringResource(R.string.chats))
            if (convList.isEmpty()) {
                Text(stringResource(R.string.no_chats), color = c.textMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(Space.sm))
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(convList, key = { it.id }) { conv ->
                    var menu by remember { mutableStateOf(false) }
                    val selected = conv.id == currentId
                    Row(
                        Modifier.fillMaxWidth().clip(Radius.md)
                            .background(if (selected) c.accent.copy(0.16f) else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { onOpen(conv.id) }.padding(start = Space.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selected) Box(Modifier.width(3.dp).height(20.dp).clip(Radius.pill).background(c.accent))
                        if (selected) Spacer(Modifier.width(Space.sm))
                        if (conv.favorite) Icon(Icons.Default.Star, null, tint = c.accent, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                        AuraText(conv.title, Modifier.weight(1f), MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Box {
                            AuraIconButton(Icons.Default.MoreVert, stringResource(R.string.menu), { menu = true }, tint = c.textMuted)
                            AuraMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text(stringResource(R.string.rename)) }, { menu = false; renaming = conv }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                                DropdownMenuItem({ Text(stringResource(R.string.favorite)) }, { menu = false; onFavorite(conv.id) }, leadingIcon = { Icon(Icons.Default.Star, null) })
                                DropdownMenuItem({ Text(stringResource(R.string.delete), color = c.danger) }, { menu = false; deleting = conv }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.danger) })
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = c.borderLo, modifier = Modifier.padding(vertical = Space.xs))
            // Primary destinations first; library and tools are grouped so the drawer stays a short, scannable list.
            DrawerLink(Icons.Default.History, stringResource(R.string.history), nav.history)
            DrawerLink(Icons.Default.Bookmarks, stringResource(R.string.bookmarks), nav.bookmarks)
            Row(Modifier.fillMaxWidth().padding(top = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                DrawerChip(Icons.Default.SmartToy, stringResource(R.string.assistants), nav.assistants, Modifier.weight(1f))
                DrawerChip(Icons.Default.LibraryBooks, stringResource(R.string.prompt_library), nav.prompts, Modifier.weight(1f))
                DrawerChip(Icons.Default.Psychology, stringResource(R.string.memory), nav.memory, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().padding(top = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                DrawerChip(Icons.Default.Mic, stringResource(R.string.voice_recorder), nav.recorder, Modifier.weight(1f))
                DrawerChip(Icons.Default.Hub, stringResource(R.string.providers), nav.providers, Modifier.weight(1f))
                DrawerChip(Icons.Default.Settings, stringResource(R.string.settings), nav.settings, Modifier.weight(1f))
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
    renaming?.let { conv ->
        var text by remember(conv.id) { mutableStateOf(conv.title) }
        AlertDialog(
            onDismissRequest = { renaming = null }, containerColor = c.surface, shape = Radius.xl, titleContentColor = c.text, textContentColor = c.textMuted,
            title = { Text(stringResource(R.string.rename)) },
            text = { AuraTextField(text, { text = it }, stringResource(R.string.rename)) },
            confirmButton = { TextButton({ onRename(conv.id, text); renaming = null }) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton({ renaming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    deleting?.let { conv ->
        AlertDialog(
            onDismissRequest = { deleting = null }, containerColor = c.surface, shape = Radius.xl, titleContentColor = c.text, textContentColor = c.textMuted,
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_chat_msg)) },
            confirmButton = { TextButton({ onDelete(conv.id); deleting = null }) { Text(stringResource(R.string.delete), color = c.danger) } },
            dismissButton = { TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Compact icon-over-label tile for secondary destinations; the full tile is a >=48dp target. */
@Composable
private fun DrawerChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.heightIn(min = 64.dp).clip(Radius.md).background(Aura.glass).border(1.dp, Aura.borderLo, Radius.md)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(vertical = Space.sm, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Aura.accent, modifier = Modifier.size(22.dp))
        Text(label, color = Aura.text, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun DrawerLink(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(Radius.md).clickable(onClick = onClick).padding(Space.md), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Aura.accent); Spacer(Modifier.width(Space.md)); Text(label, color = Aura.text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ChatContent(vm: ChatViewModel, nav: ChatNav, newTitle: String, onMenu: () -> Unit) {
    val c = Aura
    val messages by vm.messages.collectAsStateWithLifecycle()
    val atts by vm.messageAttachments.collectAsStateWithLifecycle()
    val conv by vm.conversation.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val providers by vm.providers.collectAsStateWithLifecycle()
    val assistants by vm.assistants.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val processing by vm.processing.collectAsStateWithLifecycle()
    val attachError by vm.attachError.collectAsStateWithLifecycle()
    val speakingId by vm.tts.speakingId.collectAsStateWithLifecycle()
    val ttsError by vm.tts.error.collectAsStateWithLifecycle()
    val inbox by vm.inbox.pending.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<MessageEntity?>(null) }
    var showSystem by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<AttachmentEntity?>(null) }
    val listState = rememberLazyListState()

    // Derived once per change of providers/conversation, not on every streaming tick (this screen recomposes ~12x/s while streaming).
    val enabled = remember(providers) { providers.filter { it.enabled } }
    val effective = remember(enabled, conv?.providerId) { enabled.firstOrNull { it.id == conv?.providerId } ?: enabled.firstOrNull { it.isDefault } ?: enabled.firstOrNull() }
    val modelLabel = (conv?.model?.takeIf { conv?.providerId == effective?.id } ?: effective?.model).orEmpty()
    val activeAssistant = assistants.firstOrNull { it.id == conv?.assistantId } ?: assistants.firstOrNull { it.isDefault && conv == null }

    // text handed over by the prompt library / voice recorder
    LaunchedEffect(inbox) { inbox?.let { input = if (input.isBlank()) it else input.trimEnd() + "\n" + it; vm.inbox.consume() } }
    val lastLen = messages.lastOrNull()?.content?.length ?: 0
    // Follow the stream only while the reader is at (or near) the bottom; never yank them away from older messages.
    val nearBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            last == null || last.index >= info.totalItemsCount - 2
        }
    }
    val bookmarked by vm.bookmarkedIds.collectAsStateWithLifecycle()
    // Android 13+: the media notification needs POST_NOTIFICATIONS. Asked once, only when the user first reads aloud;
    // if declined, reading (and background playback) still works, only the notification controls are not shown.
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun speak(m: MessageEntity) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !askedNotifications &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) { askedNotifications = true; notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        vm.speak(m)
    }
    val jump by vm.jump.collectAsStateWithLifecycle()
    LaunchedEffect(messages.size, lastLen) {
        if (messages.isNotEmpty() && jump == null && (nearBottom || ui.generating && messages.lastOrNull()?.role == "user")) listState.scrollToItem(messages.lastIndex)
    }
    // Opened from Bookmarks: wait until the target conversation's messages are loaded, then scroll to the message.
    LaunchedEffect(jump, messages) {
        val target = jump ?: return@LaunchedEffect
        val idx = messages.indexOfFirst { it.id == target }
        if (idx >= 0) { listState.scrollToItem(idx); vm.consumeJump() }
    }

    // ── pickers and permissions ──
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(8)) { vm.attach(it) }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.attach(it) }
    val audio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.attach(listOf(u)) } }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.openVideo(u) } }
    val ocrPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.openOcr(u) } }
    val ocrState by vm.ocr.collectAsStateWithLifecycle()
    val ocrData = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.importOcrData(u) } }
    val ocrInstalled by vm.ocrInstalled.collectAsStateWithLifecycle()
    ocrState?.let { o -> OcrDialog(o, ocrInstalled, vm::setOcrScript, vm::editOcrText, { ocrData.launch(arrayOf("*/*")) }, vm::removeOcrData, vm::confirmOcr, vm::cancelOcr) }
    val videoState by vm.video.collectAsStateWithLifecycle()
    videoState?.let { v -> VideoFramesDialog(v, vm::setVideoCount, vm::toggleFrame, vm::confirmVideo, vm::cancelVideo) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) cameraUri?.let { vm.attach(listOf(it)) } }
    val launchCamera = {
        val f = File(ctx.cacheDir, "camera").apply { mkdirs() }.let { File(it, "cap_${System.currentTimeMillis()}.jpg") }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f); cameraUri = uri; camera.launch(uri)
    }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) launchCamera() else vm.reportPermissionDenied() }
    var voiceMsg by remember { mutableStateOf<Int?>(null) }
    var dictating by remember { mutableStateOf(false) }
    var dictBase by remember { mutableStateOf("") }
    val speech = remember {
        SpeechInput(ctx, onPartial = { input = (dictBase + " " + it).trim() }, onFinal = { input = (dictBase + " " + it).trim() },
            onError = { code -> voiceMsg = if (code == android.speech.SpeechRecognizer.ERROR_NO_MATCH || code == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT) R.string.stt_nothing else R.string.stt_failed },
            onState = { dictating = it })
    }
    DisposableEffect(Unit) { onDispose { speech.stop() } }
    val startDictation = {
        if (!speech.available()) voiceMsg = R.string.stt_unavailable else { dictBase = input; speech.start(settings.sttLanguage) }
    }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) startDictation() else voiceMsg = R.string.mic_denied }

    AuraBackground(ambient = true) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().glassHeader()
                    .padding(horizontal = Space.sm, vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AuraIconButton(Icons.Default.Menu, stringResource(R.string.menu), onMenu)
                var chip by remember { mutableStateOf(false) }
                Column(
                    Modifier.weight(1f).heightIn(min = Dimens.touch).clip(Radius.md)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { chip = true }
                        .padding(horizontal = Space.sm),
                    verticalArrangement = Arrangement.Center,
                ) {
                    AuraText(conv?.title ?: newTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Box {
                        Row(Modifier.clip(Radius.pill).background(c.accent.copy(0.12f)).padding(start = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when {
                                    settings.autoModel -> stringResource(R.string.auto_model_chip)
                                    effective == null -> stringResource(R.string.no_model)
                                    else -> "${effective.name} · ${modelLabel.ifBlank { stringResource(R.string.choose_model) }}"
                                }, color = c.accent, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            )
                            Icon(Icons.Default.ArrowDropDown, null, tint = c.accent, modifier = Modifier.size(16.dp))
                        }
                        AuraMenu(chip, { chip = false }) {
                            enabled.forEach { p ->
                                DropdownMenuItem({ Text("${p.name}${if (p.model.isNotBlank()) " · ${p.model}" else ""}", maxLines = 1) }, { chip = false; vm.selectProvider(p, newTitle) })
                            }
                            if (effective != null) DropdownMenuItem({ Text(stringResource(R.string.browse_models)) }, { chip = false; nav.models(effective.id) })
                            DropdownMenuItem({ Text(stringResource(R.string.providers)) }, { chip = false; nav.providers() })
                        }
                    }
                }
                var asst by remember { mutableStateOf(false) }
                Box {
                    AuraIconButton(Icons.Default.SmartToy, activeAssistant?.name ?: stringResource(R.string.assistants), { asst = true }, tint = c.accent)
                    AuraMenu(asst, { asst = false }) {
                        assistants.forEach { a ->
                            DropdownMenuItem({ Text((if (a.id == activeAssistant?.id) "✓ " else "") + a.name, maxLines = 1) }, { asst = false; vm.selectAssistant(a, newTitle) })
                        }
                        DropdownMenuItem({ Text(stringResource(R.string.assistants)) }, { asst = false; nav.assistants() })
                    }
                }
                var more by remember { mutableStateOf(false) }
                Box {
                    AuraIconButton(Icons.Default.MoreVert, stringResource(R.string.menu), { more = true })
                    AuraMenu(more, { more = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.system_instructions)) }, { more = false; showSystem = true }, enabled = conv != null)
                        DropdownMenuItem({ Text(stringResource(R.string.share_conversation)) }, {
                            more = false
                            scope.launch {
                                val md = vm.exportMarkdown()
                                if (md.isNotBlank()) ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, md), null))
                            }
                        }, enabled = conv != null)
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty()) {
                    if (enabled.isEmpty()) {
                        EmptyState(Icons.Default.Hub, stringResource(R.string.no_providers_title), stringResource(R.string.no_providers_body), Modifier.align(Alignment.Center)) {
                            AuraButton(stringResource(R.string.add_provider_cta), nav.providers)
                        }
                    } else EmptyState(Icons.Default.AutoAwesome, stringResource(R.string.empty_chat_title), stringResource(R.string.empty_chat_body), Modifier.align(Alignment.Center))
                } else {
                    LazyColumn(state = listState, modifier = Modifier.widthIn(max = maxContentWidth()).fillMaxSize().align(Alignment.TopCenter), contentPadding = PaddingValues(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        items(messages, key = { it.id }, contentType = { it.role }) { m ->
                            Box(Modifier.animateItem()) { MessageItem(
                                m, atts[m.id].orEmpty(), isLast = m.id == messages.last().id, generating = ui.generating, speaking = speakingId == m.id,
                                bookmarked = m.id in bookmarked, onBookmark = { vm.toggleBookmark(m) },
                                onRegenerate = { vm.regenerate(m.id) }, onDelete = { vm.deleteMessage(m.id) }, onEdit = { editing = m },
                                onSpeak = { speak(m) }, onOpenAttachment = { preview = it },
                            ) }
                        }
                    }
                }
                if (messages.isNotEmpty() && !nearBottom) {
                    AuraIconButton(
                        Icons.Default.KeyboardArrowDown, stringResource(R.string.jump_latest), { scope.launch { listState.animateScrollToItem(messages.lastIndex) } },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Space.sm).glass(CircleShape, strong = true), tint = c.accent,
                    )
                }
            }

            ui.error?.let { e ->
                ErrorBanner(
                    errorMessage(e.kind.name, e.detail), Modifier.padding(horizontal = Space.lg, vertical = Space.xs),
                    actionLabel = when (e.kind) {
                        ErrorKind.NO_PROVIDER, ErrorKind.UNSUPPORTED_PROVIDER -> stringResource(R.string.providers)
                        ErrorKind.FREE_ONLY_BLOCKED, ErrorKind.AUTO_NO_MODEL -> stringResource(R.string.settings)
                        else -> stringResource(R.string.retry)
                    },
                    onAction = {
                        vm.dismissError()
                        when (e.kind) {
                            ErrorKind.NO_PROVIDER, ErrorKind.UNSUPPORTED_PROVIDER -> nav.providers()
                            ErrorKind.FREE_ONLY_BLOCKED, ErrorKind.AUTO_NO_MODEL -> nav.settings()
                            else -> vm.retry()
                        }
                    },
                )
            }
            attachError?.let { e -> ErrorBanner(errorMessage(e.kind.name, e.detail), Modifier.padding(horizontal = Space.lg, vertical = Space.xs), stringResource(R.string.dismiss), vm::dismissAttachError) }
            voiceMsg?.let { ErrorBanner(stringResource(it), Modifier.padding(horizontal = Space.lg, vertical = Space.xs), stringResource(R.string.dismiss)) { voiceMsg = null } }
            ttsError?.let { e ->
                ErrorBanner(if (e is com.aura.ai.media.TtsController.Error.MissingLanguage) stringResource(R.string.tts_missing_lang, e.tag) else stringResource(R.string.tts_no_engine),
                    Modifier.padding(horizontal = Space.lg, vertical = Space.xs), stringResource(R.string.dismiss), vm.tts::clearError)
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { Column(Modifier.widthIn(max = maxContentWidth())) { SpeechPlayer(vm.tts); Composer(
                value = input, onChange = { input = it }, generating = ui.generating, drafts = drafts, processing = processing, dictating = dictating,
                onSend = { vm.send(input, newTitle); input = "" }, onStop = vm::stop,
                onRemove = vm::removeDraft, onCancelProcessing = vm::cancelProcessing,
                onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onCamera = {
                    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) launchCamera() else camPerm.launch(Manifest.permission.CAMERA)
                },
                onDocument = { docs.launch(arrayOf("text/*", "application/pdf", "application/json", "application/xml", "text/csv",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream")) },
                onAudioFile = { audio.launch(arrayOf("audio/*")) }, onVideo = { videoPicker.launch(arrayOf("video/*")) }, onOcr = { ocrPicker.launch(arrayOf("image/*", "application/pdf")) }, onRecord = nav.recorder,
                onMic = {
                    if (dictating) speech.stop()
                    else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startDictation() else micPerm.launch(Manifest.permission.RECORD_AUDIO)
                },
            ) } }
        }
    }

    editing?.let { m ->
        var text by remember(m.id) { mutableStateOf(m.content) }
        AlertDialog(
            onDismissRequest = { editing = null }, containerColor = c.surface, shape = Radius.xl, titleContentColor = c.text, textContentColor = c.textMuted, title = { Text(stringResource(R.string.edit_message)) },
            text = { AuraTextField(text, { text = it }, stringResource(R.string.edit_message), singleLine = false, minLines = 3) },
            confirmButton = { TextButton({ vm.editAndResend(m.id, text); editing = null }, enabled = text.isNotBlank() && !ui.generating) { Text(stringResource(R.string.send)) } },
            dismissButton = { TextButton({ editing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showSystem) {
        var text by remember(conv?.id) { mutableStateOf(conv?.systemPrompt.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showSystem = false }, containerColor = c.surface, shape = Radius.xl, titleContentColor = c.text, textContentColor = c.textMuted, title = { Text(stringResource(R.string.system_instructions)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Text(stringResource(R.string.system_instructions_hint), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
                    AuraTextField(text, { text = it }, stringResource(R.string.system_instructions), singleLine = false, minLines = 4)
                }
            },
            confirmButton = { TextButton({ vm.setSystemPrompt(text); showSystem = false }) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton({ showSystem = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    preview?.let { a -> AttachmentViewer(a, vm) { preview = null } }
}

@Composable
private fun rememberThumb(file: File, maxSide: Int = 160): androidx.compose.ui.graphics.ImageBitmap? {
    val key = "${file.path}@$maxSide"
    val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(thumbCache.get(key), key) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(file.path, b)
                val o = BitmapFactory.Options().apply { inSampleSize = com.aura.ai.core.img.ImageMath.sampleSize(b.outWidth, b.outHeight, maxSide) }
                BitmapFactory.decodeFile(file.path, o)?.asImageBitmap()?.also { thumbCache.put(key, it) }
            }.getOrNull()
        }
    }
    return bmp
}

/** Decoded thumbnails, bounded to 8 MB, so scrolling a long chat does not decode the same image again and again. */
private val thumbCache = object : android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: androidx.compose.ui.graphics.ImageBitmap) = value.asAndroidBitmap().byteCount
}

/** Full-size image preview, or the extracted text of a document (page by page for PDFs). */
@Composable
private fun AttachmentViewer(a: AttachmentEntity, vm: ChatViewModel, onClose: () -> Unit) {
    val c = Aura
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).glass(Radius.lg, strong = true).background(c.bgBottom.copy(0.9f)).padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AuraText(a.name, Modifier.weight(1f), MaterialTheme.typography.titleMedium, maxLines = 1)
                AuraIconButton(Icons.Default.Close, stringResource(R.string.close), onClose)
            }
            if (a.kind == "image") {
                val img = rememberThumb(vm.attachmentFile(a), 1600)
                if (img != null) Image(img, a.name, Modifier.fillMaxWidth().weight(1f, false), contentScale = ContentScale.Fit)
                else Text(stringResource(R.string.file_missing), color = c.textMuted)
            } else {
                val text by produceState<String?>(null, a.id) { value = vm.attachmentText(a).orEmpty() }
                val pages = remember(text) { if (a.kind == "pdf") text?.split('\u000C').orEmpty() else listOf(text.orEmpty()) }
                var page by remember { mutableIntStateOf(0) }
                if (pages.size > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                    AuraIconButton(Icons.Default.ChevronLeft, stringResource(R.string.prev_page), { page = (page - 1).coerceAtLeast(0) }, enabled = page > 0)
                    Text(stringResource(R.string.page_of, page + 1, pages.size), color = c.textMuted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    AuraIconButton(Icons.Default.ChevronRight, stringResource(R.string.next_page), { page = (page + 1).coerceAtMost(pages.lastIndex) }, enabled = page < pages.lastIndex)
                }
                Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) { AuraText(pages.getOrElse(page) { "" }, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun AttachmentChip(name: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.minimumInteractiveComponentSize().clip(Radius.md).background(Aura.glassStrong).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Aura.accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
        Text(name, color = Aura.text, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.widthIn(max = 160.dp))
    }
}

private fun kindIcon(kind: String) = when (kind) { "pdf" -> Icons.Default.PictureAsPdf; "audio" -> Icons.Default.Audiotrack; "office" -> Icons.Default.TableChart; else -> Icons.Default.Description }

@Composable
private fun MessageItem(
    m: MessageEntity, attachments: List<AttachmentEntity>, isLast: Boolean, generating: Boolean, speaking: Boolean, bookmarked: Boolean, onBookmark: () -> Unit,
    onRegenerate: () -> Unit, onDelete: () -> Unit, onEdit: () -> Unit, onSpeak: () -> Unit, onOpenAttachment: (AttachmentEntity) -> Unit,
) {
    val c = Aura
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    val isUser = m.role == "user"
    val streaming = m.status == MessageStatus.STREAMING
    // Physical placement is fixed: the user's bubble is always on the right and the assistant's on the left, in every language.
    // The row is laid out LTR; the content inside is re-provided with the app's real direction so text, Markdown, bidi and
    // punctuation still follow Persian/Arabic RTL.
    val textDirection = LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
        if (attachments.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                items(attachments, key = { it.id }) { a ->
                    if (a.kind == "image") {
                        val thumb = rememberThumb(File(ctx.filesDir, a.path))
                        Box(Modifier.size(84.dp).clip(Radius.md).background(c.glassStrong).clickable { onOpenAttachment(a) }) {
                            if (thumb != null) Image(thumb, a.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    } else AttachmentChip(a.name, kindIcon(a.kind)) { onOpenAttachment(a) }
                }
            }
        }
        if (isUser) {
            if (m.content.isNotBlank()) {
                val shape = Radius.bubble // always on the right, so the LTR tail corner is always correct
                Box(
                    Modifier.widthIn(max = 440.dp).fillMaxWidth(0.86f).wrapContentWidth(Alignment.End)
                        .clip(shape).background(Brush.linearGradient(listOf(c.accent, c.accent2)))
                        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(0.35f), Color.Transparent)), shape)
                        .padding(horizontal = Space.lg, vertical = Space.md)
                ) { CompositionLocalProvider(LocalLayoutDirection provides textDirection) { AuraText(m.content, style = MaterialTheme.typography.bodyLarge, color = c.onAccent) } }
            }
        } else {
            CompositionLocalProvider(LocalLayoutDirection provides textDirection) {
            Column(Modifier.fillMaxWidth().glassFlat(Radius.lg).padding(horizontal = Space.lg, vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                m.model?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Brush.linearGradient(listOf(c.accent, c.accent2))), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AutoAwesome, null, tint = c.onAccent, modifier = Modifier.size(13.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(it, color = c.textMuted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
                if (m.content.isNotEmpty()) androidx.compose.foundation.text.selection.SelectionContainer { MarkdownView(m.content) }
                if (streaming && m.content.isEmpty()) TypingDots()
                if (m.status == MessageStatus.ERROR) ErrorBanner(errorMessage(m.errorKind, m.errorDetail), actionLabel = if (!generating) stringResource(R.string.retry) else null, onAction = onRegenerate)
            }
            }
        }
        if (!streaming) {
            Row {
                AuraIconButton(Icons.Default.ContentCopy, stringResource(R.string.copy), { clip.setText(AnnotatedString(m.content)) }, tint = c.textMuted, compact = true)
                if (!isUser && m.content.isNotBlank()) AuraIconButton(if (speaking) Icons.Default.StopCircle else Icons.Default.VolumeUp, stringResource(if (speaking) R.string.stop_speaking else R.string.speak), onSpeak, tint = if (speaking) c.accent else c.textMuted, compact = true)
                if (isUser) AuraIconButton(Icons.Default.Edit, stringResource(R.string.edit), onEdit, tint = c.textMuted, enabled = !generating, compact = true)
                if (!isUser && isLast) AuraIconButton(Icons.Default.Refresh, stringResource(R.string.regenerate), onRegenerate, tint = c.textMuted, enabled = !generating, compact = true)
                AuraIconButton(
                    if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    stringResource(if (bookmarked) R.string.bookmark_remove else R.string.bookmark_add), onBookmark, tint = if (bookmarked) c.accent else c.textMuted, compact = true,
                )
                var more by remember { mutableStateOf(false) }
                Box {
                    AuraIconButton(Icons.Default.MoreVert, stringResource(R.string.more_actions), { more = true }, tint = c.textMuted, compact = true)
                    AuraMenu(more, { more = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.share)) }, {
                            more = false
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, m.content), null))
                        })
                        DropdownMenuItem({ Text(stringResource(R.string.delete), color = c.danger) }, { more = false; onDelete() }, enabled = !generating)
                    }
                }
                Text(
                    java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(m.createdAt)),
                    color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = Space.sm),
                )
            }
        }
    }
    }
}

@Composable
private fun Composer(
    value: String, onChange: (String) -> Unit, generating: Boolean, drafts: List<DraftAttachment>, processing: List<Processing>, dictating: Boolean,
    onSend: () -> Unit, onStop: () -> Unit, onRemove: (DraftAttachment) -> Unit, onCancelProcessing: (String) -> Unit,
    onGallery: () -> Unit, onCamera: () -> Unit, onDocument: () -> Unit, onAudioFile: () -> Unit, onVideo: () -> Unit, onOcr: () -> Unit, onRecord: () -> Unit, onMic: () -> Unit,
) {
    val c = Aura
    var focused by remember { mutableStateOf(false) }
    // One compact rounded container: attachments strip on top, then [attach] [text field] [dictate] [send/stop] on one row that
    // grows with the text (up to 6 lines) while the buttons stay anchored to its bottom edge.
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.sm)
            .glassField(Radius.composer, focused)
            .padding(start = Space.xs, end = Space.xs, top = Space.xs, bottom = Space.xs),
    ) {
        if (drafts.isNotEmpty() || processing.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = Space.sm), modifier = Modifier.padding(top = Space.sm, bottom = Space.xs)) {
                items(drafts, key = { it.id }) { d ->
                    Box {
                        if (d.kind == "image") {
                            val t = rememberThumb(d.file)
                            Box(Modifier.size(64.dp).clip(Radius.md).background(c.glass)) { if (t != null) Image(t, d.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        } else AttachmentChip(d.name, kindIcon(d.kind)) {}
                        Box(Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-14).dp).minimumInteractiveComponentSize().clickable(role = androidx.compose.ui.semantics.Role.Button) { onRemove(d) }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(c.bgBottom), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Close, stringResource(R.string.remove), tint = c.text, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
                items(processing, key = { it.id }) { p ->
                    Row(Modifier.clip(Radius.md).background(c.glass).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (p.progress == null) CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                        else CircularProgressIndicator({ p.progress ?: 0f }, Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(p.name, color = c.textMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.widthIn(max = 110.dp))
                        AuraIconButton(Icons.Default.Close, stringResource(R.string.cancel), { onCancelProcessing(p.id) }, Modifier.size(28.dp), c.textMuted)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            var menu by remember { mutableStateOf(false) }
            Box {
                AuraIconButton(Icons.Default.AttachFile, stringResource(R.string.attach), { menu = true }, tint = c.accent, compact = true)
                AuraMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.attach_gallery)) }, { menu = false; onGallery() }, leadingIcon = { Icon(Icons.Default.Image, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.attach_camera)) }, { menu = false; onCamera() }, leadingIcon = { Icon(Icons.Default.PhotoCamera, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.attach_document)) }, { menu = false; onDocument() }, leadingIcon = { Icon(Icons.Default.Description, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.attach_audio_file)) }, { menu = false; onAudioFile() }, leadingIcon = { Icon(Icons.Default.Audiotrack, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.attach_video)) }, { menu = false; onVideo() }, leadingIcon = { Icon(Icons.Default.Videocam, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.attach_ocr)) }, { menu = false; onOcr() }, leadingIcon = { Icon(Icons.Default.DocumentScanner, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.voice_recorder)) }, { menu = false; onRecord() }, leadingIcon = { Icon(Icons.Default.Mic, null) })
                }
            }
            BasicTextField(
                value = value, onValueChange = onChange, maxLines = 6,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text, textDirection = TextDirection.Content),
                cursorBrush = SolidColor(c.accent),
                decorationBox = { inner ->
                    Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(stringResource(if (dictating) R.string.listening else R.string.type_message), color = c.textMuted, style = MaterialTheme.typography.bodyLarge)
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).padding(horizontal = Space.xs).onFocusChanged { focused = it.isFocused },
            )
            AuraIconButton(if (dictating) Icons.Default.MicOff else Icons.Default.Mic, stringResource(if (dictating) R.string.stop_dictation else R.string.dictate), onMic, tint = if (dictating) c.danger else c.textMuted, compact = true)
            val canSend = ComposerRules.canSend(value, drafts.size, processing.size)
            Box(
                Modifier.size(Dimens.touchCompact)
                    .clickable(enabled = generating || canSend, role = androidx.compose.ui.semantics.Role.Button, onClick = if (generating) onStop else onSend),
                contentAlignment = Alignment.Center,
            ) { Box(
                Modifier.size(34.dp).clip(CircleShape)
                    .background(if (generating || canSend) Brush.linearGradient(listOf(c.accent, c.accent2)) else Brush.linearGradient(listOf(c.glassStrong, c.glassStrong))),
                contentAlignment = Alignment.Center,
            ) {
                if (generating) Icon(Icons.Default.Stop, stringResource(R.string.stop), Modifier.size(Dimens.iconCompact), tint = c.onAccent)
                else Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), Modifier.size(Dimens.iconCompact), tint = if (canSend) c.onAccent else c.textMuted)
            } }
        }
    }
}
