package com.c3team21.weave

import android.net.Uri
import androidx.activity.compose.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.json.JSONArray
import org.json.JSONObject

private fun String.lengthInCodePoints()=codePointCount(0,length)
private fun String.entries()=split(',').map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

internal data class ProfileEdit(val name:String,val bio:String,val city:String,val hometown:String,
    val state:String,val languages:String,val interests:String):java.io.Serializable {
    companion object {
        fun from(row:JSONObject)=ProfileEdit(row.field("name"),row.field("bio"),row.field("current_city"),
            row.field("hometown"),row.field("state"),
            if(row.isNull("languages")) row.field("language") else row.strings("languages").joinToString(", "),
            row.strings("interests").joinToString(", ") { key ->
                Culture.entries.find { it.key==key }?.label ?: key
            })
    }
    val valid get()=name.isNotBlank() && name.lengthInCodePoints()<=100 && bio.lengthInCodePoints()<=150

    fun changes(row:JSONObject):JSONObject {
        val before=from(row)
        val patch=JSONObject()
        for((key,value) in mapOf("name" to name,"bio" to bio,"current_city" to city,"hometown" to hometown,"state" to state)) {
            if(value.trim()!=row.field(key).trim()) patch.put(key,value.trim())
        }
        if(languages!=before.languages) patch.put("languages",JSONArray(languages.entries()))
        if(interests!=before.interests) patch.put("interests",JSONArray(interests.entries().map { label ->
            Culture.entries.find { it.label.equals(label,true) }?.key ?: label
        }.distinct()))
        return patch
    }
}

@Composable internal fun EditProfile(page:Page,m:WeaveModel,modifier:Modifier) {
    val original=m["viewer"].singleOrNull { it.id==m.user }
    if(original==null) {
        Box(modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
            TextButton({m.reload()},enabled=!m.busy) { Text("Reload account details") }
        }
        return
    }
    var edit by rememberSaveable(m.user) { mutableStateOf(ProfileEdit.from(original)) }
    var photo by rememberSaveable(m.user) { mutableStateOf<String?>(null) }
    var discard by remember { mutableStateOf(false) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if(it!=null) photo=it.toString() }
    val changed=photo!=null || edit.changes(original).length()>0
    BackHandler {
        if(!m.busy) { if(changed) discard=true else m.navigator.back() }
    }
    Column(modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=10.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                if(photo==null) Avatar(original,edit.name,88.dp)
                else AsyncImage(Uri.parse(photo),"New profile photo",Modifier.size(88.dp).clip(CircleShape),contentScale=ContentScale.Crop)
                TextButton({picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!m.busy) {
                    Text("Change photo")
                }
                if(photo!=null) TextButton({photo=null},enabled=!m.busy) { Text("Undo photo change") }
                TextButton({m.navigator.open("Username")},enabled=!m.busy) {
                    Text("Edit username  @"+original.field("username").removePrefix("@"))
                }
            }
            OutlinedTextField(edit.name,{edit=edit.copy(name=it)},Modifier.fillMaxWidth(),enabled=!m.busy,
                label={Text("Name")},singleLine=true,isError=edit.name.isBlank() || edit.name.lengthInCodePoints()>100,
                supportingText={Text(if(edit.name.isBlank()) "Enter a name" else "${edit.name.lengthInCodePoints()}/100")})
            OutlinedTextField(edit.bio,{edit=edit.copy(bio=it)},Modifier.fillMaxWidth(),enabled=!m.busy,
                label={Text("Bio")},minLines=3,isError=edit.bio.lengthInCodePoints()>150,
                supportingText={Text("${edit.bio.lengthInCodePoints()}/150")})
            Text("Location",style=MaterialTheme.typography.titleMedium)
            OutlinedTextField(edit.city,{edit=edit.copy(city=it)},Modifier.fillMaxWidth(),enabled=!m.busy,label={Text("Current city")},singleLine=true)
            OutlinedTextField(edit.hometown,{edit=edit.copy(hometown=it)},Modifier.fillMaxWidth(),enabled=!m.busy,label={Text("Hometown")},singleLine=true)
            OutlinedTextField(edit.state,{edit=edit.copy(state=it)},Modifier.fillMaxWidth(),enabled=!m.busy,label={Text("Native state")},singleLine=true)
            Text("Languages & interests",style=MaterialTheme.typography.titleMedium)
            OutlinedTextField(edit.languages,{edit=edit.copy(languages=it)},Modifier.fillMaxWidth(),enabled=!m.busy,
                label={Text("Spoken languages")},supportingText={Text("Separate languages with commas")})
            OutlinedTextField(edit.interests,{edit=edit.copy(interests=it)},Modifier.fillMaxWidth(),enabled=!m.busy,
                label={Text("Interests")},supportingText={Text("Separate interests with commas")})
            val interests=edit.interests.entries()
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Culture.entries.forEach { category ->
                    val selected=interests.any { it==category.key || it==category.label }
                    FilterChip(selected,{
                        val values=if(selected) interests.filterNot { it==category.key || it==category.label } else interests+category.label
                        edit=edit.copy(interests=values.joinToString(", "))
                    },label={Text(category.label)},enabled=!m.busy)
                }
            }
        }
        Button({m.saveProfile(page,original,edit,photo)},Modifier.fillMaxWidth().padding(16.dp),
            enabled=changed && edit.valid && !m.busy) { Text("Save changes") }
    }
    if(discard) AlertDialog(onDismissRequest={discard=false},title={Text("Discard profile changes?")},
        confirmButton={TextButton({m.navigator.back()}) { Text("Discard") }},
        dismissButton={TextButton({discard=false}) { Text("Keep editing") }})
}
