package com.c3team21.weave

import android.Manifest.permission.*
import android.content.Context
import android.content.pm.PackageManager
import android.location.*
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import kotlin.coroutines.resume

@Suppress("DEPRECATION","OVERRIDE_DEPRECATION","MissingPermission")
private suspend fun Context.fix():Place?=withTimeoutOrNull(15000L) {
    val manager=getSystemService(LocationManager::class.java)
    val precise=checkSelfPermission(ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
    val providers=manager.getProviders(true).filter { it==LocationManager.NETWORK_PROVIDER ||
        it=="fused" || (precise && it==LocationManager.GPS_PROVIDER) }
    if(providers.isEmpty()) return@withTimeoutOrNull null
    suspendCancellableCoroutine { continuation ->
        val listener=object:LocationListener {
            override fun onLocationChanged(location:Location) {
                if(continuation.isActive) {
                    manager.removeUpdates(this)
                    continuation.resume(Place(location.latitude,location.longitude))
                }
            }
            override fun onProviderEnabled(provider:String) {}
            override fun onProviderDisabled(provider:String) {}
            override fun onStatusChanged(provider:String?,status:Int,extras:android.os.Bundle?) {}
        }
        continuation.invokeOnCancellation { manager.removeUpdates(listener) }
        for(provider in providers) runCatching {
            manager.requestSingleUpdate(provider,listener,Looper.getMainLooper())
        }
    }
}

@Composable fun locate(onError:(String)->Unit,onFound:(Place)->Unit):()->Unit {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val success by rememberUpdatedState(onFound)
    val failure by rememberUpdatedState(onError)
    var locating by remember { mutableStateOf(false) }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if(grants.values.none { it }) failure("Location permission is off. You can still browse events.")
        else scope.launch {
            locating=true
            val point=context.fix()
            locating=false
            if(point==null) failure("Couldn’t get your location. Check location settings and retry.")
            else success(point)
        }
    }
    return { if(!locating) permission.launch(arrayOf(ACCESS_COARSE_LOCATION,ACCESS_FINE_LOCATION)) }
}
