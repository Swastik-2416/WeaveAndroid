package com.c3team21.weave

import android.app.Application
import androidx.core.content.edit
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.time.LocalDate

fun JSONArray.rows() = List(length()) { getJSONObject(it) }
fun JSONObject.field(key: String) = if (isNull(key)) "" else optString(key)
val JSONObject.id get() = field("id")
data class Story(val book:String,val title:String,val subtitle:String,val body:String,val image:String?,
    val id:String,val collection:String,val chapter:Int,val cover:String?,val region:String,val language:String)

private class InvalidRefresh : IllegalStateException("Your session expired. Please sign in again.")

private class Backend {
    private val host = BuildConfig.SUPABASE_HOST
    private val key = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    var token = ""

    suspend fun request(path:String, method:String="GET", body:JSONObject?=null, jpeg:ByteArray?=null,merge:Boolean=false,
                        media:java.io.InputStream?=null,mime:String="image/jpeg",upsert:Boolean=false,returnRows:Boolean=false) = withContext(Dispatchers.IO) {
        check(host.isNotBlank() && key.isNotBlank()) { "Set the Supabase staging configuration in local.properties." }
        val conn = URL("https://$host/$path").openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = method
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.setRequestProperty("apikey",key)
            if(upsert) conn.setRequestProperty("x-upsert","true")
            if(returnRows) conn.setRequestProperty("Prefer","return=representation")
            if(merge) conn.setRequestProperty("Prefer","resolution=merge-duplicates")
            if (token.isNotEmpty()) conn.setRequestProperty("Authorization","Bearer $token")
            if(media!=null) {
                conn.setRequestProperty("Content-Type",mime)
                conn.setChunkedStreamingMode(65536)
                conn.doOutput=true
                conn.outputStream.use { media.copyTo(it) }
            }
            jpeg?.let {
                conn.setRequestProperty("Content-Type","image/jpeg")
                conn.setFixedLengthStreamingMode(it.size)
                conn.doOutput=true
                conn.outputStream.use { out -> out.write(it) }
            }
            body?.let {
                conn.setRequestProperty("Content-Type","application/json")
                conn.doOutput = true
                conn.outputStream.use { stream -> stream.write(it.toString().toByteArray()) }
            }
            val code = conn.responseCode
            if(path=="auth/v1/token?grant_type=refresh_token" && code in listOf(400,401,403)) throw InvalidRefresh()
            check(code in 200..299) {
                when {
                    path=="auth/v1/user" -> "Couldn’t update your password. Choose another password or sign in again."
                    path=="functions/v1/delete-account" && code==403 -> "Verify your password again before deleting."
                    path.startsWith("auth/") -> "Sign-in failed. Check your email and password."
                    path.endsWith("/join_pod") -> when(runCatching {
                        JSONObject(conn.errorStream.bufferedReader().use {it.readText()}).field("code")
                    }.getOrNull()) {
                        "P0020","P0021" -> "This Pod has dissolved."
                        "P0022" -> "Join the community first."
                        "P0023" -> "This Pod is full."
                        else -> "Couldn’t join the Pod. Please retry."
                    }
                    code == 401 -> "Session expired. Please sign out and sign in again."
                    else -> "Request failed ($code). Please try again."
                }
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }

    suspend fun list(query:String) = JSONArray(request("rest/v1/$query")).rows()
}

class WeaveModel(app:Application): AndroidViewModel(app) {
    val navigator=Navigator()
    private val api = Backend()
    val discussions = mutableStateMapOf<String,List<JSONObject>>()
    var blockedAuthors by mutableStateOf(emptySet<String>())
        private set
    private var reportedIds = emptySet<String>()
    fun loadDiscussion(post:String) = execute { readComments(post) }
    private suspend fun readComments(post:String) {
        val rows=api.list("comments?post_id=eq.$post&order=created_at.asc,id.asc")
        discussions[post]=rows.filterNot {
            it.optBoolean("is_deleted") || it.field("user_id") in blockedAuthors || it.id in reportedIds
        }
    }
    fun comment(post:String, parent:String?, text:String, done:(String)->Unit) = execute {
        check(user.isNotEmpty()) { "Sign in to comment." }
        check(parent==null || discussions[post].orEmpty().any { it.id==parent }) { "This comment is no longer available." }
        val body=text.trim()
        require(body.isNotBlank() && body.codePointCount(0,body.length)<=2000)
        val id=java.util.UUID.randomUUID().toString()
        val values=JSONObject().put("id",id).put("user_id",user).put("post_id",post).put("body",body)
        if(parent!=null) values.put("parent_comment_id",parent)
        api.request("rest/v1/comments","POST",values)
        // The insert succeeded. A failed refresh must never send the same reply twice.
        discussions[post]=discussions[post].orEmpty()+values.put("created_at",java.time.Instant.now().toString())
        done(id)
        readComments(post)
        refresh()
    }
    fun report(type:String,id:String,reason:String) = execute {
        check(user.isNotBlank())
        api.request("rest/v1/content_reports","POST",JSONObject(mapOf(
            "reporter_id" to user,"target_type" to type,"target_id" to id,"reason" to reason)))
        reportedIds=reportedIds+id
        discussions.keys.toList().forEach { key -> discussions[key]=discussions[key].orEmpty().filterNot { it.id==id } }
        if(type=="post" && navigator.stack.last().row?.id==id) navigator.back()
        refresh()
    }
    private fun draftKey(group:String?)="draft-$user"+(group?.let { "-$it" } ?: "")
    fun draft(group:String?) = prefs.getString(draftKey(group),"").orEmpty()
    fun draftMedia(group:String?) = JSONArray(prefs.getString(draftKey(group)+"-images","[]")).let { a ->
        List(a.length()) { a.getString(it) }
    }
    fun saveDraft(group:String?,text:String,images:List<String>) {
        prefs.edit().putString(draftKey(group),text)
            .putString(draftKey(group)+"-images",JSONArray(images).toString()).apply()
    }
    private var pinned:String?=null
    fun publish(body:String,images:List<String>,group:String?,eventId:String?,draftId:String?,done:()->Unit) = execute {
        check(user.isNotEmpty() && (body.isNotBlank() || images.isNotEmpty()))
        require(images.size<=10 && body.codePointCount(0,body.length)<=5000)
        val id=java.util.UUID.randomUUID().toString()
        val tags=Regex("#([\\p{L}\\p{M}\\p{N}_]+)").findAll(body).map { it.groupValues[1] }.distinct().take(10).toList()
        val post=JSONObject().put("id",id).put("content",body.trim()).put("user_id",user)
            .put("post_type",if(images.isEmpty()) "text" else "image")
        if(eventId!=null) post.put("shared_event_id",eventId)
        if(group!=null) post.put("community_id",group).put("community_post_type","post")
        if(tags.isNotEmpty()) post.put("tags",JSONArray(tags))
        val uploaded=mutableListOf<String>()
        try {
            for((index,uri) in images.withIndex()) {
                val path="post-media/post_images/${id}_$index.jpg"
                val bytes=preparePhoto(getApplication(),uri)
                api.request("storage/v1/object/$path","POST",jpeg=bytes)
                uploaded.add(path)
            }
            if(uploaded.isNotEmpty()) post.put("media_name",JSONArray(uploaded.map {
                "https://${BuildConfig.SUPABASE_HOST}/storage/v1/object/public/$it"
            }))
            api.request("rest/v1/posts","POST",post)
        } catch(e:Exception) {
            uploaded.forEach { path -> runCatching { api.request("storage/v1/object/$path","DELETE") } }
            throw e
        }
        saveDraft(draftId,"",emptyList())
        if(group==null) { pinned=id; justPosted=id }
        done()
        refresh()
    }
    private val prefs = app.getSharedPreferences("library",0)
    var language by mutableStateOf(prefs.getString("interfaceLanguage","en") ?: "en")
        private set
    fun selectLanguage(code:String) {
        require(code in languages)
        language=code
        prefs.edit { putString("interfaceLanguage",code) }
    }
    var saved by mutableStateOf(prefs.getStringSet("saved",emptySet()).orEmpty().toSet())
    var read by mutableStateOf(prefs.getStringSet("read",emptySet()).orEmpty().toSet())
    var fontSize by mutableIntStateOf(prefs.getInt("size",19))
    private val art=app.assets.list("images").orEmpty().toSet()
    private fun illustration(value:String):String? {
        val file=android.net.Uri.decode(value.substringAfterLast('/')).removeSuffix(".jpg")+".jpg"
        return if(file in art) "file:///android_asset/images/$file" else value.takeIf {it.startsWith("https://")}
    }
    private val bundled=app.assets.open("library.json").bufferedReader().use { stream ->
        JSONObject(stream.readText()).getJSONArray("collections").rows().flatMap { book ->
            book.getJSONArray("stories").rows().map {
                Story(book.field("collectionName"),it.field("title"),it.field("subtitle"),it.field("story"),
                    illustration(it.field("image")),it.id,book.id,it.getInt("chapter"),
                    illustration(book.field("coverImage")),book.field("region"),book.field("language"))
            }
        }
    }
    var stories by mutableStateOf(bundled)
        private set
    var libraryLoading by mutableStateOf(false)
    var libraryOffline by mutableStateOf(false)
    fun refreshLibrary() {
        if(libraryLoading) return
        libraryLoading=true
        viewModelScope.launch {
            try {
                val books=api.list("story_collections?order=sort_order,id")
                val rows=mutableListOf<JSONObject>()
                do {
                    val page=api.list("cultural_stories?order=sort_order,id&limit=250&offset=${rows.size}")
                    rows.addAll(page)
                } while(page.size==250)
                val grouped=rows.groupBy { it.field("collection_id") }
                val fresh=books.flatMap { book ->
                    grouped[book.id].orEmpty().map { row ->
                        Story(book.field("collection_name"),row.field("title"),row.field("subtitle"),row.field("story"),
                            illustration(row.field("image_url")),row.id,book.id,row.getInt("chapter"),
                            illustration(book.field("image_url")),book.field("region"),book.field("language"))
                    }
                }
                check(fresh.isNotEmpty())
                stories=fresh
                libraryOffline=false
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { libraryOffline=true }
            finally { libraryLoading=false }
        }
    }
    private val positions=mutableStateMapOf<String,Float>()
    private fun progressKey(story:Story)="progress:$user:${story.id}"
    fun progress(story:Story)=positions[progressKey(story)] ?: prefs.getFloat(progressKey(story),0f)
    fun lastRead(story:Story)=prefs.getLong(progressKey(story)+":time",0)
    private fun cachePage(key:String,value:Float,time:Long) {
        positions[key]=value
        prefs.edit().putFloat(key,value).putLong("$key:time",time).apply()
    }
    private val sync= kotlinx.coroutines.sync.Mutex()
    fun recordPage(story:Story,value:Float) {
        val now=java.time.Instant.now()
        val owner=user
        val key=progressKey(story)
        cachePage(key,value,now.toEpochMilli())
        if(value>=.98f) markRead(story)
        if(owner.isBlank()) return
        viewModelScope.launch {
            sync.lock()
            try {
                if(user!=owner || positions[key]!=value) return@launch
                val row=JSONObject().put("user_id",owner).put("story_id",story.id).put("collection_id",story.collection)
                    .put("progress",value.toDouble()).put("completed",value>=.98f).put("last_read_at",now.toString())
                api.request("rest/v1/story_reads?on_conflict=user_id,story_id","POST",row,merge=true)
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { /* Local progress remains available offline. */ }
            finally {sync.unlock()}
        }
    }
    val today get() = stories[LocalDate.now().dayOfYear % stories.size]
    fun save(story:Story) {
        saved = if(story.title in saved) saved-story.title else saved+story.title
        prefs.edit().putStringSet("saved",saved).apply()
    }
    fun markRead(story:Story) {
        read = read+story.title
        prefs.edit().putStringSet("read",read).apply()
    }
    fun resize(delta:Int) {
        fontSize = (fontSize+delta).coerceIn(15,29)
        prefs.edit().putInt("size",fontSize).apply()
    }

    var user by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
    var error by mutableStateOf("")
    var data by mutableStateOf<Map<String,List<JSONObject>>>(emptyMap())
        private set
    operator fun get(key:String) = data[key].orEmpty()
    fun name(id:String) = this["people"].find { it.id==id }?.field("name").orEmpty().ifBlank { "Weave member" }
    fun has(table:String,key:String,id:String) = this[table].any { it.field(key)==id }

    private fun execute(action:suspend ()->Unit) {
        if(busy) return
        busy=true
        error=""
        viewModelScope.launch {
            try { action() }
            catch(e:CancellationException) { throw e }
            catch(e:IllegalStateException) { error=e.message.orEmpty() }
            catch(e:Exception) { error="Couldn’t connect to Weave. Check your connection and retry." }
            finally { busy=false }
        }
    }

    fun login(email:String,password:String) = execute {
        val result = JSONObject(api.request("auth/v1/token?grant_type=password","POST",
            JSONObject().put("email",email.trim()).put("password",password)))
        discussions.clear()
        saveSession(result,email.trim())
        api.token=result.getString("access_token")
        if(navigator.stack.last().title=="Sign in") {
            navigator.back()
            resumeCreation?.let { navigator.open(it) }
        } else if(navigator.stack.last().title !in listOf("Profile","Chats")) navigator.tab("Home")
        resumeCreation=null
        user=result.getJSONObject("user").getString("id")
        val owner=user
        viewModelScope.launch {
            val rows=runCatching {api.list("story_reads?user_id=eq.$owner")}.getOrNull() ?: return@launch
            if(owner==user) rows.forEach {row ->
                val key="progress:$owner:"+row.field("story_id")
                val time=row.field("last_read_at").instant()?.toEpochMilli() ?: 0
                if(time>prefs.getLong("$key:time",0)) cachePage(key,row.optDouble("progress",0.0).toFloat().coerceIn(0f,1f),time)
            }
        }
        refresh()
    }
    var accountNotice by mutableStateOf("")
    private var loginEmail=""
    private val sessionStore=SessionStore(app)
    private fun saveSession(session:JSONObject,email:String) {
        sessionStore.save(session.getString("refresh_token"),email)
        loginEmail=email
    }

    private suspend fun restoreSession() {
        val stored=try { sessionStore.read() } catch(e:Exception) {
            sessionStore.clear()
            error("Please sign in again to restore your account.")
        }
        val session=try {
            JSONObject(api.request("auth/v1/token?grant_type=refresh_token","POST",JSONObject().put("refresh_token",stored.getString("refresh"))))
        } catch(e:InvalidRefresh) {
            sessionStore.clear()
            throw e
        }
        saveSession(session,session.getJSONObject("user").field("email").ifBlank { stored.getString("email") })
        api.token=session.getString("access_token")
        user=session.getJSONObject("user").id
    }
    private var verifiedPage:Page?=null

    internal suspend fun usernameHistory()=api.list("users?id=eq.$user&select=username_change_dates")
        .single().strings("username_change_dates")

    internal suspend fun availableUsername(value:String):Boolean {
        require(validHandle(value))
        val pattern=value.replace("_","%5C_")
        return api.list("public_profiles?select=id&username=ilike.$pattern&id=neq.$user&limit=1").isEmpty()
    }

    internal fun changeUsername(page:Page,value:String)=execute {
        val history=usernameHistory()
        val now=java.time.Instant.now()
        check(handleChangesLeft(history,now)>0) { "You’ve used both changes in the past 30 days." }
        check(availableUsername(value)) { "Username is already taken." }
        val old=this["viewer"].single().field("username")
        check(!value.equals(old,true))
        val patch=JSONObject().put("username",value).put("username_change_dates",JSONArray(history+now.toString()))
        val reply=api.request("rest/v1/users?id=eq.$user&username=eq.${android.net.Uri.encode(old)}&select=id","PATCH",patch,returnRows=true)
        check(JSONArray(reply).rows().singleOrNull()?.id==user) { "Username changed elsewhere. Reload your profile." }
        if(navigator.stack.last()===page) navigator.back()
        refresh()
    }

    private suspend fun verifyPassword(password:String) {
        check(user.isNotBlank() && loginEmail.isNotBlank()) { "Sign in again to continue." }
        val session=JSONObject(api.request("auth/v1/token?grant_type=password","POST",
            JSONObject().put("email",loginEmail).put("password",password)))
        check(session.getJSONObject("user").id==user) { "Please sign in again." }
        saveSession(session,loginEmail)
        api.token=session.getString("access_token")
    }

    internal fun changePassword(page:Page,current:String,next:String,repeat:String)=execute {
        check(passwordRules(current,next,repeat).all { it })
        verifyPassword(current)
        api.request("auth/v1/user","PUT",JSONObject().put("password",next))
        if(navigator.stack.last()===page) navigator.back()
        accountNotice="Password updated."
    }

    internal fun verifyDeletion(page:Page,password:String,done:()->Unit)=execute {
        verifiedPage=null
        verifyPassword(password)
        if(navigator.stack.last()===page) {
            verifiedPage=page
            done()
        }
    }

    internal fun deleteAccount(page:Page)=execute {
        check(verifiedPage===page && navigator.stack.last()===page && user.isNotEmpty()) { "Verify your password again." }
        verifiedPage=null
        val status=JSONObject(api.request("functions/v1/delete-account","POST",JSONObject())).field("status")
        check(status in listOf("completed","pending")) { "Deletion status unknown. Please contact support." }
        prefs.edit {
            prefs.all.keys.filter { it=="draft-$user" || it.startsWith("draft-$user-") || it.startsWith("progress:$user:") ||
                it=="culture:$user" }.forEach { remove(it) }
        }
        positions.keys.filter { it.startsWith("progress:$user:") }.forEach { positions.remove(it) }
        clearSession()
        accountNotice=if(status=="completed") "Account deleted." else "Deletion requested. Processing can take up to 24 hours."
    }

    fun logout()=execute {
        try {
            api.request("auth/v1/logout?scope=local","POST")
        } catch(e:CancellationException) {
            throw e
        } catch(e:Exception) {
            accountNotice="Signed out on this device. We couldn’t confirm sign-out with the server."
        } finally {
            clearSession()
        }
    }
    private fun clearSession() {
        sessionStore.clear()
        loginEmail=""
        verifiedPage=null
        navigator.tab("Home")
        discussions.clear()
        blockedAuthors=emptySet()
        reportedIds=emptySet()
        answers=emptyList()
        pods=emptyList()
        podMembers=emptyList()
        api.token=""
        user=""
        data=emptyMap()
        townFilter=TownFilter()
        refreshClock()
        showFollowing=false
        pinned=null
        justPosted=null
        ranked=emptyList()
        error=""
    }
    var resumeCreation:String?=null
    var prompt by mutableStateOf("")
    var justPosted by mutableStateOf<String?>(null)
    var ranked by mutableStateOf(emptyList<JSONObject>())
        private set
    fun account(action:String, run:()->Unit) {
        if(user.isBlank()) prompt=action else run()
    }
    var townFilter by mutableStateOf(TownFilter())
    var town by mutableStateOf(TownIndex(emptyMap(),java.time.Instant.now()))
        private set
    fun refreshClock() { town=TownIndex(data,java.time.Instant.now()) }
    fun reload() = execute {
        if(user.isEmpty() && sessionStore.exists) restoreSession()
        refresh()
    }

    private suspend fun refresh() = supervisorScope {
        val blocked = if(user.isBlank()) emptySet() else api.list("blocked_users?select=blocked_id&blocker_id=eq.$user").map { it.field("blocked_id") }.toSet()
        blockedAuthors=blocked
        reportedIds=if(user.isBlank()) emptySet() else api.list("content_reports?select=target_id&reporter_id=eq.$user").map { it.field("target_id") }.toSet()
        discussions.keys.toList().forEach { key ->
            discussions[key]=discussions[key].orEmpty().filterNot { it.field("user_id") in blocked || it.id in reportedIds }
        }
        val ranking = async { runCatching { api.list("rpc/buzz_feed?p_limit=300") }.getOrNull() }
        val queries = mapOf(
            "people" to "public_profiles?select=id,name,username,bio,profile_picture",
            "Buzz" to "posts?order=created_at.desc&limit=300",
            "Community" to "communities?order=name",
            "questions" to "community_queries?is_deleted=eq.false&order=created_at.desc",
            "members" to "community_memberships?select=community_id,user_id,role,points_total",
            "links" to "community_tags?select=community_id,tag_id",
            "tags" to "tags?select=id,name",
            "InTown" to "events?order=created_at.desc",
            "attendance" to "event_participations?select=event_id&status=eq.going",
            "eventLikes" to "event_likes?select=event_id",
            "seals" to "event_endorsements?select=event_id",
        ) + if(user.isEmpty()) emptyMap() else mapOf(
            "following" to "Follow?select=following_id&follower_id=eq.$user",
            "votes" to "answer_upvotes?select=answer_id&user_id=eq.$user",
            "viewer" to "users?id=eq.$user&select=id,name,username,bio,profile_picture,current_city,hometown,state,language,languages,interests",
            "likes" to "likes?user_id=eq.$user",
            "bookmarks" to "bookmarks?user_id=eq.$user",
            "community_memberships" to "community_memberships?user_id=eq.$user",
            "event_likes" to "event_likes?user_id=eq.$user",
            "event_endorsements" to "event_endorsements?user_id=eq.$user",
            "event_participations" to "event_participations?user_id=eq.$user&status=eq.going",
            "Chats" to "conversations?participant_ids=cs.{$user}&order=last_message_at.desc.nullslast"
        )
        var blockedProfiles=emptyList<JSONObject>()
        val results = queries.mapValues { (_,query) -> async {
            runCatching {
                val rows=api.list(query)
                if(query.startsWith("public_profiles?")) blockedProfiles=rows.filter { it.id in blocked }
                rows.filter { row ->
                    row.id !in reportedIds && listOf("id","user_id","created_by","organizer_id","asker_id").none { row.field(it) in blocked } &&
                        (row.optBoolean("is_group") || blocked.none { row.field("participant_ids").contains(it) })
                }
            }
        } }
        data = results.mapValues { it.value.await().getOrDefault(emptyList()) } + ("blockedProfiles" to blockedProfiles)
        refreshClock()
        val posts=this@WeaveModel["Buzz"]
        val ordered=rankBuzz(posts,ranking.await())
        val first=posts.find { it.id==pinned && it.field("user_id")==user }
        ranked=if(first==null) ordered else listOf(first)+ordered.filterNot { it.id==first.id }
        val failed = results.filterValues { it.await().isFailure }
        if(failed.isNotEmpty()) error="Couldn’t load ${failed.keys.joinToString()}. Tap to retry."
    }
    fun saveEvent(draft:EventDraft,photo:String?,original:JSONObject?,done:()->Unit)=execute {
        check(user.isNotBlank())
        val edit=original!=null
        check(!edit || original.field("created_by")==user)
        check(draft.valid(java.time.Instant.now(),edit)) { "Check the event name and field lengths." }
        val values=draft.payload(user,edit)
        val imagePath="event-images/$user/${java.util.UUID.randomUUID()}.jpg"
        if(photo!=null) {
            api.request("storage/v1/object/$imagePath","POST",jpeg=preparePhoto(getApplication(),photo))
            values.put("image_url","https://${BuildConfig.SUPABASE_HOST}/storage/v1/object/public/$imagePath")
        }
        try {
            if(edit) api.request("rest/v1/events?id=eq.${draft.id}&created_by=eq.$user","PATCH",values)
            else api.request("rest/v1/events","POST",values)
        } catch(e:Exception) {
            if(photo!=null && e is IllegalStateException) runCatching { api.request("storage/v1/object/$imagePath","DELETE") }
            throw e
        }
        done()
        val joined=edit || runCatching {
            api.request("rest/v1/event_participations","POST",
                JSONObject().put("event_id",draft.id).put("user_id",user).put("status","going"))
        }.isSuccess
        refresh()
        if(!joined) error="Event created. Automatic joining failed. You can join from the event page."
    }
    internal fun saveProfile(page:Page?,original:JSONObject,edit:ProfileEdit,photo:String?)=execute {
        check(user.isNotBlank() && original.id==user && edit.valid) { "Check your profile details." }
        val patch=edit.changes(original)
        writeProfile(page,patch,photo)
    }

    fun updateAvatar(photo:String)=execute {
        check(user.isNotBlank())
        writeProfile(null,JSONObject(),photo)
    }

    private suspend fun writeProfile(page:Page?,patch:JSONObject,photo:String?) {
        if(photo!=null) {
            val path="profile-images/$user/avatar.jpg"
            api.request("storage/v1/object/$path","POST",jpeg=preparePhoto(getApplication(),photo),upsert=true)
            patch.put("profile_picture","https://${BuildConfig.SUPABASE_HOST}/storage/v1/object/public/$path?v=${System.currentTimeMillis()}")
        }
        val result=api.request("rest/v1/users?id=eq.$user&select=id","PATCH",patch,returnRows=true)
        check(JSONArray(result).rows().singleOrNull()?.id==user) { "Your changes weren’t saved. Please try again." }
        if(navigator.stack.last()===page) navigator.back()
        refresh()
    }

    fun profileDrafts():Map<String?,Page> {
        val prefix=draftKey(null)
        val keys=prefs.all.keys.filter { it==prefix || it.startsWith("$prefix-") }
            .map { it.removeSuffix("-images").removePrefix(prefix).removePrefix("-").ifEmpty { null } }
            .toSet().filter { draft(it).isNotBlank() || draftMedia(it).isNotEmpty() }.toSet()
        return draftTargets(this["Community"].filter(this::joined),town.events,keys)
    }

    suspend fun suggestedProfiles():Map<String,String> {
        val rows=api.list("rpc/suggested_follows?result_limit=50").filterNot {
            val id=it.field("candidate_id")
            id.isBlank() || id==user || blocked(id) || has("following","following_id",id)
        }
        return rankSuggestions(rows,java.time.Instant.now())
    }

    suspend fun bookmarkedPosts():List<JSONObject> {
        val ids=this["bookmarks"].map { it.field("post_id") }.filter { it.isNotBlank() }.distinct()
        return ids.chunked(50).flatMap { batch ->
            api.list("posts?id=in.(${batch.joinToString(",")})")
        }.filter { it.id in ids && !it.optBoolean("is_deleted") && it.id !in reportedIds && !blocked(it.field("user_id")) }
            .sortedByDescending { it.field("created_at") }
    }

    suspend fun profileContent(id:String):ProfileContent = coroutineScope {
        val links=async { api.list("Follow?select=follower_id,following_id&or=(follower_id.eq.$id,following_id.eq.$id)") }
        val posts=api.list("posts?user_id=eq.$id&order=created_at.desc").filter {
            it.field("user_id")==id && !it.optBoolean("is_deleted") && it.id !in reportedIds && !blocked(id)
        }
        val edges=links.await()
        ProfileContent(posts,connectionIds(edges,id,false,blockedAuthors),connectionIds(edges,id,true,blockedAuthors))
    }

    suspend fun searchDirectory(section:String,query:String):List<JSONObject> {
        val args=JSONObject().put("query",query.trim())
        val function=when(section) {
            "Buzz" -> { args.put("caller_id",user.ifBlank { null } ?: JSONObject.NULL); "search_posts" }
            "Community" -> "search_communities"
            "InTown" -> "search_events"
            "People" -> { args.put("result_limit",30).put("result_offset",0); "search_profiles" }
            else -> error("Unknown search category")
        }
        return JSONArray(api.request("rest/v1/rpc/$function","POST",args)).rows().filter {
            it.id !in reportedIds && !it.optBoolean("is_deleted") &&
                listOf("id","user_id","created_by","organizer_id").none { key -> blocked(it.field(key)) } &&
                (section!="InTown" || it.optBoolean("is_public",true) || has("community_memberships","community_id",it.field("community_id")))
        }
    }

    fun contactHost(id:String)=execute {
        check(user.isNotBlank() && user!=id)
        val existing=this["Chats"].firstOrNull { !it.optBoolean("is_group") && it.other(user)==id }
        val chat=existing ?: JSONObject().put("id",java.util.UUID.randomUUID().toString())
            .put("participant_ids",JSONArray(listOf(user,id))).put("is_group",false)
            .put("last_message","").put("last_message_at",java.time.Instant.now().toString())
        if(existing==null) {
            api.request("rest/v1/conversations","POST",chat)
            data=data+("Chats" to (this["Chats"]+chat))
        }
        if(navigator.stack.last().title in listOf("Event","Author","New message","Profile")) navigator.open("Messages",chat)
    }
    fun change(table:String, values:Map<String,String>, remove:Boolean=false, done:()->Unit={}) = execute {
        check(user.isNotEmpty()) { "Sign in to continue." }
        if(remove) {
            val filters=values.entries.joinToString("&") { "${it.key}=eq.${it.value}" }
            api.request("rest/v1/$table?$filters","DELETE")
        } else {
            api.request("rest/v1/$table","POST",JSONObject(values))
        }
        done()
        refresh()
    }
    var answers by mutableStateOf(emptyList<JSONObject>())
        private set
    fun loadAnswers(id:String)=execute { readAnswers(id) }
    private suspend fun readAnswers(id:String) {
        answers=api.list("query_answers?query_id=eq.$id&is_deleted=eq.false&order=created_at.desc").filter {
            it.field("user_id") !in blockedAuthors && it.id !in reportedIds
        }
    }
    var showFollowing by mutableStateOf(false)
    fun editGroup(group:JSONObject,form:GroupForm)=execute {
        check(admin(group) && group.id==form.id && form.valid)
        val patch=form.editFields()
        val path="community-images/$user/${java.util.UUID.randomUUID()}.jpg"
        if(form.cover!=null) {
            api.request("storage/v1/object/$path","POST",jpeg=preparePhoto(getApplication(),form.cover))
            patch.put("cover_image_url","https://${BuildConfig.SUPABASE_HOST}/storage/v1/object/public/$path")
        }
        try {
            api.request("rest/v1/communities?id=eq.${group.id}","PATCH",patch)
        } catch(e:IllegalStateException) {
            if(form.cover!=null) runCatching {api.request("storage/v1/object/$path","DELETE")}
            throw e
        }
        if(navigator.stack.last().title=="Edit Community") navigator.back()
        refresh()
    }

    fun deleteCommunityChat(group:JSONObject)=execute {
        check(admin(group))
        val name=android.net.Uri.encode(group.field("name")+" Chat")
        val query="conversations?is_group=eq.true&group_name=eq.$name"
        val row=api.list("$query&order=id&limit=1").firstOrNull() ?: error("No group chat exists yet.")
        api.request("rest/v1/conversations?id=eq.${row.id}","DELETE")
        refresh()
    }

    fun createGroup(form:GroupForm,done:()->Unit)=execute {
        check(user.isNotEmpty() && form.valid)
        val group=form.payload(user)
        val path="community-images/$user/${form.id}.jpg"
        if(form.cover!=null) {
            api.request("storage/v1/object/$path","POST",jpeg=preparePhoto(getApplication(),form.cover))
            group.put("cover_image_url","https://${BuildConfig.SUPABASE_HOST}/storage/v1/object/public/$path")
        }
        try {
            api.request("rest/v1/communities","POST",group)
        } catch(e:Exception) {
            if(form.cover!=null) runCatching { api.request("storage/v1/object/$path","DELETE") }
            throw e
        }
        try {
            val membership=JSONObject().put("community_id",form.id).put("user_id",user).put("role","admin")
            api.request("rest/v1/community_memberships","POST",membership)
        } catch(e:Exception) {
            // Never invite a second insert after a successful community creation.
            done()
            refresh()
            error="Community created. Couldn’t confirm administrator access."
            return@execute
        }
        showFollowing=true
        done()
        refresh()
    }
    fun ask(group:JSONObject,title:String,body:String,tags:List<String>,done:()->Unit)=execute {
        check(joined(group))
        val question=JSONObject().put("community_id",group.id).put("asker_id",user)
            .put("title",title.trim()).put("body",body.trim()).put("tags",JSONArray(tags)).put("status","open")
        api.request("rest/v1/community_queries","POST",question)
        done()
        refresh()
    }
    fun answer(query:JSONObject,text:String,parent:String?,formal:Boolean,done:()->Unit)=execute {
        check(user.isNotBlank() && query.field("status")=="open")
        val answer=JSONObject().put("query_id",query.id).put("user_id",user).put("body",text.trim())
            .put("parent_answer_id",parent).put("message_type",if(formal) "answer" else "chat")
        api.request("rest/v1/query_answers","POST",answer)
        done()
        readAnswers(query.id)
        refresh()
    }
    fun vote(answer:JSONObject)=execute {
        check(user.isNotBlank())
        if(has("votes","answer_id",answer.id)) {
            api.request("rest/v1/answer_upvotes?answer_id=eq.${answer.id}&user_id=eq.$user","DELETE")
        } else api.request("rest/v1/answer_upvotes","POST",JSONObject().put("answer_id",answer.id).put("user_id",user))
        readAnswers(answer.field("query_id"))
        refresh()
    }
    fun resolve(query:JSONObject,answer:JSONObject)=execute {
        check(user.isNotBlank())
        api.request("rest/v1/rpc/resolve_query","POST",JSONObject().put("p_query_id",query.id).put("p_answer_id",answer.id))
        refresh()
    }
    fun openGroupChat(group:JSONObject)=execute {
        check(joined(group)) {"Join the community to open its chat."}
        val proposed=newGroupChat(group,user)
        val name=android.net.Uri.encode(proposed.field("group_name"))
        val existing=api.list("conversations?is_group=eq.true&group_name=eq.$name&order=id&limit=1").firstOrNull()
        val chat=existing ?: proposed
        check(chat.id !in reportedIds) {"This conversation was reported."}
        if(existing==null) {
            api.request("rest/v1/conversations","POST",chat)
        } else if(user !in chat.strings("participant_ids")) {
            val ids=JSONArray(participantsWith(chat,user))
            api.request("rest/v1/conversations?id=eq.${chat.id}","PATCH",JSONObject().put("participant_ids",ids))
            chat.put("participant_ids",ids)
        }
        updateChat(chat)
        if(navigator.stack.last().row?.id==group.id) navigator.open("Messages",chat)
    }

    private fun updateChat(chat:JSONObject) {
        data=data+("Chats" to (listOf(chat)+this["Chats"].filterNot {it.id==chat.id}))
    }

    suspend fun chatHistory(id:String,limit:Int):Pair<List<JSONObject>,Boolean> {
        val rows=mutableListOf<JSONObject>()
        while(rows.size<=limit) {
            val count=minOf(200,limit+1-rows.size)
            val batch=api.list("messages?conversation_id=eq.$id&order=created_at.desc,id.desc&limit=$count&offset=${rows.size}")
            rows.addAll(batch)
            if(batch.size<count) break
        }
        return rows.take(limit).distinctBy {it.id}.filter {
            it.field("sender_id") !in blockedAuthors && it.id !in reportedIds && !it.optBoolean("is_deleted")
        } to (rows.size>limit)
    }

    suspend fun chatMedia(value:String):String? {
        val path=value.substringAfter("/object/public/chat-media/")
        if(path.substringBefore('/') !in listOf("conversations","chat_images","chat_pdfs","chat_audio") ||
            path.contains("..")) return null
        val result=JSONObject(api.request("storage/v1/object/sign/chat-media/"+android.net.Uri.encode(path,"/"),
            "POST",JSONObject().put("expiresIn",3600)))
        return "https://${BuildConfig.SUPABASE_HOST}/storage/v1"+result.getString("signedURL")
    }

    fun sendChat(chat:JSONObject,text:String,photo:String?,type:String,done:()->Unit)=execute {
        val message=chatMessage(chat,user,text)
        val path=if(photo!=null) attachChatMedia(message,type) else null
        if(photo!=null) {
            if(type=="image/jpeg") api.request("storage/v1/object/chat-media/$path","POST",jpeg=preparePhoto(getApplication(),photo))
            else withContext(Dispatchers.IO) {
                val uri=android.net.Uri.parse(photo)
                val input=getApplication<Application>().contentResolver.openInputStream(uri)
                checkNotNull(input) {"Attachment is unavailable. Please select it again."}
                input.use {api.request("storage/v1/object/chat-media/$path","POST",media=it,mime=type)}
            }
        }
        try {
            api.request("rest/v1/messages","POST",message)
        } catch(e:IllegalStateException) {
            if(photo!=null) runCatching {api.request("storage/v1/object/chat-media/$path","DELETE")}
            throw e
        }
        done()
        val preview=text.trim().ifBlank {when(type) {"application/pdf"->"PDF";"audio/mp4"->"Voice note";"image/jpeg"->"Photo";else->"Video"}}
        val update=JSONObject().put("last_message",preview).put("last_message_at",message.field("created_at"))
        updateChat(JSONObject(chat.toString()).put("last_message",preview).put("last_message_at",message.field("created_at")))
        runCatching {api.request("rest/v1/conversations?id=eq.${chat.id}","PATCH",update)}
            .onFailure {error="Message sent. Couldn’t refresh the chat preview."}
    }

    var pods by mutableStateOf(emptyList<JSONObject>())
        private set
    var podMembers by mutableStateOf(emptyList<JSONObject>())
        private set
    var podRevision by mutableIntStateOf(0)
        private set

    fun podUsers(pod:JSONObject)=podRoster(pod,podMembers)

    suspend fun loadPods(group:String) {
        val owner=user
        val version=podRevision
        val rows=api.list("pods?community_id=eq.$group&order=expires_at")
            .filter {it.expiry()>java.time.Instant.now() && it.field("created_by") !in blockedAuthors && it.id !in reportedIds}
        val members=rows.chunked(30).flatMap {batch ->
            api.list("pod_members?pod_id=in.("+batch.joinToString(","){it.id}+")&order=joined_at")
        }
        currentCoroutineContext().ensureActive()
        if(user==owner && version==podRevision) {
            pods=rows
            podMembers=members
        }
    }

    fun launchPod(group:JSONObject,draft:PodDraft)=execute {
        check(joined(group)) {"Join this community first."}
        val pod=draft.row(user,group.id,java.time.Instant.now())
        api.request("rest/v1/pods","POST",pod)
        pods=pods+pod
        podRevision++
        if(navigator.stack.last().title=="Start a Pod" && navigator.stack.last().row?.id==group.id) {
            navigator.back()
            navigator.stack.add(Page("Pod",row=group,branch=pod.id))
        }
    }

    fun podAction(pod:JSONObject,action:String,target:String?=null,done:()->Unit={})=execute {
        val id=pod.id
        val host=user==pod.field("created_by")
        check(user.isNotEmpty() && pod.expiry()>java.time.Instant.now()) {"This Pod has dissolved."}
        when {
            action=="join" -> api.request("rest/v1/rpc/join_pod","POST",JSONObject().put("p_pod_id",id))
            action=="leave" && !host -> api.request("rest/v1/pod_members?pod_id=eq.$id&user_id=eq.$user","DELETE")
            host && pod.field("pod_type")=="audioRoom" ->
                api.request("functions/v1/livekit-room-control","POST",JSONObject().put("podId",id)
                    .put("action",action).put("targetUserId",target))
            host && action=="remove" && target!=null ->
                api.request("rest/v1/pod_members?pod_id=eq.$id&user_id=eq.$target","DELETE")
            host && action=="end" -> api.request("rest/v1/pods?id=eq.$id&created_by=eq.$user","DELETE")
            else -> error("Only the host can manage this Pod.")
        }
        if(action=="end") pods=pods.filterNot {it.id==id}
        if(action=="leave" || action=="remove") podMembers=podMembers.filterNot {it.field("pod_id")==id && it.field("user_id")==target}
        if(action=="join" && user !in podUsers(pod)) {
            podMembers=podMembers+JSONObject().put("pod_id",id).put("user_id",user).put("role","member")
        }
        if(action in listOf("leave","end") && navigator.stack.last().branch==id) navigator.back()
        podRevision++
        done()
    }

    suspend fun voiceToken(id:String)=JSONObject(api.request("functions/v1/livekit-token","POST",JSONObject().put("podId",id)))
    fun blocked(id:String)=id in blockedAuthors
    init { if(sessionStore.exists) reload() }

}
