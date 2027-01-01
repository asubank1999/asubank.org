package org.unihub.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.util.concurrent.TimeUnit

// Accounts, chat and admin, through the "UniHub Accounts" Apps Script (tools/apps-script/accounts-api.gs).
// The iOS app and the website use the same API, so accounts, chat and admin actions are shared.

class ApiError(message: String, val needCode: Boolean = false) : Exception(message)

object AccountsApi {
    const val URL = "https://script.google.com/macros/s/AKfycbzXDE0Km2mxL_gAJFqspZeaADtugupeLN0YQlkEbXnrCkSTKBfImW_lLCKF8_SMI0i_/exec"

    /** Actions that only read: safe to ask a second time when the first try fails. */
    private val reads = setOf("me", "rooms", "online", "friends", "searchUsers", "chat", "dmThread", "dmList", "comments", "storyViewers", "swapList", "termsStatus", "mediaFile", "dmFile", "feed", "stories", "profile", "user", "events", "people", "posts", "linksList", "deletedFiles", "notifications", "groupsApproved")

    /** POSTs {action, ...fields} as text/plain JSON and returns the reply when ok */
    suspend fun call(action: String, fields: Map<String, Any?> = emptyMap(), token: String? = null): JsonObject = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("action", action)
            if (token != null) put("token", token)
            for ((k, v) in fields) when (v) {
                null -> Unit
                is Boolean -> put(k, v)
                is Number -> put(k, v)
                is Collection<*> -> putJsonArray(k) { v.forEach { add(it.toString()) } }
                is Map<*, *> -> put(k, buildJsonObject { v.forEach { (a, b) -> put(a.toString(), b.toString()) } })
                else -> put(k, v.toString())
            }
        }
        val req = Request.Builder().url(URL)
            .post(body.toString().toRequestBody("text/plain;charset=utf-8".toMediaType()))
            .build()
        // videos and files take longer than the usual calls
        val long = "video" in fields || "file" in fields || action == "dmFile" || action == "mediaFile"
        val read = action in reads && !long
        val http = when {
            long -> Net.http.newBuilder().writeTimeout(5, java.util.concurrent.TimeUnit.MINUTES).readTimeout(5, java.util.concurrent.TimeUnit.MINUTES).build()
            read -> Net.http.newBuilder().readTimeout(25, java.util.concurrent.TimeUnit.SECONDS).build()
            else -> Net.http
        }
        var o: JsonObject? = null
        var reached = false
        // a read that fails (no answer, or a busy server's HTML page) is asked once more
        for (attempt in 0 until if (read) 2 else 1) {
            if (attempt > 0) kotlinx.coroutines.delay(1200)
            val text = try { http.newCall(req).execute().use { it.body?.string() } } catch (e: Exception) { null }
            if (text != null) {
                reached = true
                o = runCatching { json.parseToJsonElement(text) as JsonObject }.getOrNull()
                if (o != null) break
            }
        }
        if (o == null) throw ApiError(if (reached) "The server sent something unexpected. Try again." else "Couldn't reach UniHub. Check your connection and try again.")
        if (o.bool("ok")) return@withContext o
        throw ApiError(o.str("error") ?: "Something went wrong.", o.bool("needCode"))
    }
}

fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull == true
inline fun <reified T> JsonElement?.decodeAs(): T? = this?.let { runCatching { json.decodeFromJsonElement<T>(it) }.getOrNull() }

// MARK: models

/** Status and links from the person's profile page (asubank.org/@username) */
@Serializable
data class ProfileLink(val url: String = "", val title: String = "")

@Serializable
data class ProfilePage(val links: List<ProfileLink> = emptyList(), val mood: String = "") {
    /** Only https links with a real address */
    val goodLinks: List<Pair<String, String>>
        get() = links.mapNotNull { l ->
            val host = runCatching { java.net.URI(l.url).takeIf { it.scheme == "https" }?.host }.getOrNull() ?: return@mapNotNull null
            l.url to l.title.ifEmpty { host }
        }
}

