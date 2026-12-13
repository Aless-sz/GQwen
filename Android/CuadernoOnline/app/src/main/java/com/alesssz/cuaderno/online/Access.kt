package com.alesssz.cuaderno.online

import org.json.JSONObject

internal const val COLAB_SCOPE="https://www.googleapis.com/auth/colaboratory"
internal const val DRIVE_SCOPE="https://www.googleapis.com/auth/drive.file"
internal enum class Access(val label:String,val scopes:List<String>){
    BOTH("Colab y Drive",listOf(COLAB_SCOPE,DRIVE_SCOPE)),
    COLAB("Colab",listOf(COLAB_SCOPE)),
    DRIVE("Drive",listOf(DRIVE_SCOPE));
    fun granted(list:List<String>):Set<String> = scopes.filter{it in list}.toSet()
}
internal fun oauthProblem(code:Int?,cancelled:Boolean=false):String{
    val cause=when(code){
        10 -> "Fallo de configuración. Compara el paquete y la firma instalados con el cliente de tipo Android en Google."
        7 -> "Fallo de red. Comprueba tu conexión y vuelve a intentar."
        4 -> "Inicia sesión en tu cuenta de Google en Android y vuelve a intentar."
        5 -> "Cuenta no válida. Revisa la cuenta de Google en el teléfono."
        6 -> "Se requiere completar la autorización de Google."
        8 -> "Error interno en los servicios de Google. Reintenta y verifica Google Play Services."
        15 -> "Google agotó el tiempo de espera. Vuelve a intentar."
        16,12501 -> "No se completó el permiso. Si no cancelaste, revisa el usuario de prueba, la cuenta seleccionada y el registro de la app."
        17 -> "Google no ha permitido iniciar la conexión. Comprueba los servicios de Google y el proyecto."
        12500 -> "Falló el acceso. Comprueba el cliente Android y el usuario de prueba."
        else -> if(cancelled)"El selector volvió sin autorización. Revisa el registro del cliente Android y los usuarios de prueba."
            else "No se recibió autorización. Comprueba el registro y los permisos en Google."
    }
    return "Google · "+(code?.let{"código "+it} ?: "sin código")+"\n"+cause
}
internal fun httpProblem(status:Int,body:String):String {
    val reason=runCatching{
        val err=JSONObject(body).getJSONObject("error")
        val result=err.objects("details").map{it.optString("reason")}.firstOrNull{it.isNotEmpty()}
        result ?: err.optJSONArray("errors")?.optJSONObject(0)?.optString("reason")
    }.getOrNull()
    val why=when(reason){
        "SERVICE_DISABLED","accessNotConfigured" -> "Servicio deshabilitado. Habilita esta API en el proyecto del cliente Android."
        "ACCESS_TOKEN_SCOPE_INSUFFICIENT","insufficientPermissions" -> "Falta el permiso de esta API. Autoriza el servicio en Conexión."
        "ACCESS_NOT_CONFIGURED","ORG_RESTRICTION_VIOLATION","SECURITY_POLICY_VIOLATED" -> "El proyecto o la organización limita el acceso."
        "BILLING_DISABLED" -> "Google requiere revisar facturación. Detente sin activar pagos."
        "rateLimitExceeded","RATE_LIMIT_EXCEEDED","userRateLimitExceeded" -> "Espera antes de repetir. Google limitó las solicitudes."
        else->when(status){
            401 -> "La autorización no es válida o caducó. Renueva el acceso."
            403 -> "Google denegó el acceso. Comprueba los permisos, el proyecto y la API."
            404 -> "Recurso ausente o sesión caducada. Actualiza la lista."
            409 -> "El recurso ya existe. Actualiza antes de continuar."
            429 -> "Google limitó las solicitudes. Espera antes de volver a intentar."
            else -> "El servidor no aceptó la operación. No se repetirá automáticamente."
        }
    }
    return "HTTP "+status+" · "+why
}
