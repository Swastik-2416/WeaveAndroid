package com.c3team21.weave

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class GroupForm(val id:String,val name:String,val about:String,val tags:String,val region:String,
                     val public:Boolean,val rules:String,val cover:String?) {
    private val lines get()=rules.lines().map(String::trim).filter(String::isNotBlank)
    val valid get()=name.isNotBlank() && about.isNotBlank() && name.length<=100 &&
        about.length<=2000 && lines.size<=50 && lines.all { it.length<=1000 } &&
        categories.size<=50 && categories.all { it.codePointCount(0,it.length)<=100 }
    private val categories get()=tags.split(',').map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase() }
    fun editFields()=JSONObject().put("name",name.trim()).put("about",about.trim())
        .put("categories",JSONArray(categories)).put("rules",JSONArray(lines))
        .put("is_public",public).put("type",if(public) "Public" else "Private")
        .put("state",region.trim().ifEmpty { JSONObject.NULL })
    fun payload(user:String):JSONObject {
        return editFields().put("id",id).put("created_by",user).apply {
            if(region.isBlank()) remove("state")
        }
    }
}

@Composable fun CommunityForm(m:WeaveModel,modifier:Modifier,original:JSONObject?=null) {
    val id=rememberSaveable { original?.id ?: UUID.randomUUID().toString() }
    var name by rememberSaveable { mutableStateOf(original?.field("name").orEmpty()) }
    var about by rememberSaveable { mutableStateOf(original?.field("about").orEmpty()) }
    var tags by rememberSaveable { mutableStateOf(original?.strings("categories")?.joinToString(", ").orEmpty()) }
    var region by rememberSaveable { mutableStateOf(original?.field("state").orEmpty()) }
    var public by rememberSaveable { mutableStateOf(original?.optBoolean("is_public") ?: true) }
    var rules by rememberSaveable { mutableStateOf(original?.strings("rules")?.ifEmpty { original.strings("rules_and_guidelines") }?.joinToString("\n") ?: "Respect\nRelevance\nNo Spam\nPrivacy & Safety") }
    var cover by rememberSaveable { mutableStateOf<String?>(null) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if(it!=null) cover=it.toString() }
    val form=GroupForm(id,name,about,tags,region,public,rules,cover)
    Column(modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().height(180.dp).clip(rounded).background(colors.surfaceVariant)
                .clickable {picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},
                contentAlignment=Alignment.Center) {
                if(cover==null && !original?.field("cover_image_url").isNullOrBlank()) {
                    AsyncImage(original.field("cover_image_url"),"Replace photo",Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                } else if(cover==null) Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.AddPhotoAlternate,null,tint=colors.primary)
                    Text(ui("Add cover photo"))
                } else {
                    AsyncImage(Uri.parse(cover),"Change cover photo",Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                    FilledIconButton({cover=null},Modifier.align(Alignment.TopEnd)) { Icon(Icons.Rounded.Close,"Remove photo") }
                }
            }
            OutlinedTextField(name,{if(it.length<=100) name=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(ui("Community name"))})
            OutlinedTextField(about,{if(it.length<=2000) about=it},Modifier.fillMaxWidth(),minLines=3,label={Text(ui("Description"))})
            OutlinedTextField(tags,{tags=it},Modifier.fillMaxWidth(),label={Text("Categories, separated by commas")})
            OutlinedTextField(region,{region=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("State or region (optional)")})
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if(public) "Public community" else "Private community")
                    Text(if(public) "Anyone can join" else "By invitation only",color=colors.onSurfaceVariant)
                }
                Switch(public,{public=it})
            }
            OutlinedTextField(rules,{rules=it},Modifier.fillMaxWidth(),label={Text("Rules, one per line")})
        }
        if(!form.valid && name.isNotBlank() && about.isNotBlank())
            Text("Use up to 50 categories or rules. Each category can have 100 characters and each rule 1,000.",Modifier.padding(12.dp),color=colors.error)
        Button({
            if(original!=null) m.editGroup(original,form)
            else m.createGroup(form) {if(m.navigator.stack.last().title=="New Community") m.navigator.back()}
        },Modifier.fillMaxWidth().padding(16.dp),enabled=form.valid && !m.busy) { Text(if(original==null) "Create community" else "Save changes") }
    }
}