@Serializable
data class AbUser(
    val id: String,
    val username: String,
    val displayName: String = "",
    val role: String = "user",
    val color: String = "#8C1D40",
    val email: String? = null,
    val uniId: String? = null,
    val banned: Boolean? = null,
    val banReason: String? = null,
    val created: String? = null,
    val lastSeen: String? = null,
    val mustReset: Boolean? = null,
    val avatar: String? = null,
    val cover: String? = null,
    val phone: String? = null,
    val showPhone: Boolean? = null,
    /** "male" or "female"; others only get it when the person chose to show it */
    val gender: String? = null,
    val showGender: Boolean? = null,
    val bio: String? = null,
    val major: String? = null,
    val college: String? = null,
    val year: String? = null,
    val interests: String? = null,
    val friendship: String? = null,
    val badges: List<String> = emptyList(),
    val online: Boolean? = null,
    val blocked: List<String> = emptyList(),
    val page: ProfilePage? = null,
) {
    val isAdmin get() = role == "admin"
    val name get() = displayName.ifEmpty { username }
    val initial get() = name.take(1).uppercase()
}

/** Badges an admin can give (same list as BADGES in accounts-api.gs) */
object Badges {
    val all = listOf(
        Triple("founder", "Founder", "👑"), Triple("moderator", "Moderator", "🛡️"), Triple("support", "Support", "🛟"),
        Triple("helper", "Helper", "🤝"), Triple("donor", "Donor", "💛"), Triple("contributor", "Contributor", "📚"),
        Triple("tutor", "Tutor", "🎓"), Triple("verified", "Verified", "✅"), Triple("vip", "VIP", "⭐"), Triple("developer", "Developer", "💻"),
        Triple("team", "UniHub team", "🏦"), Triple("mentor", "Mentor", "🧭"), Triple("ambassador", "Ambassador", "📣"),
        Triple("top_student", "Top student", "🏅"), Triple("class_rep", "Class rep", "🙋"), Triple("translator", "Translator", "🌐"),
        Triple("designer", "Designer", "🎨"), Triple("researcher", "Researcher", "🔬"), Triple("organizer", "Organizer", "🎉"),
        Triple("early_supporter", "Early supporter", "🌱"), Triple("sponsor", "Sponsor", "💎"), Triple("legend", "Legend", "🔥"),
    )
    fun emoji(id: String) = all.firstOrNull { it.first == id }?.third ?: ""
    fun name(id: String) = all.firstOrNull { it.first == id }?.second?.let { tr(it) } ?: id
}

/** The colleges a student can pick on their profile */
val StudyYears = listOf("First year", "Second year", "Third year", "Fourth year", "Fifth year", "Graduate", "Alumni")
val Colleges = listOf("Information Technology", "Engineering", "Pharmacy", "Dentistry", "Nursing", "Allied Medical Sciences", "Business", "Law",
    "Arts & Sciences", "Arts & Design", "Other")

/** What chat screens know about the people in a room */
@Serializable
data class ChatPerson(
    val avatar: String? = null,
    val badges: List<String> = emptyList(),
    val role: String? = null,
    val displayName: String? = null,
    val color: String? = null,
    val online: Boolean? = null,
    val lastSeen: String? = null,
)

@Serializable
data class OnlineUser(
    val id: String,
    val displayName: String = "",
    val avatar: String? = null,
    val color: String? = null,
    val role: String? = null,
    val badges: List<String> = emptyList(),
    val lastSeen: String? = null,
    val online: Boolean = false,
)

@Serializable
data class ChatRoom(
    val id: String,
    val name: String,
    val emoji: String = "💬",
    val about: String = "",
    val adminOnly: Boolean? = null,
    val locked: Boolean? = null,
    val archived: Boolean? = null,
    val pinned: String? = null,
    val order: Int? = null,
)

