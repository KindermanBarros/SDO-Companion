package com.kinderman.sdo.presentation.login

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

object GoogleIdTokenFetcher {
    suspend fun fetch(activity: Activity): String {
        val resourceId = activity.resources.getIdentifier("default_web_client_id", "string", activity.packageName)
        require(resourceId != 0) { "Configuração do Google Login não encontrada." }
        val option = GetSignInWithGoogleOption.Builder(activity.getString(resourceId)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (e: NoCredentialException) {
            throw IllegalStateException("Nenhuma conta Google disponível neste dispositivo.", e)
        }
        return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }
}
