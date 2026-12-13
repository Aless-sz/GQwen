package com.alesssz.cuaderno.online

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.api.Scope
import com.google.android.gms.common.api.ApiException

class MainActivity : ComponentActivity() {
    private var pending = false
    private var status by mutableStateOf("Sin sesión")
    private val authorization by lazy { Identity.getAuthorizationClient(this) }
    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        pending = false
        if (result.resultCode != RESULT_OK || result.data == null) status = "Autorización cancelada"
        else try { token(authorization.getAuthorizationResultFromIntent(result.data)) }
        catch(e:Exception){ failure(e) }
    }
    private fun failure(e:Exception) {
        pending = false
        status = "Google no autorizó la conexión (" + ((e as? ApiException)?.statusCode ?: "sin respuesta") + "). Comprueba el registro OAuth de esta APK y los servicios de Google."
    }
    private fun login() {
        if (pending) return
        pending = true
        status = "Esperando autorización de Google…"
        try {
            val request = AuthorizationRequest.builder().setRequestedScopes(listOf("colaboratory","drive.file").map { Scope("https://www.googleapis.com/auth/" + it) }).build()
            authorization.authorize(request).addOnSuccessListener(this) { r ->
                pending = false
                try {
                    if(r.hasResolution()) {
                        consent.launch(IntentSenderRequest.Builder(requireNotNull(r.pendingIntent)).build())
                    } else token(r)
                } catch(e:Exception){failure(e)}
            }.addOnFailureListener(this, ::failure)
        } catch(e:Exception){failure(e)}
    }
    private fun token(result:AuthorizationResult) {
        status = if(result.accessToken.isNullOrBlank()) "Sin autorización" else "Google autorizó la solicitud. Falta verificar Colab."
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme=darkColorScheme()) {
            Surface(modifier=Modifier.fillMaxSize()) {
                Column(Modifier.safeDrawingPadding().padding(20.dp)) {
                    Text("Cuaderno Online",style=MaterialTheme.typography.headlineMedium)
                    Text(status,Modifier.padding(vertical=16.dp))
                    Button(onClick=::login) { Text("Continuar con Google") }
                }
            }
        } }
    }
}