/** Something the app may notify about (the `events` action) */
@Serializable
data class AbEvent(
    val id: String,
    val type: String = "message",
    val kind: String? = null,
    val room: String? = null,
    val roomName: String? = null,
    val userId: String? = null,
    val displayName: String? = null,
    val text: String = "",
    val created: String = "",
    val url: String? = null,
    val replyToUserId: String? = null,
)

@Serializable
data class ChatMessage(
    val id: String,
    val room: String,
    val userId: String,
    val username: String,
    val displayName: String = "",
    val role: String = "user",
    val text: String,
    val created: String,
    val replyTo: String? = null,
    val color: String = "#8C1D40",
    val edited: String? = null,
    val fileName: String = "",
    val fileType: String = "",
    val fileSize: Long = 0,
    val hasFile: Boolean = false,
    val duration: Int = 0,
    val expires: String? = null,
    val pending: Boolean = false,
    val local: String? = null,
    val reactions: Map<String, String> = emptyMap(),
) {
    val instant: Instant get() = runCatching { Instant.parse(created) }.getOrDefault(Instant.now())
    val preview: String get() = text.ifEmpty {
        when (fileType) { "voice" -> "🎤 " + tr("Voice message"); "video" -> "🎬 " + tr("Video"); "photo" -> "📷 " + tr("Photo"); else -> "" }
    }
}

@Serializable
data class ChatLatest(
    val id: String,
    val room: String,
    val roomName: String? = null,
    val displayName: String = "",
    val username: String = "",
    val userId: String = "",
    val text: String = "",
    val created: String = "",
    val announcement: Boolean? = null,
)

fun hexColor(s: String?): androidx.compose.ui.graphics.Color =
    runCatching { androidx.compose.ui.graphics.Color(0xFF000000 or s!!.removePrefix("#").toLong(16)) }.getOrDefault(Brand.accent)

// MARK: session

/** The signed-in account (token and profile kept in private app storage, so the app opens signed in offline) */
object Account {
    val user = MutableStateFlow<AbUser?>(null)
    val rooms = MutableStateFlow(defaultRooms)
    val signInShown = MutableStateFlow(false)
    var token: String? = null
        private set

    val signedIn get() = user.value != null && token != null
    val isAdmin get() = user.value?.isAdmin == true

    private val defaultRooms get() = listOf(
        ChatRoom("general", "General", "💬", "Say hi, ask anything about ASU"),
        ChatRoom("help", "Study help", "🆘", "Stuck on something? Ask other students"),
        ChatRoom("materials", "Materials", "📚", "Ask for or share study files"),
        ChatRoom("announcements", "Announcements", "📣", "News from the UniHub team", adminOnly = true),
    )

    fun init() {
        token = Saved.prefs.getString("account.token", null)
        user.value = if (token == null) null else Saved.prefs.getString("account.user", null)?.let { runCatching { json.decodeFromString<AbUser>(it) }.getOrNull() }
    }

    suspend fun call(action: String, fields: Map<String, Any?> = emptyMap()): JsonObject = try {
        AccountsApi.call(action, fields, token)
    } catch (e: ApiError) {
        val m = e.message ?: ""
        if ("sign in again" in m || "banned" in m || "no longer exists" in m) signOutLocally()
        throw e
    }

    private fun replyName(action: String, tag: String) = "${user.value?.id ?: "guest"}-$action-$tag".replace(Regex("[^\\w-]"), "_") + ".json"

    /** The answer saved the last time, if any */
    fun saved(action: String, tag: String = ""): JsonObject? = ReplyCache.read(replyName(action, tag))

    /** A normal call that also saves its answer */
    suspend fun callSaving(action: String, fields: Map<String, Any?> = emptyMap(), tag: String = ""): JsonObject {
        val name = replyName(action, tag)
        return call(action, fields).also { ReplyCache.write(name, it) }
    }

    private fun adopt(r: JsonObject) {
        r.str("token")?.let { token = it; Saved.prefs.edit().putString("account.token", it).apply() }
        r["user"].decodeAs<AbUser>()?.let { u ->
            user.value = u
            Saved.prefs.edit().putString("account.user", json.encodeToString(u)).apply()
        }
        r["rooms"].decodeAs<List<ChatRoom>>()?.takeIf { it.isNotEmpty() }?.let { rooms.value = it }
    }

