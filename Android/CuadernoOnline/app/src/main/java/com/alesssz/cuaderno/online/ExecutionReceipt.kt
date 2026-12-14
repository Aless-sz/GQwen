package com.alesssz.cuaderno.online

/** Tracks one request across reconnects. All calls belong to the controller scope. */
internal class ExecutionReceipt {
    var pending: String = ""; private set
    var interrupted: Boolean = false; private set
    private var reply=false
    private var idle=false
    private var failed=false
    private val seen=LinkedHashSet<String>()

    fun begin(request:String){
        require(pending.isEmpty() && request.isNotBlank())
        clear()
        pending=request
    }
    fun disconnected(){if(pending.isNotEmpty())interrupted=true}
    fun accept(parent:String,message:String):Boolean {
        if(pending.isEmpty()||parent!=pending)return false
        if(message.isBlank())return true
        if(!seen.add(message))return false
        // Bound memory. Do not claim complete output after an interrupted trace.
        if(seen.size>8192)seen.remove(seen.first())
        return true
    }
    fun replied(ok:Boolean){reply=true;failed=failed||!ok}
    fun failed(){failed=true}
    fun idle(){idle=true}
    fun completion():String?{
        if(pending.isEmpty()||!reply||!idle)return null
        val result=if(failed)"error_end" else if(interrupted)"recovered_done" else "done"
        clear()
        return result
    }
    fun closeUncertain():Boolean {
        if(pending.isEmpty()||!interrupted)return false
        clear()
        return true
    }
    fun clear(){
        pending="";interrupted=false;reply=false;idle=false;failed=false;seen.clear()
    }
}
