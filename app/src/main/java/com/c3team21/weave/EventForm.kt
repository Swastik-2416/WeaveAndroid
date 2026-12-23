package com.c3team21.weave

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.json.JSONObject
import java.time.*
import java.util.UUID

private fun String.eventTypes() = split(',').map { it.trim() }.filter { it.isNotEmpty() }

internal fun draftTypes(selected:List<String>,pending:String) =
    (selected + pending.eventTypes()).distinct()

internal fun initialEventTypes(category:String,tags:String):List<String> {
    val types=tags.eventTypes()
    return if(category.isNotBlank() && category !in types) listOf(category)+types else types
}

private fun String.optional():Any = trim().takeIf { it.isNotEmpty() } ?: JSONObject.NULL
private fun String.sizeInCharacters()=codePointCount(0,length)

data class EventDraft(val id:String,val name:String,val description:String,val category:Culture?,val tags:String,
    val start:Instant,val minutes:Int,val location:String,val point:Place?,val group:String?,val public:Boolean,
    val venue:String=location) {
    private val types=tags.eventTypes().ifEmpty { listOfNotNull(category?.key) }
    private fun serializedTypes(editing:Boolean)=types.joinToString(if(editing) ", " else ",")

    fun limitError(editing:Boolean):String? = when {
        name.trim().sizeInCharacters()>100 -> "Use up to 100 characters for the name."
        description.trim().sizeInCharacters()>2000 -> "Use up to 2,000 characters for the description."
        types.firstOrNull().orEmpty().sizeInCharacters()>100 -> "The first event type can have up to 100 characters."
        serializedTypes(editing).sizeInCharacters()>2000 -> "Use up to 2,000 characters for event types."
        maxOf(location.trim().sizeInCharacters(),venue.trim().sizeInCharacters())>300 -> "Use up to 300 characters for the location."
        !editing && minutes !in 0..(24*60+59) -> "Choose up to 24 hours and 59 minutes."
        else -> null
    }

    // Swift permits events at any date, including earlier today.
    @Suppress("UNUSED_PARAMETER")
    fun valid(now:Instant,editing:Boolean)=name.isNotBlank() && limitError(editing)==null

    fun payload(user:String,editing:Boolean):JSONObject {
        val value=JSONObject().put("name",name.trim()).put("description",description.optional())
            .put("category",types.firstOrNull() ?: JSONObject.NULL)
            .put("location",location.optional()).put("venue",venue.optional())
            .put("event_tags",serializedTypes(editing).optional())
            .put("latitude",point?.lat ?: JSONObject.NULL).put("longitude",point?.lon ?: JSONObject.NULL)
            .put("date",start.toString()).put("time",start.formatTime("h:mm a"))
        if(!editing) value.put("event_duration",if(minutes>0) "${minutes/60}h ${minutes%60}m" else JSONObject.NULL)
            .put("id",id).put("created_by",user).put("organizer_id",user)
            .put("community_id",group).put("is_public",group==null || public)
        return value
    }
}