    private fun device() = runCatching { Settings.Secure.getString(Disk.ctx.contentResolver, Settings.Secure.ANDROID_ID) }.getOrNull() ?: ""

    suspend fun signIn(login: String, password: String) {
        adopt(AccountsApi.call("login", mapOf("login" to login.trim(), "password" to password, "platform" to "android")))
        refresh()
        ChatNotifier.start(Disk.ctx)
    }

    /** The thank-you after signing up during the early supporter period */
    val earlyThanks = MutableStateFlow(false)

    suspend fun register(username: String, password: String, displayName: String, email: String, uniId: String, code: String, gender: String, showGender: Boolean) {
        val reply = AccountsApi.call("register", mapOf(
            "username" to username.trim(), "password" to password, "displayName" to displayName.trim(),
            "email" to email.trim(), "uniId" to uniId.trim(), "code" to code.trim(), "platform" to "android", "device" to device(),
            "gender" to gender, "showGender" to showGender,
        ).filterNot { it.key == "gender" && gender.isEmpty() })
        adopt(reply)
        if ((reply["earlySupporter"] as? JsonPrimitive)?.booleanOrNull == true) earlyThanks.value = true
        refresh()
        ChatNotifier.start(Disk.ctx)
    }

    /** Emails the admin code (only for the owner's username, email or university ID) */
    suspend fun sendAdminCode(username: String, email: String, uniId: String): String =
        AccountsApi.call("adminCode", mapOf("username" to username.trim(), "email" to email.trim(), "uniId" to uniId.trim())).str("sentTo") ?: "the owner's email"

    suspend fun refresh() {
        if (token == null) return
        runCatching { adopt(call("me")) }
    }

    suspend fun updateProfile(displayName: String, email: String, uniId: String, phone: String, showPhone: Boolean, bio: String, major: String, college: String, year: String, interests: String, gender: String, showGender: Boolean) =
        adopt(call("updateProfile", mapOf("displayName" to displayName, "email" to email, "uniId" to uniId,
            "phone" to phone, "showPhone" to showPhone, "bio" to bio.take(160), "major" to major.take(60), "college" to college, "year" to year, "interests" to interests.take(160),
            "gender" to gender, "showGender" to showGender).filterNot { it.key == "gender" && gender.isEmpty() }))

    /** For accounts made before sex was asked at sign-up */
    suspend fun setGender(gender: String, show: Boolean) = adopt(call("updateProfile", mapOf("gender" to gender, "showGender" to show)))

    /** Uploads a profile photo (a 256 px JPEG, base64), or removes it with null */
    suspend fun setCover(jpegBase64: String?) = adopt(
        if (jpegBase64 == null) call("setCover", mapOf("remove" to true))
        else call("setCover", mapOf("data" to jpegBase64))
    )

    suspend fun setAvatar(jpegBase64: String?) = adopt(
        if (jpegBase64 == null) call("setAvatar", mapOf("remove" to true))
        else call("setAvatar", mapOf("data" to jpegBase64, "type" to "image/jpeg"))
    )

    /** Reloads the room list (after an admin changed it) */
    suspend fun reloadRooms() { runCatching { setRooms(call("rooms")["rooms"]) } }

    fun setRooms(e: JsonElement?) { e.decodeAs<List<ChatRoom>>()?.takeIf { it.isNotEmpty() }?.let { rooms.value = it } }

    suspend fun changePassword(old: String, new: String) { call("changePassword", mapOf("old" to old, "password" to new)); refresh() }

    /** Forgot password, step 1: emails a 6-digit code. Returns where it went, and whether the account has no email */
    suspend fun sendResetCode(login: String): Pair<String, Boolean> {
        val r = AccountsApi.call("resetCode", mapOf("login" to login.trim()))
        return (r.str("sentTo") ?: "") to r.bool("noEmail")
    }

