package com.alesssz.cuaderno.online

import okhttp3.*
import okio.ByteString
import org.json.*
import java.nio.ByteBuffer
import java.time.Instant
import kotlinx.coroutines.*

/** Default Jupyter websocket protocol. Never resend execute_request on disconnect. */
internal class Jupyter(private val api:Api,private val owner:CoroutineScope,private val event:(String,JSONObject)->Unit) {
    var machine="";private set
    var kernel="";private set
    var link:Proxy?=null;private set
    private var channel:WebSocket?=null
    private var renew:Job?=null
    private val session=id()
    private val receipt=ExecutionReceipt()
    private var reconcile:Job?=null
    private var completing=""
    private var ready=false
    private var awaitingRestart=false
    private var generation=0
    val connected get()=ready&&channel!=null
    suspend fun begin(name:String) {
        if(kernel.isNotEmpty())throw RemoteProblem("Cierra primero el kernel de esta app.")
        val p=api.proxy(name)
        val k=api.remote(p,"api/kernels","POST",JSONObject().put("name","python3")).getString("id")
        require(k.matches(Regex("[a-zA-Z0-9_-]+")))
        machine=name;kernel=k
        listen(p)
    }
    suspend fun resumeKnown(name:String,previous:String) {
        if(kernel.isNotEmpty()||!previous.matches(Regex("[a-zA-Z0-9_-]+")))
            throw RemoteProblem("No se puede recuperar este kernel.")
        val p=api.proxy(name)
        val state=api.remote(p,"api/kernels/"+previous)
        if(state.getString("id")!=previous)throw RemoteProblem("El kernel ya no está activo.")
        machine=name;kernel=previous
        listen(p)
    }
    suspend fun reconnect(){
        if(kernel.isEmpty())throw RemoteProblem("Elige una máquina de Google.")
        val p=api.proxy(machine)
        val state=api.remote(p,"api/kernels/"+kernel)
        if(state.getString("id")!=kernel)throw RemoteProblem("El kernel ya no está disponible.")
        listen(p,keepPending=true)
    }
    private fun listen(p:Proxy,keepPending:Boolean=false){
        if(!keepPending)receipt.clear()
        completing="";awaitingRestart=false;reconcile?.cancel()
        val tag=++generation
        channel?.cancel();ready=false;renew?.cancel();link=p
        val base=p.request("api/kernels/"+kernel+"/channels").build()
        val req=base.newBuilder().url(base.url.newBuilder().addQueryParameter("session_id",session).build()).build()
        channel=api.http.newWebSocket(req,object:WebSocketListener(){
            fun deliver(fn:()->Unit){owner.launch{if(generation==tag)fn()}}
            override fun onOpen(ws:WebSocket,r:Response)=deliver{
                ready=true;event("open",JSONObject())
                if(receipt.interrupted)reconcile=owner.launch{reconcilePending(tag)}
                renew=owner.launch{
                    val wait=((p.until.epochSecond-Instant.now().epochSecond)-90).coerceAtLeast(10)
                    delay(wait*1000)
                    try{val newLink=api.proxy(machine);if(tag==generation)link=newLink}catch(e:Exception){if(e !is CancellationException)event("renew",JSONObject())}
                }
            }
            override fun onMessage(ws:WebSocket,text:String){
                if(text.length>12*1024*1024){ws.cancel();return}
                try {val obj=JSONObject(text);deliver{receive(obj)}}catch(e:Exception){ws.cancel()}
            }
            override fun onMessage(ws:WebSocket,bytes:ByteString){
                try{onMessage(ws,unpack(bytes.toByteArray()))}catch(e:Exception){ws.cancel()}
            }
            override fun onFailure(ws:WebSocket,t:Throwable,r:Response?)=deliver{lost(r?.code ?: 0)}
            override fun onClosed(ws:WebSocket,c:Int,reason:String)=deliver{lost(c)}
            override fun onClosing(ws:WebSocket,c:Int,reason:String){ws.close(c,null)}
        })
    }
    fun lost(code:Int){
        generation++;ready=false;receipt.disconnected();completing="";renew?.cancel();reconcile?.cancel();channel?.cancel();channel=null
        event("lost",JSONObject().put("code",code))
    }
    private suspend fun reconcilePending(tag:Int){
        // A reconnected server may replay buffered messages. Keep the original
        // parent ID; only a confirmed idle state may terminate an incomplete trace.
        delay(3500)
        while(generation==tag&&connected&&receipt.pending.isNotEmpty()){
            try{
                val state=api.remote(fresh(),"api/kernels/"+kernel)
                if(generation!=tag||receipt.pending.isEmpty())return
                if(state.optString("id")==kernel&&state.optString("execution_state")=="idle"){
                    delay(2500)
                    if(generation==tag&&connected&&receipt.closeUncertain())
                        event("uncertain",JSONObject())
                    return
                }
            }catch(e:Exception){if(e is CancellationException)throw e}
            delay(5000)
        }
    }
    private fun send(type:String,body:JSONObject):String{
        if(!connected||receipt.pending.isNotEmpty())throw RemoteProblem("El kernel no está disponible o ya está ejecutando código.")
        val msg=id()
        val header=JSONObject().put("msg_id",msg).put("msg_type",type).put("session",session).put("version","5.3")
            .put("date",Instant.now().toString()).put("username","cuaderno")
        val packet=JSONObject().put("header",header).put("parent_header",JSONObject()).put("metadata",JSONObject())
            .put("channel","shell").put("content",body).put("buffers",JSONArray())
        if(channel?.send(packet.toString())!=true)throw RemoteProblem("El canal se cerró. Comprueba la sesión.")
        return msg
    }
    fun run(code:String){
        val spec=JSONObject().put("code",code).put("silent",false).put("store_history",true)
            .put("user_expressions",JSONObject()).put("allow_stdin",false).put("stop_on_error",true)
        receipt.begin(send("execute_request",spec))
    }
    fun complete(code:String,at:Int){completing=send("complete_request",JSONObject().put("code",code).put("cursor_pos",at))}
    private fun receive(obj:JSONObject) {
        val mid=obj.optJSONObject("parent_header")?.optString("msg_id")?:return
        val type=obj.optJSONObject("header")?.optString("msg_type")?:return
        val c=obj.optJSONObject("content")?:return
        if(mid.isBlank()||awaitingRestart)return
        if(mid==completing&&type=="complete_reply"){completing="";event(type,c);return}
        if(!receipt.accept(mid,obj.optJSONObject("header")?.optString("msg_id").orEmpty()))return
        when(type){
            "execute_reply"->{receipt.replied(c.optString("status")=="ok");event(type,c)}
            "status"->if(c.optString("execution_state")=="idle")receipt.idle()
            "error"->{receipt.failed();event(type,c)}
            "stream","execute_input","execute_result","display_data","clear_output","update_display_data"->event(type,c)
            "input_request","colab_request"->event("needs_ui",JSONObject())
        }
        receipt.completion()?.let{reconcile?.cancel();event(it,JSONObject())}
    }
    suspend fun fresh():Proxy {
        val current=link?:throw RemoteProblem("No hay un entorno activo.")
        if(Instant.now().plusSeconds(50).isBefore(current.until))return current
        val p=api.proxy(machine);link=p;return p
    }
    suspend fun interrupt(){if(receipt.pending.isNotEmpty())api.remote(fresh(),"api/kernels/"+kernel+"/interrupt","POST")}
    suspend fun restart(){
        awaitingRestart=true
        try{api.remote(fresh(),"api/kernels/"+kernel+"/restart","POST")}
        catch(e:Exception){lost(0);throw e}
        detach()
        try{reconnect()}catch(e:Exception){lost(0);throw e}
    }
    suspend fun closeKernel(){
        if(kernel.isNotEmpty())api.remote(fresh(),"api/kernels/"+kernel,"DELETE")
        detach();kernel="";machine="";link=null
    }
    fun detach(){generation++;renew?.cancel();reconcile?.cancel();channel?.close(1000,null);channel=null;ready=false;receipt.clear();completing=""}
    companion object{
        fun unpack(bytes:ByteArray):String{
            require(bytes.size in 9..12582912)
            val b=ByteBuffer.wrap(bytes)
            val count=b.int
            require(count in 1..1024)
            val start=b.int;val end=if(count>1)b.int else bytes.size
            require(start>=(count+1)*4&&end in (start+1)..bytes.size)
            return String(bytes,start,end-start,Charsets.UTF_8)
        }
    }
}