@Composable fun EventForm(page:Page,m:WeaveModel,modifier:Modifier) {
    val context=LocalContext.current
    val editing=page.title=="Edit Event"
    val original=page.row.takeIf { editing }
    val current=remember(original) { original?.let { TownEvent(it) } }
    val group=if(editing) original?.field("community_id")?.takeIf {it.isNotBlank()} else page.row?.id
    val id=rememberSaveable { current?.id ?: UUID.randomUUID().toString() }
    var name by rememberSaveable { mutableStateOf(current?.title.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(original?.field("description").orEmpty()) }
    var types by rememberSaveable { mutableStateOf(ArrayList(initialEventTypes(
        original?.field("category").orEmpty(), original?.field("event_tags").orEmpty()))) }
    var typeInput by rememberSaveable { mutableStateOf("") }
    var start by rememberSaveable { mutableLongStateOf((current?.start ?: Instant.now()).toEpochMilli()) }
    val time=Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault())
    var hours by rememberSaveable { mutableIntStateOf(0) }
    var minutes by rememberSaveable { mutableIntStateOf(0) }
    var public by rememberSaveable { mutableStateOf(current?.public ?: true) }
    var address by rememberSaveable { mutableStateOf(original?.field("location").orEmpty().ifBlank {current?.address.orEmpty()}) }
    var lat by rememberSaveable { mutableStateOf(current?.point?.lat) }
    var lon by rememberSaveable { mutableStateOf(current?.point?.lon) }
    val point=Place.of(lat ?: Double.NaN,lon ?: Double.NaN)
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var changed by rememberSaveable { mutableStateOf(false) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if(it!=null) {photo=it.toString();changed=true}
    }
    val draft=EventDraft(id,name,description,null,draftTypes(types,typeInput).joinToString(","),time.toInstant(),
        hours*60+minutes,address,point,group,public,
        original?.field("venue")?.takeIf { address==original.field("location") } ?: address)
    fun save() {
        dialog=""
        m.saveEvent(draft,photo,original) { if(m.navigator.stack.last()===page) m.navigator.back() }
    }
    BackHandler { if(!m.busy) { if(changed) dialog="discard" else m.navigator.back() } }
    Column(modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().height(180.dp).clip(rounded).background(colors.surfaceVariant)
                .clickable {picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},
                contentAlignment=Alignment.Center) {
                val image=photo?.let(Uri::parse) ?: original?.field("image_url")?.takeIf {it.startsWith("https://")}
                if(image!=null) AsyncImage(image,"Event photo",Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                Text(if(image==null) "Add event photo" else "Change photo",Modifier.background(Color.Black.copy(.65f),CircleShape)
                    .padding(horizontal=14.dp,vertical=8.dp),color=Color.White)
            }
            OutlinedTextField(name,{if(it.codePointCount(0,it.length)<=100){name=it;changed=true}},Modifier.fillMaxWidth(),
                singleLine=true,label={Text(ui("Event name"))})
            if(group!=null && !editing) {
                Heading("Visibility")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Public","Private").forEachIndexed { index,label ->
                        SegmentedButton(selected=public==(index==0),
                            onClick={public=index==0;changed=true},
                            shape=SegmentedButtonDefaults.itemShape(index,2)) { Text(label) }
                    }
                }
                val community=page.row?.field("name").orEmpty().ifBlank { "this community" }
                Text(if(public) "This event will appear in InTown and $community."
                    else "This event will appear only in $community.",
                    style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            }
            Heading("Event Type")
            if(types.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                types.forEach { type ->
                    InputChip(true,{types=ArrayList(types.filterNot { it==type });changed=true},
                        label={Text(type)},trailingIcon={Icon(Icons.Rounded.Close,"Remove $type",Modifier.size(16.dp))})
                }
            }
            OutlinedTextField(typeInput,{typeInput=it;changed=true},Modifier.fillMaxWidth(),singleLine=true,
                placeholder={Text("Add event type")},trailingIcon={
                    FilledIconButton({
                        types=ArrayList(draftTypes(types,typeInput))
                        typeInput=""
                    },enabled=typeInput.eventTypes().isNotEmpty()) { Icon(Icons.Rounded.Add,"Add event type") }
                })
            Heading("Date & time")
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedButton({
                    DatePickerDialog(context,{_,year,month,day ->
                        start=ZonedDateTime.of(LocalDate.of(year,month+1,day),time.toLocalTime(),time.zone).toInstant().toEpochMilli()
                        changed=true
                    },time.year,time.monthValue-1,time.dayOfMonth).show()
                },Modifier.weight(1.4f)) {Text(time.toInstant().formatTime("d MMM yyyy"))}
                OutlinedButton({
                    TimePickerDialog(context,{_,h,min ->
                        start=time.withHour(h).withMinute(min).withSecond(0).withNano(0).toInstant().toEpochMilli()
                        changed=true
                    },time.hour,time.minute,false).show()
                },Modifier.weight(1f)) {Text(time.toInstant().formatTime("h:mm a"))}
            }
            if(!editing) {
                Heading("Duration")
                DurationStepper("Hours",hours,24) {hours=it;changed=true}
                DurationStepper("Minutes",minutes,59) {minutes=it;changed=true}
            }
            OutlinedTextField(address,{address=it;lat=null;lon=null;changed=true},Modifier.fillMaxWidth(),
                label={Text(ui("Location"))},trailingIcon={
                    IconButton({dialog="map"}) { Icon(Icons.Rounded.LocationOn,"Pick location on map",
                        tint=if(point==null) colors.onSurfaceVariant else colors.primary) }
                })
            if(point!=null) Text("Pin: %.4f, %.4f".format(point.lat,point.lon),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(description,{if(it.codePointCount(0,it.length)<=2000){description=it;changed=true}},
                Modifier.fillMaxWidth(),minLines=4,label={Text(ui("Description"))})
        }
        draft.limitError(editing)?.let { Text(it,Modifier.padding(horizontal=16.dp),color=colors.error) }
        Button({
            if(!editing && point!=null && m.town.duplicates(name,point).isNotEmpty()) dialog="duplicates" else save()
        },Modifier.fillMaxWidth().padding(16.dp),enabled=!m.busy && draft.valid(Instant.now(),editing)) {
            Text(if(editing) "Save changes" else "Create event")
        }
    }
    when(dialog) {
        "discard" -> AlertDialog(onDismissRequest={dialog=""},title={Text(ui("Discard changes?"))},
            dismissButton={TextButton({dialog=""}) {Text(ui("Keep editing"))}},
            confirmButton={TextButton({m.navigator.back()}) {Text(ui("Discard"))}})
        "map" -> VenuePicker(point,address,{dialog=""}) { p,label ->
            lat=p.lat;lon=p.lon;address=label;changed=true;dialog=""
        }
        "duplicates" -> AlertDialog(onDismissRequest={dialog=""},title={Text("Similar events nearby")},
            text={Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Check these listings within 300 m before creating another event.")
                m.town.duplicates(name,point!!).forEach { candidate ->
                    TextButton({dialog="";m.navigator.open("Event",candidate.row)}) {
                        Text(candidate.title+" · "+candidate.start?.formatTime("d MMM yyyy").orEmpty())
                    }
                }
            }},dismissButton={TextButton({dialog=""}) {Text(ui("Back"))}},
            confirmButton={TextButton({save()}) {Text("Create anyway")}})
    }
}

@Composable private fun DurationStepper(label:String,value:Int,max:Int,onChange:(Int)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text("$label: $value",Modifier.weight(1f))
        Row(Modifier.background(colors.surfaceVariant, CircleShape)) {
            IconButton({onChange(value-1)},enabled=value>0) { Icon(Icons.Rounded.Remove,"Decrease $label") }
            IconButton({onChange(value+1)},enabled=value<max) { Icon(Icons.Rounded.Add,"Increase $label") }
        }
    }
}
