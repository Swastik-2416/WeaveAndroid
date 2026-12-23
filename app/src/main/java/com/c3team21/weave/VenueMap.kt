package com.c3team21.weave

import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import java.io.File
import java.util.Locale

private fun map(context:Context,initial:Place?,interactive:Boolean):MapView {
    val config=Configuration.getInstance()
    config.userAgentValue="${context.packageName}/${BuildConfig.VERSION_NAME}"
    config.osmdroidBasePath=File(context.cacheDir,"map")
    config.osmdroidTileCache=File(config.osmdroidBasePath,"tiles")
    return MapView(context).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(interactive)
        zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
        controller.setZoom(if(initial==null) 4.0 else 15.0)
        val center=initial ?: Place(22.57,79.4)
        controller.setCenter(GeoPoint(center.lat,center.lon))
    }
}

@Composable private fun MapCanvas(view:MapView,modifier:Modifier,interactive:Boolean,centerPin:Boolean=true) {
    val context=LocalContext.current
    Box(modifier.clip(RoundedCornerShape(16.dp))) {
        AndroidView(factory={view},modifier=Modifier.fillMaxSize())
        if(!interactive) Box(Modifier.matchParentSize().clickable { })
        if(centerPin) Icon(Icons.Rounded.LocationOn,"Selected venue",Modifier.align(Alignment.Center).size(42.dp).offset(y=(-19).dp),tint=Color(0xffc33a14))
        Text("© OpenStreetMap contributors",Modifier.align(Alignment.BottomEnd).background(Color.White.copy(.9f))
            .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/copyright"))) } }
            .padding(horizontal=5.dp),color=Color.Black,fontSize=11.sp)
    }
    DisposableEffect(view) { view.onResume(); onDispose { view.onPause();view.onDetach() } }
}

@Composable fun VenuePreview(point:Place) {
    val context=LocalContext.current
    val view=remember(context,point) { map(context,point,false) }
    MapCanvas(view,Modifier.fillMaxWidth().height(140.dp),false)
}

@Suppress("DEPRECATION")
@Composable fun VenuePicker(initial:Place?,address:String,close:()->Unit,choose:(Place,String)->Unit) {
    val context=LocalContext.current
    val view=remember { map(context,initial,true) }
    val scope=rememberCoroutineScope()
    var query by remember { mutableStateOf(address) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun center(p:Place) {
        view.controller.setZoom(16.0)
        view.controller.setCenter(GeoPoint(p.lat,p.lon))
        error=""
    }
    val locate=locate({error=it}) { center(it) }
    Dialog(close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=colors.background) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    IconButton(close) { Icon(Icons.Rounded.Close,"Cancel") }
                    Heading("Pick location")
                    Spacer(Modifier.weight(1f))
                    IconButton(locate) { Icon(Icons.Rounded.MyLocation,"My location") }
                }
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text("Find an address")},
                    trailingIcon={IconButton({
                        scope.launch {
                            busy=true
                            val hit=withContext(Dispatchers.IO) {
                                runCatching { Geocoder(context).getFromLocationName(query.trim(),1)?.firstOrNull() }.getOrNull()
                            }
                            busy=false
                            if(hit==null) error="Address not found. Move the map to place the pin."
                            else center(Place(hit.latitude,hit.longitude))
                        }
                    },enabled=query.isNotBlank() && !busy) { Icon(Icons.Rounded.Search,"Find address") }})
                if(error.isNotBlank()) Text(error,color=colors.error)
                MapCanvas(view,Modifier.fillMaxWidth().weight(1f),true)
                Text("Move the map to position the pin.",color=colors.onSurfaceVariant)
                Button({
                    val p=Place(view.mapCenter.latitude,view.mapCenter.longitude)
                    scope.launch {
                        busy=true
                        val label=withContext(Dispatchers.IO) {
                            runCatching { Geocoder(context).getFromLocation(p.lat,p.lon,1)?.firstOrNull()?.getAddressLine(0) }.getOrNull()
                        }
                        busy=false
                        choose(p,label ?: String.format(Locale.US,"%.5f, %.5f",p.lat,p.lon))
                    }
                },Modifier.fillMaxWidth(),enabled=!busy) {Text(if(busy) "Finding address…" else "Confirm location")}
            }
        }
    }
}

@Composable fun PodMap(pods:List<org.json.JSONObject>,open:(org.json.JSONObject)->Unit) {
    val context=LocalContext.current
    val positions=pods.map {it.id to it.place()!!}
    val current by rememberUpdatedState(pods)
    key(positions) {
        val view=remember {
            map(context,positions.first().second,true).apply {
                val points=positions.map { (id,p) ->
                    val point=GeoPoint(p.lat,p.lon)
                    val pin=org.osmdroid.views.overlay.Marker(this)
                    pin.position=point
                    pin.setAnchor(.5f,1f)
                    pin.setOnMarkerClickListener {_,_ -> current.find {it.id==id}?.let(open);true}
                    overlays.add(pin)
                    point
                }
                if(points.size>1) post {zoomToBoundingBox(org.osmdroid.util.BoundingBox.fromGeoPoints(points),false,80)}
            }
        }
        MapCanvas(view,Modifier.fillMaxWidth().height(310.dp),true,false)
    }
}