    /** Forgot password, step 2: sets the new password, signs out everywhere else and signs in here */
    suspend fun resetPassword(login: String, code: String, password: String) {
        adopt(AccountsApi.call("resetPassword", mapOf("login" to login.trim(), "code" to code.trim(), "password" to password, "platform" to "android")))
        refresh()
        ChatNotifier.start(Disk.ctx)
    }

    suspend fun deleteAccount(password: String) { call("deleteAccount", mapOf("password" to password)); signOutLocally() }

    suspend fun signOut() { runCatching { AccountsApi.call("logout", token = token) }; signOutLocally() }

    fun signOutLocally() {
        runCatching { DmFiles.folder(Disk.ctx).deleteRecursively() }
        token = null
        user.value = null
        Saved.prefs.edit().remove("account.token").remove("account.user").apply()
        ReplyCache.clear()
        Notices.reset()
        ChatNotifier.stop(Disk.ctx)
    }
}

// MARK: notifications

/**
 * Notifications for new messages, replies, announcements and uploads, from the server's event feed. The app checks
 * every 25 seconds while it's open and right when it opens, and WorkManager checks about every 15 minutes in the
 * background (there is no server push for a sideloaded APK). Each kind can be turned off, and rooms can be muted.
 */
object ChatNotifier {
    private const val CHANNEL = "chat"
    private const val CHANNEL_ANN = "announcements"
    private const val CHANNEL_REPLY = "replies"
    private const val CHANNEL_UP = "uploads"
    private const val CHANNEL_SOCIAL = "social"
    private const val WORK = "chat-check"

    val messages = MutableStateFlow(true)
    val replies = MutableStateFlow(true)
    val announcements = MutableStateFlow(true)
    val uploads = MutableStateFlow(true)
    val social = MutableStateFlow(true)
    /** New friend requests and pokes since the Friends tab was last open */
    val socialUnread = MutableStateFlow(0)
    /** A tab to open from a tapped notification */
    val pendingTab = MutableStateFlow<String?>(null)
    val muted = MutableStateFlow<Set<String>>(emptySet())
    /** The room on screen, which never notifies */
    @Volatile var openRoom: String? = null
    @Volatile var openDM: String? = null
    /** Room to open from a tapped notification */
    val pendingRoom = MutableStateFlow<String?>(null)

