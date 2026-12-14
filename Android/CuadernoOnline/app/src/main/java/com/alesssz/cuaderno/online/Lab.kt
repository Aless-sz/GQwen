package com.alesssz.cuaderno.online

import android.app.Application
import android.net.Uri
import android.util.AtomicFile
import androidx.lifecycle.*
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import java.io.*
import org.json.*
import kotlin.collections.ArrayDeque

internal class Lab(private val app:Application): AndroidViewModel(app) {
    val prefs=app.getSharedPreferences("ui",0)
    var theme by mutableIntStateOf(prefs.getInt("theme",0))
    var font by mutableIntStateOf(prefs.getInt("font",14))
    var numbers by mutableStateOf(prefs.getBoolean("lines",true))
    var wrap by mutableStateOf(prefs.getBoolean("wrap",true))
    var sheet by mutableStateOf("")
    var question by mutableStateOf("")
    private var confirmed:(()->Unit)?=null
    var status by mutableStateOf("Sin sesión")
    var saving by mutableStateOf("Abriendo…")
    var working by mutableStateOf(false)
    var ready by mutableStateOf(false)
    var title by mutableStateOf("Sin título")
    var book by mutableStateOf(Book.blank())
    var version by mutableIntStateOf(0)
    var selected by mutableIntStateOf(0)
    var scroll by mutableIntStateOf(0)
    private var history=History()
    private var edit=-1
    private var lastEdit=0L
    private val folder=File(app.noBackupFilesDir,"drafts").apply{mkdirs()}
    private val draft=AtomicFile(File(folder,"current.json"))
    private var saveJob:Job?=null
    private var changing by mutableStateOf(false)
    private val writer=Dispatchers.IO.limitedParallelism(1)
    var live by mutableStateOf(false)
    var reconnecting by mutableStateOf(false);private set
    private var foreground=false
    private var retryJob:Job?=null
    var running by mutableIntStateOf(-1)
    var account by mutableStateOf<Account?>(null)
    var docs by mutableStateOf<List<Doc>?>(null)
    var remote by mutableStateOf<List<Doc>?>(null)
    var dir by mutableStateOf("")
    var activeKernel by mutableStateOf(false)
    var authorized by mutableStateOf(false)
    var waiting by mutableStateOf<Access?>(null)
    var authStatus by mutableStateOf("")
    var colabStatus by mutableStateOf("")
    var driveStatus by mutableStateOf("")
    private var grants=emptySet<String>()
    val colabOK get()=account!=null
    val driveOK get()=docs!=null
    fun authFailed(reason:String){
        authStatus=(waiting?.let{it.label+" · "} ?: "")+reason
        status=authStatus
        waiting=null;sheet="Conexión"
    }
    fun identity():String{
        val cert=runCatching{
            val signatures=app.packageManager.getPackageInfo(app.packageName,android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners
            val bytes=requireNotNull(signatures?.firstOrNull()).toByteArray()
            java.security.MessageDigest.getInstance("SHA-1").digest(bytes).joinToString(":"){v->"%02X".format(v.toInt() and 255)}
        }.getOrDefault("No disponible")
        return "Cuaderno Online 0.2.2\n"+app.packageName+"\nSHA-1\n"+cert
    }
    var mountedNotice by mutableStateOf("")
    var matches by mutableStateOf<List<String>>(emptyList())
    private var api:Api?=null
    private var jp:Jupyter?=null
    private var lastCompletion=""
    private var completeCell=-1
    private var completionRange=0..0
    private var seq=kotlin.collections.ArrayDeque<Int>()
    private var outputSize=0L
    private val created=mutableSetOf<String>()
    val editable get()=ready&&!changing&&running<0
    private fun google()=api?:throw RemoteProblem("Autoriza primero tu cuenta de Google.")
    private fun channel()=jp?.takeIf{it.connected}?:throw RemoteProblem("Conecta un entorno de Colab antes de ejecutar.")
    fun confirm(message:String,action:()->Unit){question=message;confirmed=action}
    fun closeQuestion(yes:Boolean){val a=confirmed;question="";confirmed=null;if(yes)a?.invoke()}
    fun moveTo(i:Int){selected=i.coerceIn(0,(book.size-1).coerceAtLeast(0));scroll++}
    private fun task(start:String,block:suspend ()->Unit){
        if(working){status="Espera a que termine la operación actual.";return}
        working=true;status=start
        viewModelScope.launch{
            try{block()}catch(e:Exception){if(e is CancellationException)throw e;status=e.explain()}
            finally{working=false}
        }
    }
    private fun guarded(fn:()->Unit){try{fn()}catch(e:Exception){status=e.explain()}}
    init {
        viewModelScope.launch {
            val result=runCatching { withContext(writer){
                if(!draft.baseFile.exists()&&!File(folder,"current.json.bak").exists())null
                else JSONObject(draft.openRead().use{it.limited(24*1024*1024).toString(Charsets.UTF_8)}).let{
                    it.getString("title") to Book.read(it.getJSONObject("book").toString())
                }
            }}
            if(result.isFailure){
                saving="Borrador dañado"
                status="Se conservó la copia local. Abre otro archivo para continuar."
            } else {
                result.getOrNull()?.let{title=it.first;book=it.second}
                saving=if(result.getOrNull()!=null)"Restaurado" else "Nuevo"
                ready=true
            }
        }
    }
    private fun envelope()=JSONObject().put("title",title).put("book",book.root).toString()
    private suspend fun save(text:String)=withContext(writer){
        val bytes=text.toByteArray()
        if(bytes.size>24*1024*1024)throw RemoteProblem("Borrador demasiado grande. Exporta sin resultados.")
        val stream=draft.startWrite()
        try{stream.write(bytes);draft.finishWrite(stream)}catch(e:Exception){draft.failWrite(stream);throw e}
    }
    fun changed(){
        version++;saving="Editando"
        saveJob?.cancel()
        saveJob=viewModelScope.launch{delay(650);flush()}
    }
    fun flush(){
        if(!ready||changing)return
        val stamp=version
        val text=envelope()
        viewModelScope.launch{
            try{save(text);if(stamp==version)saving="Guardado aquí"}
            catch(e:Exception){if(e !is CancellationException){saving="Sin guardar";status=e.explain()}}
        }
    }
    private fun replaceBook(name:String,loader:suspend ()->Book){
        if(running>=0)return
        task("Abriendo…"){
            changing=true;sheet=""
            try{
                val next=withContext(Dispatchers.IO){loader()}
                saveJob?.cancel()
                withContext(writer){
                    if(draft.baseFile.exists()){
                        val previous=AtomicFile(File(folder,"previous.json"))
                        val dst=previous.startWrite()
                        try{draft.openRead().use{it.copyTo(dst)};previous.finishWrite(dst)}
                        catch(e:Exception){previous.failWrite(dst);throw e}
                    }
                }
                title=name.take(110).removeSuffix(".ipynb");book=next;edit=-1;history=History();ready=true
                moveTo(0);changed();status="Cuaderno abierto. Revisa las celdas antes de ejecutar."
            }finally{changing=false}
        }
    }
    fun restore()=replaceBook("Recuperado"){
        val old=AtomicFile(File(folder,"previous.json")).openRead().use{it.limited(24*1024*1024).toString(Charsets.UTF_8)}
        Book.read(JSONObject(old).getJSONObject("book").toString())
    }
    fun blank()=replaceBook("Sin título"){Book.blank()}
    fun open(uri:Uri)=replaceBook("Importado"){
        val text=app.contentResolver.openInputStream(uri)?.use{it.limited().toString(Charsets.UTF_8)}?:throw IOException()
        Book.read(text)
    }
    fun export(uri:Uri,clean:Boolean)=task("Exportando…"){
        val value=book.json(clean)
        withContext(Dispatchers.IO){
            app.contentResolver.openOutputStream(uri,"wt")?.use{it.write(value.toByteArray())}?:throw IOException()
        }
        status="Copia IPYNB exportada";sheet=""
    }
    fun rename(name:String){if(editable){title=name.trim().take(100).ifEmpty{"Sin título"};changed()}}
    fun update(i:Int,s:String){
        if(!editable||i !in 0 until book.size||s==book.source(i))return
        if(s.length>Book.MAX_SOURCE){status="Máximo de un millón de caracteres por celda.";return}
        val t=android.os.SystemClock.elapsedRealtime()
        if(i!=edit||t-lastEdit>950)history.record(book)
        lastEdit=t;edit=i;selected=i;book.set(i,s);changed()
    }
    fun action(fn:()->Unit){
        if(!editable)return
        guarded {history.record(book);edit=-1;fn();changed()}
    }
    fun add(type:String,text:String="")=action{
        val i=(selected+1).coerceAtMost(book.size)
        book.insert(i,type,text);moveTo(i);sheet=""
    }
    fun shift(i:Int,step:Int)=action{val j=i+step;if(j in 0 until book.size){book.swap(i,j);moveTo(j)}}
    fun remove(i:Int)=action{book.cells.remove(i);moveTo(i)}
    fun step(back:Boolean){
        if(!editable)return
        history.step(book,back)?.let { book=it;edit=-1;moveTo(selected);changed() }?:run{status="Sin cambios disponibles"}
    }
    fun find(q:String,r:String?){
        if(q.isEmpty()||!editable)return
        val list=(0 until book.size).filter{book.source(it).contains(q,true)}
        if(list.isEmpty()){status="Sin coincidencias";return}
        if(r!=null) {
            var added=0L
            val changes=linkedMapOf<Int,String>()
            for(i in list){
                val old=book.source(i)
                val hits=Regex(Regex.escape(q),RegexOption.IGNORE_CASE).findAll(old).count()
                val extra=(r.length-q.length).toLong()*hits
                added+=extra.coerceAtLeast(0)
                if(extra+old.length>Book.MAX_SOURCE||added>2_000_000){status="Demasiado texto para reemplazar.";return}
                changes[i]=old.replace(q,r,true)
            }
            action{changes.forEach{(i,s)->book.set(i,s)}}
        }
        moveTo(list.firstOrNull{it>selected}?:list.first());status="Coincidencias en "+list.size+" celdas";sheet=""
    }
    fun authorized(token:String,allowed:Set<String>){
        waiting=null;sheet="Conexión"
        if(working||activeKernel){authFailed("Espera a que termine la operación o cierra el kernel antes de cambiar de acceso.");return}
        if(api!=null)disconnect()
        val fresh=Api(token);api=fresh;jp=Jupyter(fresh,viewModelScope,::event)
        authorized=true;grants=allowed
        authStatus="Google autorizó "+listOfNotNull("Colab".takeIf{COLAB_SCOPE in allowed},"Drive".takeIf{DRIVE_SCOPE in allowed}).joinToString(" y ")+"."
        refresh()
    }
    fun refresh()=task("Consultando los servicios…"){
        val service=google()
        colabStatus=if(COLAB_SCOPE in grants)"Colab · Consultando plan…" else "Colab · Sin permiso"
        driveStatus=if(DRIVE_SCOPE in grants)"Drive · Consultando archivos…" else "Drive · Sin permiso"
        supervisorScope {
            if(COLAB_SCOPE in grants)launch{
                val plan=runCatching{service.tier()}
                if(plan.isFailure){
                    account=null;colabStatus="Colab · Plan · "+plan.exceptionOrNull()!!.explain()
                }else {
                    val tier=plan.getOrThrow()
                    colabStatus="Colab · "+tier+" · Consultando entornos…"
                    val profiles=async{runCatching{service.specs()}}
                    val machines=runCatching{service.machines()}
                    val specs=profiles.await()
                    account=Account(tier,machines.getOrDefault(emptyList()),specs.getOrDefault(emptyList()))
                    colabStatus="Colab · "+tier+
                        (machines.exceptionOrNull()?.let{"\nSesiones · "+it.explain()}?:"")+
                        (specs.exceptionOrNull()?.let{"\nPerfiles · "+it.explain()}?:"")
                }
            }
            if(DRIVE_SCOPE in grants)launch{
                val drive=runCatching{service.documents()}
                docs=drive.getOrNull()
                driveStatus="Drive · "+(docs?.let{it.size.toString()+" cuadernos accesibles"}?:drive.exceptionOrNull()?.explain())
            }
        }
        status=colabStatus+"\n"+driveStatus
    }
    fun disconnect(){
        if(working||running>=0)return
        cancelReconnect();stopTransfer();jp?.detach();api?.close();jp=null;api=null;live=false;activeKernel=false
        docs=null;account=null;remote=null;dir="";authorized=false;created.clear()
        grants=emptySet();colabStatus="";driveStatus="";authStatus=""
        status="Desconectado. Las máquinas de Google pueden seguir activas."
    }
    fun loadDrive(d:Doc){val service=api?:return;replaceBook(d.name){Book.read(service.download(d))}}
    fun copyDrive()=task("Guardando una copia…"){
        val name=google().createCopy(title,book.json())
        status="Creado en Drive · "+name;sheet=""
        docs=runCatching{google().documents()}.getOrNull()
    }
    fun mayRelease(m:Machine)=m.name in created
    fun release(m:Machine)=task("Liberando la máquina…"){
        if(!mayRelease(m)||running>=0)throw RemoteProblem("Esta sesión no fue creada aquí o sigue en ejecución.")
        google().release(m.name);created.remove(m.name)
        if(prefs.getString("previousMachine",null)==m.name)forget()
        if(jp?.machine==m.name){
            cancelReconnect();stopTransfer();jp?.detach();jp=Jupyter(google(),viewModelScope,::event);activeKernel=false;live=false;remote=null;dir=""
        }
        status="Solicitud de liberación enviada. Vuelve a consultar las sesiones."
        account=google().account()
    }
    fun allocate(spec:Spec)=task("Solicitando el entorno…"){
        val name=google().allocate(spec)
        created.add(name);account=google().account()
        status="Entorno creado. Selecciónalo para iniciar Jupyter."
    }
    fun recoverable(m:Machine):Boolean = !activeKernel&&prefs.getString("previousMachine",null)==m.name&&prefs.contains("previousKernel")
    private fun forget(){
        prefs.edit().remove("previousMachine").remove("previousKernel").apply()
    }
    fun recover(m:Machine)=task("Comprobando el kernel anterior…"){
        val c=jp?:throw RemoteProblem("Falta acceder a Google.")
        if(!recoverable(m)||account?.machines?.contains(m)!=true)throw RemoteProblem("Vuelve a consultar las sesiones.")
        c.resumeKnown(m.name,prefs.getString("previousKernel","").orEmpty());activeKernel=true
    }
    fun start(m:Machine)=task("Abriendo el kernel…"){
        val c=jp?:throw RemoteProblem("Falta acceder a Google.")
        c.begin(m.name);activeKernel=true
    }
    // Start only from a visible user action, never from a reconnect.
    private fun startTransfer():Boolean=try{
        app.startService(android.content.Intent(app,TransferService::class.java));true
    }catch(e:Exception){status="Android no permitió mantener la transferencia activa.";false}
    private fun stopTransfer(){app.stopService(android.content.Intent(app,TransferService::class.java))}
    fun foreground(visible:Boolean){
        foreground=visible
        if(visible&&activeKernel&&!live)reconnect()
    }
    private fun cancelReconnect(){retryJob?.cancel();retryJob=null;reconnecting=false}
    fun reconnect(){
        if(!activeKernel||live||retryJob?.isActive==true)return
        val client=jp?:return
        retryJob=viewModelScope.launch{
            reconnecting=true
            try{
                repeat(3){attempt->
                    if(jp!==client||!activeKernel||live||(!foreground&&running<0))return@launch
                    status="Reconectando al mismo kernel ("+(attempt+1)+"/3)…"
                    if(attempt>0)delay(if(attempt==1)2000 else 5000)
                    withTimeoutOrNull(20000){while(working)delay(200)}
                    if(jp!==client||!activeKernel||live||(!foreground&&running<0))return@launch
                    if(!working)try{
                        client.reconnect()
                        withTimeoutOrNull(20000){while(!live&&jp===client&&activeKernel)delay(200)}
                        if(live)return@launch
                    }catch(e:Exception){if(e is CancellationException)throw e}
                }
                stopTransfer()
                status="No se recuperó el canal. Comprueba la sesión; no se repitió código."
            }finally{reconnecting=false}
        }
    }
    fun stop()=task("Solicitando interrupción…"){seq.clear();channel().interrupt()}
    fun restart()=task("Reiniciando kernel…"){
        seq.clear()
        cancelReconnect();channel().restart();running=-1;live=false;stopTransfer()
    }
    fun end()=task("Cerrando kernel…"){
        cancelReconnect();jp?.closeKernel();stopTransfer();forget();activeKernel=false;live=false;remote=null;dir="";running=-1;seq.clear()
        status="Kernel cerrado. La máquina puede seguir activa."
    }
    fun browse(folder:String)=task("Consultando archivos…"){
        val p=channel().fresh()
        remote=google().files(p,folder);dir=folder;sheet="Archivos remotos";status="Carpeta actualizada"
    }
    fun loadFile(doc:Doc){
        val c=jp?:return;val service=api?:return
        replaceBook(doc.name){Book.read(service.getRemote(c.fresh(),doc))}
    }
    fun upload()=task("Enviando copia…"){
        val p=channel().fresh()
        status="Creado · "+google().putRemote(p,dir,book.json())
        remote=google().files(p,dir)
    }
    fun run(indices:List<Int>){
        if(working||!editable)return
        if(!live){status="Conecta primero un entorno real de Colab.";sheet="Conexión";return}
        seq.clear()
        seq.addAll(indices.filter{it in 0 until book.size&&book.code(it)&&book.source(it).isNotBlank()})
        if(seq.isEmpty()){status="No hay código para ejecutar.";return}
        if(!startTransfer()){seq.clear();return}
        sheet="";outputSize=book.json().length.toLong();next()
    }
    private fun next(){
        if(seq.isEmpty()){running=-1;stopTransfer();status="Ejecución finalizada en Colab";flush();return}
        val i=seq.removeFirst()
        try{
            channel().run(book.source(i));running=i;moveTo(i);book.clear(i);changed()
            status="Ejecutando celda "+(i+1)+" en Colab…"
        }catch(e:Exception){running=-1;seq.clear();stopTransfer();status=e.explain()}
    }
    fun complete(i:Int)=guarded{
        val source=book.source(i)
        channel().complete(source,source.codePointCount(0,source.length))
        completeCell=i;lastCompletion=source;status="Consultando el kernel…"
    }
    fun applySuggestion(s:String){
        if(completeCell in 0 until book.size && lastCompletion==book.source(completeCell))update(completeCell,lastCompletion.replaceRange(completionRange,s))
        sheet=""
    }
    private fun event(kind:String,c:JSONObject){
        when(kind){
            "open"->{
                live=true;activeKernel=true;status=if(running>=0)"Canal recuperado. Consultando la ejecución anterior…" else "Canal Jupyter abierto"
                if(sheet=="Conexión")sheet=""
                jp?.let{prefs.edit().putString("previousMachine",it.machine).putString("previousKernel",it.kernel).apply()}
            }
            "lost"->{live=false;seq.clear();status="Se perdió el canal. No se reenviará código.";flush();if(foreground||running>=0)reconnect()}
            "renew"->status="Renueva el acceso para mantener la conexión."
            "error_end"->{running=-1;seq.clear();stopTransfer();status="El kernel devolvió un error. Se detuvo la cola.";flush()}
            "uncertain","recovered_done"->{running=-1;seq.clear();stopTransfer();status="El kernel está libre. Tras la desconexión pueden faltar resultados; revisa la evidencia.";flush()}
            "done"->next()
            "needs_ui"->{seq.clear();status="Google pide una interacción del sitio oficial. Abre Colab web para autorizar. Puedes interrumpir la celda."}
            "complete_reply"->{
                val a=c.optJSONArray("matches")?:return
                val start=c.optInt("cursor_start",-1);val end=c.optInt("cursor_end",-1)
                if(start<0||end<start||end>lastCompletion.codePointCount(0,lastCompletion.length))return
                completionRange=lastCompletion.offsetByCodePoints(0,start) until lastCompletion.offsetByCodePoints(0,end)
                matches=List(minOf(25,a.length())){a.optString(it).take(500)}
                if(matches.isNotEmpty())sheet="Sugerencias" else status="Sin sugerencias"
            }
            else->if(running in 0 until book.size){
                outputSize+=c.toString().length
                if(outputSize<=10_000_000){
                    guarded{book.append(running,kind,c);changed()}
                }else{
                    seq.clear();mountedNotice="Vista de resultados limitada por memoria. Revisa el entorno.";status=mountedNotice
                }
            }
        }
    }
    override fun onCleared(){cancelReconnect();stopTransfer();jp?.detach();api?.close()}
}
