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
        about.length<=2000 && lines.all { it.length<=1000 }
    fun payload(user:String):JSONObject {
        val categories=tags.split(',').map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase() }
        return JSONObject().put("id",id).put("created_by",user).put("name",name.trim()).put("about",about.trim())
            .put("categories",JSONArray(categories)).put("rules",JSONArray(lines))
            .put("is_public",public).put("type",if(public) "Public" else "Private")
            .put("state",region.trim().ifEmpty { null })
    }
}

@Composable fun CommunityForm(m:WeaveModel,modifier:Modifier) {
    val id=rememberSaveable { UUID.randomUUID().toString() }
    var name by rememberSaveable { mutableStateOf("") }
    var about by rememberSaveable { mutableStateOf("") }
    var tags by rememberSaveable { mutableStateOf("") }
    var region by rememberSaveable { mutableStateOf("") }
    var public by rememberSaveable { mutableStateOf(true) }
    var rules by rememberSaveable { mutableStateOf("Respect\nRelevance\nNo Spam\nPrivacy & Safety") }
    var cover by rememberSaveable { mutableStateOf<String?>(null) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if(it!=null) cover=it.toString() }
    val form=GroupForm(id,name,about,tags,region,public,rules,cover)
    Column(modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().height(180.dp).clip(rounded).background(colors.surfaceVariant)
                .clickable {picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},
                contentAlignment=Alignment.Center) {
                if(cover==null) Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.AddPhotoAlternate,null,tint=colors.primary)
                    Text("Add cover photo")
                } else {
                    AsyncImage(Uri.parse(cover),"Change cover photo",Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                    FilledIconButton({cover=null},Modifier.align(Alignment.TopEnd)) { Icon(Icons.Rounded.Close,"Remove photo") }
                }
            }
            OutlinedTextField(name,{if(it.length<=100) name=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Community name")})
            OutlinedTextField(about,{if(it.length<=2000) about=it},Modifier.fillMaxWidth(),minLines=3,label={Text("Description")})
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
        Button({m.createGroup(form) {
            if(m.navigator.stack.last().title=="New Community") m.navigator.back()
        }},Modifier.fillMaxWidth().padding(16.dp),enabled=form.valid && !m.busy) { Text("Create community") }
    }
}