    fun init(ctx: Context) {
        val p = Saved.prefs
        // 1.5 had one setting: 0 every message, 1 announcements only, 2 off
        val old = p.getInt("notify.mode", 0)
        messages.value = p.getBoolean("notify.messages", old == 0)
        replies.value = p.getBoolean("notify.replies", old != 2)
        announcements.value = p.getBoolean("notify.announcements", old != 2)
        uploads.value = p.getBoolean("notify.uploads", old != 2)
        social.value = p.getBoolean("notify.social", true)
        muted.value = p.getStringSet("notify.muted", emptySet())?.toSet() ?: emptySet()
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Chat messages"), NotificationManager.IMPORTANCE_DEFAULT).apply { description = tr("New messages in the student chat") })
            nm.createNotificationChannel(NotificationChannel(CHANNEL_REPLY, tr("Replies to me"), NotificationManager.IMPORTANCE_HIGH).apply { description = tr("When someone replies to your message") })
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ANN, tr("Announcements"), NotificationManager.IMPORTANCE_HIGH).apply { description = tr("News from the UniHub team") })
            nm.createNotificationChannel(NotificationChannel(CHANNEL_UP, tr("New uploaded files"), NotificationManager.IMPORTANCE_DEFAULT).apply { description = tr("When a new file is uploaded to UniHub") })
        }
    }

    fun set(key: String, v: Boolean) {
        when (key) {
            "messages" -> messages.value = v
            "replies" -> replies.value = v
            "announcements" -> announcements.value = v
            "uploads" -> uploads.value = v
            "social" -> social.value = v
        }
        Saved.prefs.edit().putBoolean("notify.$key", v).apply()
    }

    fun setMuted(room: String, mute: Boolean) {
        muted.value = if (mute) muted.value + room else muted.value - room
        Saved.prefs.edit().putStringSet("notify.muted", muted.value).apply()
    }

    fun start(ctx: Context) {
        if (!Account.signedIn) return
        val req = PeriodicWorkRequestBuilder<ChatWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        // UPDATE so phones that had the 1.5 worker get this one
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun stop(ctx: Context) { runCatching { WorkManager.getInstance(ctx).cancelUniqueWork(WORK) } }

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private val lock = kotlinx.coroutines.sync.Mutex()

    suspend fun check(ctx: Context) = lock.withLock {
        val token = Account.token ?: return@withLock
        val seen = Saved.prefs.getString("notify.lastSeen", null)
        val r = runCatching { AccountsApi.call("events", mapOf("since" to (seen ?: ""), "social" to true, "social2" to true, "social3" to true), token = token) }.getOrNull() ?: return@withLock
        val events = r["events"].decodeAs<List<AbEvent>>() ?: emptyList()
        val newest = events.maxOfOrNull { it.created } ?: ""
        // first check after install: remember, don't notify
        if (seen == null) { Saved.prefs.edit().putString("notify.lastSeen", maxOf(newest, r.str("now") ?: "")).apply(); return@withLock }
        if (newest > seen) Saved.prefs.edit().putString("notify.lastSeen", newest).apply()
        events.filter { it.created > seen }.forEach { deliver(ctx, it) }
        if (events.any { it.created > seen && it.type != "message" }) Notices.load()
    }

    /** Whether the user wants a notification for this event */
    fun wants(e: AbEvent): Boolean {
        val me = Account.user.value?.id
        if (e.userId != null && e.userId == me) return false
        if (e.userId != null && e.userId in Account.user.value?.blocked.orEmpty()) return false
        return when (e.type) {
            "upload" -> uploads.value
            "announcement" -> announcements.value
            "friend_request", "friend_accept", "poke", "post_comment" -> social.value
            "group_request", "group_approved", "group_rejected" -> true
            "dm" -> e.userId != openDM
            else -> when {
                e.room == openRoom -> false
                replies.value && me != null && e.replyToUserId == me -> true
                else -> messages.value && e.room !in muted.value
            }
        }
    }

    private fun deliver(ctx: Context, e: AbEvent) {
        if (!wants(e) || !canNotify(ctx)) return
        val me = Account.user.value?.id
        val reply = e.type == "message" && me != null && e.replyToUserId == me
        val who = e.displayName ?: ""
        val intent = Intent(ctx, AppActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val isDm = e.type == "dm"
        val isPrivate = e.type.startsWith("friend_") || e.type.startsWith("group_") || e.type == "poke" || e.type == "post_comment" || isDm
        if (isPrivate && !e.type.startsWith("group_") && !isDm) socialUnread.value += 1
        when {
            isDm -> intent.putExtra("openRoom", "__dm")
            e.type == "upload" -> intent.putExtra("openPath", "/guides/latest")
            e.type == "group_request" -> intent.putExtra("openTab", Routes.ADMIN)
            e.type.startsWith("group_") -> Unit
            isPrivate -> intent.putExtra("openTab", Routes.FRIENDS)
            else -> intent.putExtra("openRoom", e.room)
        }
        val tap = PendingIntent.getActivity(ctx, e.id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val base = when { isPrivate -> CHANNEL_SOCIAL; e.type == "upload" -> CHANNEL_UP; e.type == "announcement" -> CHANNEL_ANN; reply -> CHANNEL_REPLY; else -> CHANNEL }
        val channelName = when (base) { CHANNEL_SOCIAL -> tr("Friends and pokes"); CHANNEL_UP -> tr("New uploaded files"); CHANNEL_ANN -> tr("Announcements"); CHANNEL_REPLY -> tr("Replies to me"); else -> tr("Chat messages") }
        val channel = NotifySounds.channel(ctx, base, channelName, if (isPrivate || reply || e.type == "announcement") NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT, NotifySounds.MESSAGES)
        val title = when {
            e.type == "upload" -> tr("📄 New upload on UniHub")
            e.type == "announcement" -> "📣 $who"
            e.type == "friend_request" -> tr("New friend request")
            e.type == "friend_accept" -> tr("You have a new friend")
            e.type == "poke" -> "👉 $who"
            e.type == "post_comment" -> trf("%s commented on your post", who)
            isDm -> who
            e.type == "group_request" -> tr("New group request")
            e.type == "group_approved" -> tr("Your group was accepted")
            e.type == "group_rejected" -> tr("Your group wasn't accepted")
            reply -> tr("%s replied to you").format(who)
            else -> tr("New message from %s").format(who)
        }
        val text = when (e.type) {
            "friend_request" -> trf("%s wants to be your friend", who)
            "friend_accept" -> trf("%s accepted your friend request", who)
            "poke" -> Social.pokeText(e.kind ?: "poke", who, e.text)
            "group_request" -> trf("%s asked to add: %s", who, e.text)
            "dm" -> StoryNote.preview(e.text, false, who, null)
            else -> e.text
        }
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF8C1D40.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(if (e.type == "upload") null else e.roomName)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setGroup(e.room ?: e.type)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(e.id.hashCode(), n) }
        // the server's list has the social ones; keep chat and private messages on the phone
        if (isDm || !(isPrivate || e.type == "upload" || e.type == "announcement")) {
            val line = if (e.type == "upload" || e.roomName.isNullOrEmpty()) text else "${e.roomName}: $text"
            runCatching { LocalNotices.add(e.id, if (isDm) "dm" else "chat", title, line, e.room) }
        }
    }
}

class ChatWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Disk.ctx = applicationContext
        Saved.init(applicationContext)
        Lang.init(applicationContext)
        if (Account.token == null) Account.init()
        ChatNotifier.init(applicationContext)
        ChatNotifier.check(applicationContext)
        return Result.success()
    }
}

