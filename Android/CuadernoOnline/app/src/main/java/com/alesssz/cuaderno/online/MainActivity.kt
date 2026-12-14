package com.alesssz.cuaderno.online

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.*
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.Scope
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val lab by viewModels<Lab>()
    private val authorization by lazy { Identity.getAuthorizationClient(this) }
    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val access=lab.waiting
        lab.sheet="Conexión"
        if(access==null){
            lab.authFailed("Google · Solicitud interrumpida. Vuelve a solicitar acceso.")
        } else {
            try {
                // Play Services can supply a typed failure even with RESULT_CANCELED.
                val response=authorization.getAuthorizationResultFromIntent(result.data)
                if(result.resultCode==RESULT_OK)token(response,access)
                else lab.authFailed(oauthProblem(null,true))
            } catch(e:Exception){failure(e,result.resultCode==RESULT_CANCELED)}
        }
    }
    private fun failure(e:Exception,cancelled:Boolean=false){
        lab.authFailed(oauthProblem((e as? ApiException)?.statusCode,cancelled))
    }
    private fun login(access:Access) {
        if(lab.waiting!=null||lab.working||lab.activeKernel)return
        val code=GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this)
        if(code!=0){
            lab.authFailed("Google Play Services · "+code+" · Revisa si está instalado, habilitado y actualizado.")
            return
        }
        lab.waiting=access
        lab.authStatus="Esperando autorización de "+access.label+"…"
        lab.status=lab.authStatus
        try {
            val request=AuthorizationRequest.builder().setRequestedScopes(access.scopes.map{Scope(it)}).build()
            authorization.authorize(request).addOnCompleteListener { task ->
                lifecycleScope.launch {
                    lifecycle.withStateAtLeast(Lifecycle.State.STARTED){
                        if(lab.waiting==access)try {
                            if(task.isCanceled)lab.authFailed(oauthProblem(null,true))
                            else if(!task.isSuccessful)failure(task.exception ?: IllegalStateException())
                            else {
                                val r=task.result
                                if(r.hasResolution()){
                                    consent.launch(IntentSenderRequest.Builder(requireNotNull(r.pendingIntent)).build())
                                } else token(r,access)
                            }
                        }catch(e:Exception){failure(e)}
                    }
                }
            }
        }catch(e:Exception){failure(e)}
    }
    private fun token(result:AuthorizationResult,access:Access){
        val value=result.accessToken
        val granted=access.granted(result.grantedScopes)
        if(value.isNullOrBlank())lab.authFailed("Google · Selección sin token de acceso. Revisa tu cliente OAuth Android.")
        else if(granted.isEmpty())lab.authFailed("Google · Faltan permisos para "+access.label+". Prueba cada servicio por separado.")
        else lab.authorized(value,granted)
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        if(state!=null&&lab.waiting==null){
            val previous=state.getString("awaiting")
            if(previous!=null)lab.waiting=Access.entries.find{it.name==previous}
        }
        setContent{NotebookScreen(lab,::login)}
    }
    override fun onSaveInstanceState(outState:Bundle){
        outState.putString("awaiting",lab.waiting?.name)
        super.onSaveInstanceState(outState)
    }
    override fun onStart(){super.onStart();lab.foreground(true)}
    override fun onStop(){lab.foreground(false);lab.flush();super.onStop()}
}
