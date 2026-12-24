package com.c3team21.weave

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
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
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val locateCity=locate({m.error=it}) { point ->
        val previous=edit.city
        scope.launch {
            val city=withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching { android.location.Geocoder(context).getFromLocation(point.lat,point.lon,1)?.firstOrNull()?.locality }.getOrNull()
            }
            if(city.isNullOrBlank()) m.error="Couldn’t find your city. Enter it manually."
            else if(!m.busy && edit.city==previous) edit=edit.copy(city=city)
        }
    }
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
                    Text(ui("Change photo"))
                }
                if(photo!=null) TextButton({photo=null},enabled=!m.busy) { Text("Undo photo change") }
                TextButton({m.navigator.open("Username")},enabled=!m.busy) {
                    Text(ui("Username")+"  @"+original.field("username").removePrefix("@"))
                }
            }
            OutlinedTextField(edit.name,{edit=edit.copy(name=it)},Modifier.fillMaxWidth(),enabled=!m.busy,
                label={Text(ui("Name"))},singleLine=true,isError=edit.name.isBlank() || edit.name.lengthInCodePoints()>100,
                supportingText={Text(if(edit.name.isBlank()) "Enter a name" else "${edit.name.lengthInCodePoints()}/100")})
            OutlinedTextField(edit.bio,{edit=edit.copy(bio=it)},Modifier.fillMaxWidth(),enabled=!m.busy,
                label={Text(ui("Bio"))},minLines=3,isError=edit.bio.lengthInCodePoints()>150,
                supportingText={Text("${edit.bio.lengthInCodePoints()}/150")})
            Text(ui("Location"),style=MaterialTheme.typography.titleMedium)
            OutlinedTextField(edit.city,{edit=edit.copy(city=it)},Modifier.fillMaxWidth(),enabled=!m.busy,label={Text(ui("Current city"))},singleLine=true,
                trailingIcon={IconButton(locateCity,enabled=!m.busy) { Icon(Icons.Rounded.MyLocation,"Use current location") }})
            OutlinedTextField(edit.hometown,{edit=edit.copy(hometown=it)},Modifier.fillMaxWidth(),enabled=!m.busy,label={Text(ui("Hometown"))},singleLine=true)
            OutlinedTextField(edit.state,{edit=edit.copy(state=it)},Modifier.fillMaxWidth(),enabled=!m.busy,label={Text(ui("Native state"))},singleLine=true)
            ProfileChoices("Spoken languages",edit.languages,
                listOf("Bengali","Hindi","English","Marathi","Telugu","Tamil","Gujarati","Kannada","Malayalam","Odia","Punjabi","Assamese"),
                !m.busy) {edit=edit.copy(languages=it)}
            ProfileChoices("Interests",edit.interests,Culture.entries.map { it.label }+
                listOf("Music","Literature","Food","Festivals")+culturalInterests,!m.busy) {edit=edit.copy(interests=it)}
        }
        Button({m.saveProfile(page,original,edit,photo)},Modifier.fillMaxWidth().padding(16.dp),
            enabled=changed && edit.valid && !m.busy) { Text(ui("Save changes")) }
    }
    if(discard) AlertDialog(onDismissRequest={discard=false},title={Text(ui("Discard profile changes?"))},
        confirmButton={TextButton({m.navigator.back()}) { Text(ui("Discard")) }},
        dismissButton={TextButton({discard=false}) { Text(ui("Keep editing")) }})
}

@Composable private fun ProfileChoices(label:String,value:String,options:List<String>,enabled:Boolean,update:(String)->Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val choices=value.entries()
    Text(ui(label),style=MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        choices.forEach { choice ->
            InputChip(selected=true,onClick={update((choices-choice).joinToString(", "))},enabled=enabled,
                label={Text(choice)},trailingIcon={Icon(Icons.Rounded.Close,"Remove $choice",Modifier.size(16.dp))})
        }
        AssistChip(onClick={choosing=true},enabled=enabled,leadingIcon={Icon(Icons.Rounded.Add,null)},
            label={Text(ui("Add or edit"))})
    }
    if(choosing) {
        var selected by rememberSaveable { mutableStateOf(value) }
        var custom by rememberSaveable { mutableStateOf("") }
        val included=selected.entries()
        AlertDialog(onDismissRequest={choosing=false},title={Text(ui(label))},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(custom,{custom=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(ui("Add custom"))},
                    trailingIcon={IconButton({
                        selected=(included+custom.entries()).distinctBy {it.lowercase()}.joinToString(", ")
                        custom=""
                    },enabled=custom.isNotBlank()) { Icon(Icons.Rounded.Add,"Add") }})
                (options+choices+included).distinctBy { it.lowercase() }.forEach { option ->
                    val checked=included.any { it.equals(option,true) }
                    Row(Modifier.fillMaxWidth().toggleable(value=checked,role=androidx.compose.ui.semantics.Role.Checkbox) {
                        selected=(if(checked) included.filterNot { it.equals(option,true) } else included+option).joinToString(", ")
                    }.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(checked,null)
                        Text(option,Modifier.padding(start=12.dp))
                    }
                }
            }
        },confirmButton={TextButton({
            update((included+custom.entries()).distinctBy {it.lowercase()}.joinToString(", "))
            choosing=false
        }) {Text(ui("Done"))}},dismissButton={TextButton({choosing=false}) {Text(ui("Cancel"))}})
    }
}
