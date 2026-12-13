package com.alesssz.cuaderno.online

import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*
import java.io.*
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.time.Instant

class RemoteProblem(val detail:String):Exception(detail)
internal val jsonMime="application/json; charset=utf-8".toMediaType()
internal fun id()=UUID.randomUUID().toString()
internal fun JSONObject.objects(name:String):List<JSONObject> {
    val arr=optJSONArray(name) ?: return emptyList()
    return List(arr.length()){arr.getJSONObject(it)}
}
internal fun InputStream.limited(max:Int=16*1024*1024):ByteArray {
    val b=ByteArrayOutputStream()
    val chunk=ByteArray(65536)
    while(true) {
        val n=read(chunk)
        if(n<0)break
        if(b.size()+n>max)throw RemoteProblem("Respuesta demasiado grande. Abre una copia menor de 16 MiB.")
        b.write(chunk,0,n)
    }
    return b.toByteArray()
}
internal fun Throwable.explain():String=when(this){
    is RemoteProblem->detail
    is java.net.SocketTimeoutException->"Se agotó el tiempo. Comprueba la sesión antes de repetir la operación."
    is IOException->"Fallo de red o archivo. Verifica el acceso y la conexión."
    is JSONException->"Los datos recibidos están incompletos o no tienen el formato esperado."
    else->"No se pudo completar la acción. El borrador se conserva."
}
data class Machine(val name:String,val label:String)
data class Spec(val key:JSONObject,val allowed:Boolean) {
    val label:String get()=when(key.optString("variant")){
        "VARIANT_CPU"->"CPU"
        "VARIANT_GPU"->"GPU · "+key.optString("accelerator")
        "VARIANT_TPU"->"TPU · "+key.optString("accelerator")
        else->"Otro"
    }+(if(key.optString("shape")=="SHAPE_HIGHMEM")" · RAM alta" else " · RAM estándar")
}
data class Doc(val name:String,val ref:String,val folder:Boolean=false)
data class Account(val tier:String,val machines:List<Machine>,val specs:List<Spec>)
internal class Proxy(val base:HttpUrl,val ticket:String,val until:Instant) {
    fun request(route:String):Request.Builder {
        if(!safePath(route))throw RemoteProblem("Ruta remota no válida.")
        val u=base.newBuilder().addPathSegments(route).build()
        return Request.Builder().url(u).header("X-Colab-Runtime-Proxy-Token",ticket)
    }
    companion object {
        fun safePath(p:String)=p.isNotBlank() && p.length<1500 && p.split('/').all{it.isNotEmpty() && it!="." && it!=".." && !it.contains('\\') && !it.any { c->c.code<32 }}
        fun from(json:JSONObject):Proxy {
            val endpoint=json.getString("url").toHttpUrl()
            val ticket=json.getString("token")
            if(!endpoint.isHttps||endpoint.username.isNotEmpty()||endpoint.password.isNotEmpty()||
               endpoint.query!=null||endpoint.port!=443||endpoint.fragment!=null||ticket.isBlank())throw RemoteProblem("Google no devolvió una dirección de sesión segura.")
            return Proxy(endpoint,ticket,Instant.parse(json.getString("expireTime")))
        }
    }
}
class Api(private val credential:String) {
    internal val http=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .connectTimeout(15,TimeUnit.SECONDS).readTimeout(45,TimeUnit.SECONDS).pingInterval(25,TimeUnit.SECONDS).build()
    private fun request(url:HttpUrl):Request.Builder {
        require(url.isHttps && url.host in listOf("colaboratory.googleapis.com","www.googleapis.com"))
        return Request.Builder().url(url).header("Authorization","Bearer "+credential)
    }
    private suspend fun raw(b:Request.Builder):String=withContext(Dispatchers.IO) {
        http.newCall(b.build()).execute().use { r->
            if(!r.isSuccessful)throw RemoteProblem(when(r.code){
                401->"La autorización caducó. Vuelve a conectar con Google."
                403->"Google denegó el acceso. Revisa el cliente OAuth, los permisos y las API habilitadas."
                404->"Recurso ausente o sesión caducada. Actualiza la lista."
                409->"El recurso ya existe. Actualiza antes de continuar."
                429->"Google limitó las solicitudes. Espera antes de volver a intentar."
                else->"El servidor devolvió HTTP "+r.code+". No se repetirá la solicitud automáticamente."
            })
            r.body?.byteStream()?.use{it.limited().toString(Charsets.UTF_8)}.orEmpty()
        }
    }
    private suspend fun rest(route:String,body:JSONObject?=null):JSONObject {
        val b=request(("https://colaboratory.googleapis.com/"+route).toHttpUrl())
        if(body!=null)b.post(body.toString().toRequestBody(jsonMime))
        return JSONObject(raw(b))
    }
    private fun runtimeId(name:String):String {
        require(Regex("runtimes/[a-zA-Z0-9._-]+").matches(name)&&!name.endsWith("..")&&!name.endsWith("/."))
        return name
    }
    suspend fun account():Account {
        val tier=rest("v1beta/subscription").getString("tier").removePrefix("SUBSCRIPTION_TIER_").replace('_',' ')
        val specs=rest("v1beta/runtimespecs").objects("runtimeSpecs").map{Spec(it.getJSONObject("key"),it.optBoolean("eligible"))}
        val active=rest("v1beta/runtimes").objects("runtimes").map{Machine(runtimeId(it.getString("name")),Spec(it.getJSONObject("runtimeSpec"),true).label)}
        return Account(tier,active,specs)
    }
    suspend fun allocate(spec:Spec):String {
        if(!spec.allowed)throw RemoteProblem("Google no habilitó ese perfil.")
        val key=id()
        var op=rest("v1beta/runtimes?requestId="+key+"&runtimeId=cuaderno-"+key,JSONObject().put("runtimeSpec",spec.key))
        repeat(75){
            if(op.optBoolean("done")){
                if(op.has("error"))throw RemoteProblem("Google no asignó la máquina. Revisa capacidad, unidades y permisos.")
                return runtimeId(op.getJSONObject("response").getString("name"))
            }
            val path=op.getString("name")
            require(Regex("operations/[a-zA-Z0-9_/-]+").matches(path))
            delay(2400)
            op=rest("v1/"+path)
        }
        throw RemoteProblem("La solicitud podría seguir activa. Consulta las sesiones antes de crear otra.")
    }
    suspend fun release(name:String) {
        if(!name.matches(Regex("runtimes/cuaderno-[a-f0-9-]{36}"))) throw RemoteProblem("Solo se pueden liberar las máquinas creadas desde Cuaderno.")
        raw(request(("https://colaboratory.googleapis.com/v1beta/"+runtimeId(name)).toHttpUrl()).delete())
    }
    internal suspend fun proxy(name:String):Proxy =
        Proxy.from(rest("v1beta/"+runtimeId(name)).getJSONObject("connectionInfo"))
    internal suspend fun remote(p:Proxy,path:String,method:String="GET",obj:JSONObject?=null):JSONObject {
        val req=p.request(path)
        if(method!="GET")req.method(method,if(method=="DELETE")null else (obj?.toString()?:"").toRequestBody(jsonMime))
        val value=raw(req)
        return if(value.isBlank())JSONObject() else JSONObject(value)
    }
    internal suspend fun files(p:Proxy,dir:String)=remote(p,listOf("api/contents",dir).filter{it.isNotBlank()}.joinToString("/")).objects("content")
        .filter{Proxy.safePath(it.optString("path"))}.map{Doc(it.getString("name"),it.getString("path"),it.optString("type")=="directory")}.sortedBy{!it.folder}
    internal suspend fun getRemote(p:Proxy,item:Doc):String=remote(p,"api/contents/"+item.ref).get("content").toString()
    internal suspend fun putRemote(p:Proxy,dir:String,notebook:String):String {
        val name="cuaderno-"+id()+".ipynb"
        remote(p,listOf("api/contents",dir,name).filter{it.isNotBlank()}.joinToString("/"),"PUT",JSONObject().put("type","notebook").put("format","json").put("content",JSONObject(notebook)))
        return name
    }
    private val drive="https://www.googleapis.com/drive/v3/files"
    suspend fun documents():List<Doc>{
        val docs=mutableListOf<Doc>();var page=""
        repeat(10){
            val u=drive.toHttpUrl().newBuilder().addQueryParameter("q","trashed = false and (name contains '.ipynb' or mimeType = 'application/vnd.google.colaboratory')")
                .addQueryParameter("fields","files(id,name),nextPageToken").addQueryParameter("pageSize","100").addQueryParameter("orderBy","modifiedTime desc")
            if(page.isNotEmpty())u.addQueryParameter("pageToken",page)
            val result=JSONObject(raw(request(u.build())))
            docs+=result.objects("files").map{Doc(it.getString("name"),it.getString("id"))}
            page=result.optString("nextPageToken");if(page.isEmpty())return docs
        }
        return docs
    }
    suspend fun download(doc:Doc):String {
        require(doc.ref.matches(Regex("[a-zA-Z0-9_-]+")))
        return raw(request((drive+"/"+doc.ref+"?alt=media").toHttpUrl()))
    }
    suspend fun createCopy(name:String,data:String):String {
        val mime="application/vnd.google.colaboratory"
        val meta=JSONObject().put("name",name.removeSuffix(".ipynb")+"-copia.ipynb").put("mimeType",mime)
        val body=MultipartBody.Builder().setType("multipart/related".toMediaType())
            .addPart(meta.toString().toRequestBody(jsonMime)).addPart(data.toByteArray().toRequestBody(mime.toMediaType())).build()
        return JSONObject(raw(request("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name".toHttpUrl()).post(body))).getString("name")
    }
    fun close(){http.dispatcher.cancelAll();http.connectionPool.evictAll()}
}