/** Removes a file from UniHub for everyone and moves it to the Drive trash (admins) */
suspend fun adminDeleteUpload(url: String) {
    val id = AB.driveId(url) ?: throw ApiError("This isn't a Google Drive file.")
    val r = Account.call("adminDeleteUpload", mapOf("fileId" to id))
    RemovedFiles.add((r["ids"] as? JsonArray)?.mapNotNull { it.prim() }.orEmpty() + id)
    MyUploads.remove(url)
}

/**
 * The last answer to the slower calls, kept on this phone so Friends and the admin screens open at once and update
 * when the new answer arrives. Removed on sign out.
 */
object ReplyCache {
    private val dir get() = java.io.File(Disk.ctx.cacheDir, "replies")
    /** Answers already read or written in this run: no file read and no parsing the second time */
    private val memory = java.util.concurrent.ConcurrentHashMap<String, JsonObject>()
    private val disk = java.util.concurrent.Executors.newSingleThreadExecutor()
    fun read(name: String): JsonObject? {
        memory[name]?.let { return it }
        val r = runCatching {
            java.io.File(dir, name).takeIf { it.exists() }?.readText()?.let { json.parseToJsonElement(it) as? JsonObject }
        }.getOrNull() ?: return null
        memory[name] = r
        return r
    }
    fun write(name: String, r: JsonObject) {
        memory[name] = r
        // turning it into a file is the slow part: one write at a time, off the screen's thread
        disk.execute { runCatching { dir.mkdirs(); java.io.File(dir, name).writeText(r.toString()) } }
    }
    fun clear() {
        memory.clear()
        disk.execute { runCatching { dir.deleteRecursively() } }
    }
}

fun JsonArray?.objects(): List<JsonObject> = this?.mapNotNull { it as? JsonObject } ?: emptyList()
fun JsonElement?.prim(): String? = runCatching { this?.jsonPrimitive?.contentOrNull }.getOrNull()
