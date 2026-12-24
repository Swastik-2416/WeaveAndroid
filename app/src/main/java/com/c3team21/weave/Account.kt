package com.c3team21.weave

import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.temporal.ChronoUnit

internal fun validHandle(value:String)=value.length in 3..30 &&
    value.matches(Regex("[a-z0-9]+(?:[._][a-z0-9]+)*"))

internal fun handleChangesLeft(history:List<String>,now:Instant)=
    (2-history.count { it.instant()?.isAfter(now.minus(30,ChronoUnit.DAYS))!=false }).coerceAtLeast(0)

internal fun passwordRules(current:String,next:String,repeat:String)=listOf(
    next.codePointCount(0,next.length)>=8,next.any { it in 'A'..'Z' },next.any { it in '0'..'9' },
    next.any { it in "!@#$%^&*()_+-=[]{};':\"\\|,.<>/?" },
    next.isNotEmpty() && next!=current,next.isNotEmpty() && next==repeat
)

@Composable internal fun Username(page:Page,m:WeaveModel,modifier:Modifier) {
    val current=m["viewer"].singleOrNull()?.field("username").orEmpty()
    var value by rememberSaveable { mutableStateOf(current) }
    var retry by remember { mutableIntStateOf(0) }
    var history by remember { mutableStateOf<List<String>?>(null) }
    var available by remember(value) { mutableStateOf<Boolean?>(null) }
    var failed by remember { mutableStateOf(false) }
    val remaining=history?.let { handleChangesLeft(it,Instant.now()) }
    val checkable=validHandle(value) && !value.equals(current,true)
    LaunchedEffect(value,retry) {
        failed=false
        try {
            if(history==null) history=m.usernameHistory()
            if(checkable) {
                delay(400)
                available=m.availableUsername(value)
            }
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { failed=true }
    }
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text(ui("You can change your username twice every 30 days."),style=MaterialTheme.typography.bodyLarge)
        if(remaining!=null) Text("$remaining / 2 changes left",color=colors.primary)
        if(remaining==0) history?.mapNotNull { it.instant() }?.sortedDescending()?.getOrNull(1)?.let {
            Text("Next change: "+it.plus(30,ChronoUnit.DAYS).formatTime("d MMM yyyy"),color=colors.onSurfaceVariant)
        }
        OutlinedTextField(value,{value=it.trim().lowercase()},Modifier.fillMaxWidth(),singleLine=true,
            enabled=!m.busy && remaining!=0,label={Text(ui("Username"))},prefix={Text("@")},
            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Ascii,autoCorrectEnabled=false),
            isError=!validHandle(value) || available==false,
            supportingText={Text(when {
                !checkable -> "${value.length}/30"
                available==true -> ui("Username is available")
                available==false -> ui("Username is taken")
                failed -> "Check failed"
                else -> "Checking availability…"
            })})
        Text(stringResource(R.string.account_handle_rules),
            color=colors.onSurfaceVariant)
        if(failed) TextButton({retry++}) {Text("Retry")}
        Button({m.changeUsername(page,value)},Modifier.fillMaxWidth(),
            enabled=!m.busy && checkable && available==true && (remaining ?: 0)>0) { Text(ui("Save username")) }
    }
}

@Composable private fun PasswordField(label:String,value:String,enabled:Boolean,update:(String)->Unit) {
    var reveal by remember { mutableStateOf(false) }
    OutlinedTextField(value,update,Modifier.fillMaxWidth(),enabled=enabled,singleLine=true,label={Text(ui(label))},
        visualTransformation=if(reveal) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,autoCorrectEnabled=false),
        trailingIcon={IconButton({reveal=!reveal}) {
            Icon(if(reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,if(reveal) "Hide password" else "Show password")
        }})
}

@Composable internal fun Security(page:Page,m:WeaveModel,modifier:Modifier) {
    val deleting=page.title=="Delete account"
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val rules=passwordRules(current,next,repeat)
    BackHandler(m.busy) {}
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp)) {
        if(deleting) {
            Text(ui("This action is permanent"),style=MaterialTheme.typography.titleLarge,color=colors.error)
            Text(stringResource(R.string.account_details),style=MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.account_removed))
            Text(ui("What stays"),style=MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.account_retained))
            Text(stringResource(R.string.account_timing),color=colors.onSurfaceVariant)
            Text(stringResource(R.string.account_verify))
        }
        PasswordField("Current password",current,!m.busy) {current=it}
        if(!deleting) {
            PasswordField("New password",next,!m.busy) {next=it}
            PasswordField("Confirm new password",repeat,!m.busy) {repeat=it}
            listOf("At least 8 characters","One uppercase letter","One number","One special character",
                "Different from current password","Passwords match").forEachIndexed { index,label ->
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Icon(if(rules[index]) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        if(rules[index]) "Met" else "Required",Modifier.size(20.dp),tint=if(rules[index]) colors.primary else colors.onSurfaceVariant)
                    Text(ui(label),style=MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Button({
            if(deleting) m.verifyDeletion(page,current) {current="";confirm=true}
            else m.changePassword(page,current,next,repeat)
        },Modifier.fillMaxWidth(),enabled=!m.busy && current.isNotBlank() && (deleting || rules.all {it}),
            colors=if(deleting) ButtonDefaults.buttonColors(containerColor=colors.error,contentColor=colors.onError) else ButtonDefaults.buttonColors()) {
            Text(ui(if(deleting) "Verify and continue" else "Update password"))
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text(ui("Permanently delete your account?"))},
        text={Text(stringResource(R.string.account_confirm))},
        confirmButton={TextButton({confirm=false;m.deleteAccount(page)}) {Text(ui("Delete account"),color=colors.error)}},
        dismissButton={TextButton({confirm=false}) {Text(ui("Cancel"))}})
}
