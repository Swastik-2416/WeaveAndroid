package com.c3team21.weave

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

internal class SessionStore(context:Context) {
    private val preferences=context.getSharedPreferences("session",Context.MODE_PRIVATE)
    private val alias="weave-session-v1"
    val exists get()=preferences.contains("session")

    private fun key():SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun save(refresh:String,email:String) {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val bytes=cipher.doFinal(JSONObject().put("refresh",refresh).put("email",email).toString().toByteArray())
        val value=listOf(cipher.iv,bytes).joinToString(".") {Base64.encodeToString(it,Base64.NO_WRAP)}
        check(preferences.edit().putString("session",value).commit())
    }

    fun read():JSONObject {
        val parts=preferences.getString("session",null)!!.split('.')
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,Base64.decode(parts[0],Base64.DEFAULT)))
        return JSONObject(String(cipher.doFinal(Base64.decode(parts[1],Base64.DEFAULT)),Charsets.UTF_8))
    }

    fun clear() { preferences.edit().clear().commit() }
}
