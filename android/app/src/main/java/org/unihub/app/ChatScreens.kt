package org.unihub.app

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.runtime.mutableIntStateOf
import java.util.UUID
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Flag
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Who used the chat lately (the `online` action), shared by the Chat tab and the online list */
object Presence {
    val users = kotlinx.coroutines.flow.MutableStateFlow<List<OnlineUser>>(emptyList())
    val count = kotlinx.coroutines.flow.MutableStateFlow(0)
    suspend fun load() {
        runCatching {
            // everyone sees who is online now; only admins also get who is offline
            val r = if (Account.signedIn) Account.call("online") else AccountsApi.call("online", emptyMap())
            users.value = r["users"].decodeAs<List<OnlineUser>>().orEmpty()
            count.value = r.str("onlineCount")?.toDoubleOrNull()?.toInt() ?: users.value.count { it.online }
        }
    }
}

/** The Chat tab: rooms, or a sign-in prompt */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatTab() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val user by Account.user.collectAsState()
    val rooms by Account.rooms.collectAsState()
    val pending by ChatNotifier.pendingRoom.collectAsState()
    val online by Presence.users.collectAsState()
    if (user != null) CommunityRulesGate()
    val onlineCount by Presence.count.collectAsState()
    var menuFor by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ChatRoom?>(null) }
    var section by rememberSaveable { mutableStateOf("messages") }
    val dmUnread by Dms.unread.collectAsState()
    LaunchedEffect(pending, user) {
        val r = pending ?: return@LaunchedEffect
        if (user != null) {
            ChatNotifier.pendingRoom.value = null
            if (r == "__dm") section = "messages" else nav.navigate("room/$r")
        }
    }
    LaunchedEffect(user) { if (user != null) { Account.refresh(); Presence.load() } }
    LaunchedEffect(user?.id) { if (user != null) while (true) { Dms.load(); delay(20_000) } }

    Screen("Chat", back = false, large = true, actions = {
        if (user?.isAdmin == true) IconButton(onClick = { adding = true }) { Icon(Icons.Filled.AddComment, tr("Add a room")) }
        if (user != null) IconButton(onClick = { nav.navigate("account") }) { Avatar(user!!.name, user!!.color, 30.dp, user!!.isAdmin, user!!.avatar) }
    }) { pad ->
        val u = user
        if (u == null) { Box(Modifier.padding(pad)) { SignInPrompt() }; return@Screen }
        LazyColumn(Modifier.padding(pad)) {
            item {
                Dock(listOf(
                    DockItem("Messages", Icons.Filled.Send, section == "messages", dmUnread) { section = "messages" },
                    DockItem("Rooms", Icons.Filled.Forum, section != "messages") { section = "rooms" },
                    DockItem("New", Icons.Filled.Edit) { nav.navigate("newmessage") },
                    DockItem("Friends", Icons.Filled.People) { nav.navigate(Routes.FRIENDS) },
                    DockItem("Online", Icons.Filled.Public) { nav.navigate("online") },
                    DockItem("Profile", Icons.Filled.Person) { nav.navigate("account") },
                ))
            }
            if (section == "messages") item { DmConversations() }
            if (section != "messages") item { OnlineBox(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
            if (section != "messages") item {
                Group(footer = "Be kind and helpful. Don't share exam answers during an exam, private info or anything illegal. Admins can remove messages and ban accounts.") {
                    rooms.forEachIndexed { i, r ->
                        if (i > 0) Divider()
                        Box {
                            Row(
                                Modifier.fillMaxWidth()
                                    .combinedClickable(onClick = { nav.navigate("room/${r.id}") }, onLongClick = { if (u.isAdmin) menuFor = r.id })
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(Modifier.size(46.dp).clip(CircleShape).background(accent.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
                                    Text(r.emoji, fontSize = 22.sp, textAlign = TextAlign.Center)
                                }
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(r.name, style = MaterialTheme.typography.bodyLarge)
                                        if (r.adminOnly == true) Badge(tr("ADMINS POST"), Brand.orange)
                                        if (r.locked == true) Icon(Icons.Filled.Lock, tr("Locked"), Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (r.archived == true) Badge(tr("ARCHIVED"), Color.Gray)
                                    }
                                    if (r.about.isNotEmpty()) Text(r.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            DropdownMenu(menuFor == r.id, { menuFor = null }) {
                                DropdownMenuItem(text = { Text("Edit room") }, leadingIcon = { Icon(Icons.Filled.Tune, null) }, onClick = { menuFor = null; editing = r })
                                DropdownMenuItem(
                                    text = { Text(if (r.locked == true) "Unlock" else "Lock") },
                                    leadingIcon = { Icon(if (r.locked == true) Icons.Filled.LockOpen else Icons.Filled.Lock, null) },
                                    onClick = { menuFor = null; scope.launch { quickRoom(r, locked = r.locked != true) } },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (r.archived == true) "Unarchive" else "Archive") },
                                    leadingIcon = { Icon(Icons.Filled.Archive, null) },
                                    onClick = { menuFor = null; scope.launch { quickRoom(r, archived = r.archived != true) } },
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    tr("Signed in as @%s").format(u.username), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
    if (adding) RoomEditor(null) { adding = false }
    editing?.let { r -> RoomEditor(r) { editing = null } }
}

/** Everyone who used the chat lately: online first, then last seen */
@Composable
fun OnlineScreen() {
    val nav = LocalNav.current
    val users by Presence.users.collectAsState()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { Presence.load() }
    Screen(tr("Who's online")) { pad ->
        LazyColumn(Modifier.padding(pad)) {
            item {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    placeholder = { Text(tr("Search people")) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true, shape = RoundedCornerShape(14.dp),
                )
            }
            listOf(true, false).forEach { on ->
                val list = users.filter { it.online == on && (query.isBlank() || it.displayName.contains(query.trim(), ignoreCase = true)) }
                if (list.isNotEmpty()) item {
                    Group(header = (if (on) tr("Online · %d") else tr("Offline · %d")).format(list.size)) {
                        list.forEachIndexed { i, o ->
                            if (i > 0) Divider()
                            Row(
                                Modifier.fillMaxWidth().clickable { nav.navigate("profile/${o.id}") }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Avatar(o.displayName, o.color ?: "#8C1D40", 40.dp, o.role == "admin", o.avatar, o.online)
                                Column(Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(o.displayName, fontWeight = FontWeight.SemiBold)
                                        BadgeRow(o.badges, compact = true)
                                    }
                                    Text(
                                        if (o.online) tr("Online now") else lastSeenText(o.lastSeen), style = MaterialTheme.typography.bodySmall,
                                        color = if (o.online) Brand.green else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val dayFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun dayLabel(d: LocalDate): String {
    val today = LocalDate.now()
    return when (d) { today -> tr("Today"); today.minusDays(1) -> tr("Yesterday"); else -> d.format(dayFmt) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatRoomScreen(roomId: String) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rooms by Account.rooms.collectAsState()
    val user by Account.user.collectAsState()
    var serverRoom by remember { mutableStateOf<ChatRoom?>(null) }
    val room = serverRoom ?: rooms.firstOrNull { it.id == roomId } ?: ChatRoom(roomId, roomId.replaceFirstChar { it.uppercase() })
    val messages = remember { mutableStateListOf<ChatMessage>() }
    val people = remember { mutableStateMapOf<String, ChatPerson>() }
    var pinned by remember { mutableStateOf<ChatMessage?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var disappear by remember { mutableIntStateOf(0) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var banTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var roomSettings by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val admin = Account.isAdmin
    var reporting by remember { mutableStateOf<ReportTarget?>(null) }
    var blocking by remember { mutableStateOf<BlockTarget?>(null) }
    reporting?.let { t -> ReportDialog(t) { reporting = null } }
    blocking?.let { t -> BlockDialog(t, { blocking = null }, { id -> messages.removeAll { it.userId == id } }) }
    val canPost = admin || (room.adminOnly != true && room.locked != true && room.archived != true)

    // false until the first full answer from the server; until then the saved copy is on screen
    var synced by remember(roomId) { mutableStateOf(false) }
    suspend fun fetch() {
        val f = mutableMapOf<String, Any?>("room" to roomId)
        if (synced) messages.lastOrNull { !it.pending }?.let { f["after"] = it.id }
        try {
            val full = !synced
            val r = if (full) Account.callSaving("chat", f, roomId) else Account.call("chat", f)
            synced = true
            // a full answer replaces the saved copy (only messages still sending stay)
            if (full) messages.removeAll { !it.pending }
            val gone = (r["deleted"] as? JsonArray)?.mapNotNull { it.prim() }?.toSet() ?: emptySet()
            messages.removeAll { it.id in gone || Disappear.expired(it.expires) }
            (r["edited"] as? JsonArray).objects().forEach { e ->
                val i = messages.indexOfFirst { it.id == e.str("id") }
                if (i >= 0 && messages[i].text != e.str("text")) messages[i] = messages[i].copy(text = e.str("text") ?: messages[i].text, edited = e.str("edited"))
            }
            Reactions.changes(r["reactions"]).forEach { (id, rx) ->
                val i = messages.indexOfFirst { it.id == id }
                if (i >= 0 && messages[i].reactions != rx) messages[i] = messages[i].copy(reactions = rx)
            }
            val have = messages.map { it.id }.toSet()
            val blocked = Account.user.value?.blocked.orEmpty()
            messages.removeAll { it.userId in blocked }
            val new = r["messages"].decodeAs<List<ChatMessage>>().orEmpty().filter { it.id !in have && it.userId !in blocked && !Disappear.expired(it.expires) }
            // what is still on its way stays last
            if (new.isNotEmpty()) messages.addAll(messages.indexOfFirst { it.pending }.takeIf { it >= 0 } ?: messages.size, new)
            r["people"].decodeAs<Map<String, ChatPerson>>()?.let { people.putAll(it) }
            r["room"].decodeAs<ChatRoom>()?.let { serverRoom = it }
            pinned = r["pinned"].decodeAs<ChatMessage>()
            error = null
        } catch (e: ApiError) { error = e.message }
        loading = false
    }

    DisposableEffect(roomId) {
        ChatNotifier.openRoom = roomId
        onDispose { if (ChatNotifier.openRoom == roomId) ChatNotifier.openRoom = null }
    }
    // about every 3 seconds while the room is on screen
    LaunchedEffect(roomId) {
        // the room as it was last time shows at once; the server's answer replaces it a moment later
        if (messages.isEmpty()) Account.saved("chat", roomId)?.let { r ->
            val blocked = Account.user.value?.blocked.orEmpty()
            messages.addAll(r["messages"].decodeAs<List<ChatMessage>>().orEmpty().filter { it.userId !in blocked && !Disappear.expired(it.expires) })
            r["people"].decodeAs<Map<String, ChatPerson>>()?.let { people.putAll(it) }
            if (messages.isNotEmpty()) loading = false
        }
        while (true) { fetch(); delay(3000) }
    }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.size - 1) }

    /** The message shows at once and is replaced by the real one when the server has it. Leaving the room doesn't stop it. */
    fun post(body: String, o: ChatOutgoing? = null) {
        val u = user
        val reply = replyTo?.id
        val gone = disappear
        replyTo = null
        val temp = ChatMessage(
            "local-" + UUID.randomUUID(), roomId, u?.id ?: "", u?.username ?: "", u?.name ?: "", if (admin) "admin" else "user", body, Instant.now().toString(), reply,
            u?.color ?: "#8C1D40", fileName = o?.fileName ?: "", fileType = o?.type ?: "", fileSize = o?.size ?: 0, hasFile = o != null, duration = o?.duration ?: 0,
            pending = true, local = o?.local,
        )
        messages.add(temp)
        BackgroundJobs.scope.launch {
            try {
                val f = mutableMapOf<String, Any?>("room" to roomId, "text" to body, "replyTo" to (reply ?: ""), "expiresIn" to gone)
                if (o != null) {
                    f["file"] = o.load() ?: throw ApiError(tr("Couldn't send this file."))
                    f["fileName"] = o.fileName
                    f["duration"] = o.duration
                }
                val m = Account.call("send", f)["message"].decodeAs<ChatMessage>()
                val i = messages.indexOfFirst { it.id == temp.id }
                if (m != null && i >= 0 && messages.none { it.id == m.id }) messages[i] = m.copy(local = o?.local) else messages.removeAll { it.id == temp.id }
                error = null
            } catch (e: Exception) {
                messages.removeAll { it.id == temp.id }
                error = e.message
                if (body.isNotEmpty() && text.isEmpty()) text = body
            }
        }
    }

    /** Shows at once; the server's answer settles it */
    fun react(m: ChatMessage, emoji: String) {
        val myId = user?.id ?: return
        if (m.pending) return
        val i = messages.indexOfFirst { it.id == m.id }.takeIf { it >= 0 } ?: return
        val before = messages[i].reactions
        messages[i] = messages[i].copy(reactions = Reactions.toggled(before, myId, emoji))
        scope.launch {
            try {
                val rx = Reactions.map(Account.call("react", mapOf("id" to m.id, "emoji" to emoji))["reactions"])
                messages.indexOfFirst { it.id == m.id }.takeIf { it >= 0 }?.let { messages[it] = messages[it].copy(reactions = rx) }
            } catch (e: Exception) {
                messages.indexOfFirst { it.id == m.id }.takeIf { it >= 0 }?.let { messages[it] = messages[it].copy(reactions = before) }
                error = e.message
            }
        }
    }

    fun send() {
        val t = text.trim()
        if (t.isEmpty()) return
        text = ""
        val e = editing
        if (e == null) { post(t); return }
        editing = null
        val i = messages.indexOfFirst { it.id == e.id }
        if (i >= 0) messages[i] = messages[i].copy(text = t, edited = Instant.now().toString())
        BackgroundJobs.scope.launch {
            try { Account.call("editMessage", mapOf("id" to e.id, "text" to t)); error = null }
            catch (x: Exception) {
                val at = messages.indexOfFirst { it.id == e.id }
                if (at >= 0) messages[at] = e
                error = x.message
            }
        }
    }

    fun pin(m: ChatMessage?) {
        scope.launch {
            try { Account.call("adminPin", mapOf("room" to roomId, "id" to (m?.id ?: ""))); pinned = m } catch (e: ApiError) { error = e.message }
        }
    }

    Screen("${room.emoji} ${room.name}", actions = {
        if (admin) IconButton(onClick = { roomSettings = true }) { Icon(Icons.Filled.Tune, tr("Edit room")) }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding()) {
            pinned?.let { p ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().clickable {
                    val i = messages.indexOfFirst { it.id == p.id }
                    if (i >= 0) scope.launch { list.animateScrollToItem(i + 1) }
                }) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PushPin, null, tint = accent, modifier = Modifier.size(18.dp))
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text("Pinned message", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                            Text(p.preview, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                        if (admin) IconButton(onClick = { pin(null) }) { Icon(Icons.Filled.Close, tr("Unpin")) }
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                if (loading && messages.isEmpty()) SkeletonBubbles()
                else if (messages.isEmpty()) EmptyState(Icons.Filled.Person, tr("No messages yet"), if (canPost) tr("Be the first to say something.") else tr("Announcements from the team show up here."))
                LazyColumn(state = list, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    item { Spacer(Modifier.height(8.dp)) }
                    items(messages.size, key = { messages[it].id }) { i ->
                        val m = messages[i]
                        val day = m.instant.atZone(ZoneId.systemDefault()).toLocalDate()
                        val prev = messages.getOrNull(i - 1)
                        val prevDay = prev?.instant?.atZone(ZoneId.systemDefault())?.toLocalDate()
                        if (day != prevDay) ChatDayPill(day)
                        val mine = m.userId == user?.id
                        val grouped = prev != null && prev.userId == m.userId && day == prevDay
                        val next = messages.getOrNull(i + 1)
                        val joinedBelow = next != null && next.userId == m.userId && next.instant.atZone(ZoneId.systemDefault()).toLocalDate() == day
                        val reply = m.replyTo?.let { id -> messages.firstOrNull { it.id == id } }
                        Column(Modifier.animateItem().fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                        Box {
                            Bubble(
                                m, mine, grouped, joinedBelow, reply, people[m.userId], pinned?.id == m.id,
                                Modifier.combinedClickable(onClick = {}, onLongClick = { menuFor = m.id }, onDoubleClick = { react(m, "❤️") }),
                                onAvatar = { nav.navigate("profile/${m.userId}") },
                            )
                            DropdownMenu(expanded = menuFor == m.id, onDismissRequest = { menuFor = null }) {
                                if (!m.pending) ReactionPickerRow(user?.id?.let { m.reactions[it] }) { e -> menuFor = null; react(m, e) }
                                if (canPost) DropdownMenuItem(text = { Text("Reply") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, null) }, onClick = { editing = null; replyTo = m; menuFor = null })
                                if (m.text.isNotEmpty()) DropdownMenuItem(text = { Text("Copy") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) }, onClick = {
                                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Message", m.text))
                                    menuFor = null
                                })
                                if (mine && m.text.isNotEmpty() && !m.pending) DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = {
                                    replyTo = null; editing = m; text = m.text; menuFor = null
                                })
                                if (!mine) DropdownMenuItem(text = { Text("View profile") }, leadingIcon = { Icon(Icons.Filled.Person, null) }, onClick = {
                                    menuFor = null; nav.navigate("profile/${m.userId}")
                                })
                                if (!mine) DropdownMenuItem(text = { Text("Report message") }, leadingIcon = { Icon(Icons.Filled.Flag, null) }, onClick = {
                                    menuFor = null; reporting = ReportTarget("message", m.id, m.preview.take(120))
                                })
                                if (!mine && m.role != "admin") DropdownMenuItem(text = { Text("Block") }, leadingIcon = { Icon(Icons.Filled.Block, null) }, onClick = {
                                    menuFor = null; blocking = BlockTarget(m.userId, m.displayName.ifEmpty { m.username })
                                })
                                if (admin) DropdownMenuItem(
                                    text = { Text(if (pinned?.id == m.id) "Unpin" else "Pin") }, leadingIcon = { Icon(Icons.Filled.PushPin, null) },
                                    onClick = { menuFor = null; pin(if (pinned?.id == m.id) null else m) },
                                )
                                if ((mine || admin) && !m.pending) DropdownMenuItem(text = { Text("Delete for everyone") }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = {
                                    menuFor = null
                                    // gone at once here; everyone else's phone removes it on its next check
                                    val at = messages.indexOfFirst { it.id == m.id }
                                    messages.removeAll { it.id == m.id }
                                    BackgroundJobs.scope.launch {
                                        try { Account.call("deleteMessage", mapOf("id" to m.id)) }
                                        catch (e: Exception) { error = e.message; if (at >= 0) messages.add(minOf(at, messages.size), m) }
                                    }
                                })
                                if (admin && !mine) DropdownMenuItem(text = { Text(tr("Ban @%s").format(m.username)) }, leadingIcon = { Icon(Icons.Filled.Block, null) }, onClick = { banTarget = m; menuFor = null })
                            }
                        }
                        ReactionChips(m.reactions, user?.id, Modifier.padding(start = if (mine) 0.dp else 46.dp, end = if (mine) 10.dp else 0.dp)) { e -> react(m, e) }
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                if (!canPost) Text(
                    when {
                        room.archived == true -> tr("This room is archived.")
                        room.locked == true -> tr("This room is locked. Only admins can post.")
                        else -> tr("Only admins post here. You'll get a notification for each announcement.")
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 8.dp),
                ) else Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    (editing ?: replyTo)?.let { r ->
                        Row(Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(3.dp).height(30.dp).background(accent, RoundedCornerShape(2.dp)))
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(
                                    if (editing != null) tr("Editing your message") else tr("Replying to %s").format(r.displayName.ifEmpty { r.username }),
                                    style = MaterialTheme.typography.labelMedium, color = accent,
                                )
                                Text(r.preview, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { if (editing != null) text = ""; replyTo = null; editing = null }) { Icon(Icons.Filled.Close, tr("Cancel")) }
                        }
                    }
                    ChatInputBar(
                        text, { if (it.length <= 1000) text = it },
                        sendIcon = if (editing != null) Icons.Filled.Check else Icons.AutoMirrored.Filled.Send, editing = editing != null,
                        disappear = disappear, onDisappear = { disappear = it }, sendMedia = { o -> post("", o) }, fail = { error = it }, send = ::send,
                    )
                }
            }
        }
    }

    if (roomSettings) RoomEditor(room) { roomSettings = false; scope.launch { fetch() } }
    banTarget?.let { m ->
        AlertDialog(
            onDismissRequest = { banTarget = null },
            title = { Text(tr("Ban @%s?").format(m.username)) },
            text = { Text("They can't sign in or chat until an admin unbans them in the Admin tab.") },
            confirmButton = {
                TextButton(onClick = {
                    banTarget = null
                    scope.launch {
                        try {
                            Account.call("adminBan", mapOf("userId" to m.userId, "banned" to true, "reason" to "Removed from the chat by an admin"))
                            Toast.makeText(ctx, tr("@%s is banned").format(m.username), Toast.LENGTH_SHORT).show()
                        } catch (e: ApiError) { error = e.message }
                    }
                }) { Text("Ban", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { banTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Bubble(
    m: ChatMessage, mine: Boolean, grouped: Boolean, joinedBelow: Boolean, reply: ChatMessage?, person: ChatPerson?, isPinned: Boolean,
    modifier: Modifier, onAvatar: () -> Unit,
) {
    val admin = m.role == "admin"
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = if (grouped) 1.dp else 6.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!mine) {
            if (joinedBelow) Spacer(Modifier.width(30.dp))
            else Box(Modifier.clip(CircleShape).clickable(onClick = onAvatar)) {
                Avatar(m.displayName.ifEmpty { m.username }, m.color, 30.dp, admin, person?.avatar, person?.online)
            }
            Spacer(Modifier.width(6.dp))
        }
        Column(
            modifier.widthIn(max = 290.dp).chatBubble(mine, grouped, joinedBelow)
                .graphicsLayer { alpha = if (m.pending) 0.72f else 1f }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val ctx = LocalContext.current
            val fg = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            if (!mine && !grouped) Row(
                Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(m.displayName.ifEmpty { m.username }, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = hexColor(m.color), modifier = Modifier.clickable(onClick = onAvatar))
                if (admin) Text(tr("ADMIN"), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                    modifier = Modifier.clip(CircleShape).background(Brand.gold).padding(horizontal = 5.dp, vertical = 1.dp))
                BadgeRow(person?.badges.orEmpty(), compact = true)
            }
            reply?.let { r ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Box(Modifier.width(3.dp).height(32.dp).background(fg.copy(alpha = 0.6f), RoundedCornerShape(2.dp)))
                    Column(Modifier.padding(start = 6.dp)) {
                        Text(r.displayName.ifEmpty { r.username }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg.copy(alpha = 0.85f))
                        Text(r.preview, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = fg.copy(alpha = 0.75f))
                    }
                }
            }
            if (m.hasFile) ChatAttachment(m.id, m.fileType, m.duration, mine, m.local) { MediaFiles.local(ctx, "room", m.id, m.fileName) }
            if (m.text.isNotEmpty()) Text(m.text, color = fg, style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ExpiryTag(m.expires, fg.copy(alpha = 0.7f))
                if (m.pending) Icon(Icons.Filled.Schedule, null, Modifier.size(11.dp), tint = fg.copy(alpha = 0.7f))
                Text(
                    listOfNotNull(
                        if (isPinned) "📌" else null,
                        if (!m.edited.isNullOrEmpty()) tr("edited") else null,
                        m.instant.atZone(ZoneId.systemDefault()).toLocalTime().format(timeFmt),
                    ).joinToString(" · "),
                    fontSize = 10.sp, color = fg.copy(alpha = 0.65f),
                )
            }
        }
    }
}
