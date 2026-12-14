package com.alesssz.cuaderno.online

import org.json.*
import java.util.ArrayDeque

internal fun joinText(v:Any?):String=when(v){
    is String->v
    is JSONArray->(0 until v.length()).joinToString(""){v.optString(it)}
    else->""
}
internal data class Out(val text:String,val image:String="",val error:Boolean=false)
internal class Book private constructor(val root:JSONObject) {
    val cells get()=root.getJSONArray("cells")
    val size get()=cells.length()
    fun at(i:Int):JSONObject=cells.getJSONObject(i)
    fun code(i:Int)=at(i).optString("cell_type")=="code"
    fun source(i:Int)=joinText(at(i).get("source"))
    fun clear(i:Int){if(code(i))at(i).put("execution_count",JSONObject.NULL).put("outputs",JSONArray())}
    fun set(i:Int,s:String){
        require(s.length<=MAX_SOURCE)
        if(source(i)!=s){at(i).put("source",s);clear(i)}
    }
    fun insert(i:Int,type:String,text:String=""){
        require(i in 0..size && size<MAX_CELLS)
        val c=JSONObject().put("id",id()).put("cell_type",type).put("metadata",JSONObject()).put("source",text)
        val list=JSONArray()
        for(k in 0..size){if(k==i)list.put(c);if(k<size)list.put(at(k))}
        root.put("cells",list);clear(i)
    }
    fun swap(i:Int,j:Int){val c=at(i);cells.put(i,at(j));cells.put(j,c)}
    fun out(i:Int):List<Out> = at(i).objects("outputs").takeLast(100).map{ o->
        val data=o.optJSONObject("data")
        val type=o.optString("output_type")
        val text=when(type){
            "stream"->joinText(o.opt("text"))
            "error"->joinText(o.opt("traceback")).ifEmpty{ o.optString("evalue") }
            else->joinText(data?.opt("text/plain")).ifEmpty{if(data?.has("image/png")==true)"" else "[Salida enriquecida conservada en el archivo]"}
        }
        val image=joinText(data?.opt("image/png")).ifEmpty{joinText(data?.opt("image/jpeg"))}
        Out(text.take(100000).replace(Regex("\u001B\\[[0-9;]*[A-Za-z]"),""),image.takeIf{it.length<6*1024*1024}.orEmpty(),type=="error"||o.optString("name")=="stderr")
    }
    // Copy full stored text rather than the limited on-screen preview.
    fun outputText(i:Int):String=buildString{
        for(o in at(i).objects("outputs")){
            when(o.optString("output_type")){
                "stream"->append(joinText(o.opt("text")))
                "error"->{
                    val trace=o.optJSONArray("traceback")
                    append(if(trace==null||trace.length()==0)o.optString("evalue") else
                        (0 until trace.length()).joinToString("\n"){trace.optString(it)})
                    append('\n')
                }
                else->{
                    val t=joinText(o.optJSONObject("data")?.opt("text/plain"))
                    if(t.isNotEmpty()){append(t);append('\n')}
                }
            }
        }
    }.replace(Regex("\u001B\\[[0-9;]*[A-Za-z]"),"")
    fun append(i:Int,type:String,c:JSONObject){
        val cell=at(i)
        if(c.has("execution_count"))cell.put("execution_count",c.opt("execution_count"))
        if(type=="clear_output"){cell.put("outputs",JSONArray());return}
        if(type !in setOf("stream","error","execute_result","display_data","update_display_data"))return
        val list=cell.getJSONArray("outputs")
        if(list.length()>=500)return
        val out=JSONObject().put("output_type",if(type=="update_display_data")"display_data" else type)
        when(type){
            "stream"->{
                val name=c.optString("name","stdout");val prev=list.optJSONObject(list.length()-1)
                if(prev?.optString("name")==name&&prev.optString("text").length<32000){
                    prev.put("text",prev.optString("text")+c.optString("text"));return
                }
                out.put("text",c.optString("text")).put("name",name)
            }
            "error"->out.put("ename",c.optString("ename")).put("evalue",c.optString("evalue")).put("traceback",c.optJSONArray("traceback")?:JSONArray())
            else->{
                out.put("data",c.optJSONObject("data")?:JSONObject()).put("metadata",c.optJSONObject("metadata")?:JSONObject())
                if(type=="execute_result")out.put("execution_count",c.opt("execution_count")?:JSONObject.NULL)
            }
        }
        list.put(out)
    }
    fun json(privateResults:Boolean=false):String {
        val original=root.toString()
        if(!privateResults)return original
        val temp=Book(JSONObject(original));repeat(temp.size){temp.clear(it)};return temp.root.toString()
    }
    companion object {
        const val MAX_CELLS=1000
        const val MAX_SOURCE=1000000
        fun blank():Book{
            val language=JSONObject().put("language","python").put("name","python3").put("display_name","Python 3")
            val b=Book(JSONObject().put("nbformat",4).put("nbformat_minor",5).put("metadata",JSONObject().put("kernelspec",language)).put("cells",JSONArray()))
            b.insert(0,"code");return b
        }
        fun read(value:String):Book{
            val o=JSONObject(value);val b=Book(o)
            if(o.optInt("nbformat")!=4||b.size>MAX_CELLS)throw RemoteProblem("Se admite IPYNB v4 de hasta 1000 celdas.")
            repeat(b.size){
                val cell=b.at(it)
                val src=cell.get("source")
                require(src is String || (src is JSONArray && (0 until src.length()).all{i-> src.get(i) is String}))
                if(b.code(it)){cell.objects("outputs");if(cell.optJSONArray("outputs")==null)cell.put("outputs",JSONArray())}
                if(cell.optString("cell_type") !in setOf("code","markdown","raw")||b.source(it).length>MAX_SOURCE)
                    throw RemoteProblem("Celda incompatible o mayor de un millón de caracteres.")
            }
            return b
        }
    }
}
internal class History {
    private val undo=ArrayDeque<String>()
    private val redo=ArrayDeque<String>()
    private fun add(target:ArrayDeque<String>,s:String){
        if(s.length>8_000_000)return
        target.addLast(s)
        while(target.size>16||target.sumOf{it.length}>10_000_000)target.removeFirst()
    }
    fun record(b:Book){redo.clear();add(undo,b.json())}
    fun step(b:Book,back:Boolean):Book?{
        val origin=if(back)undo else redo
        if(origin.isEmpty())return null
        add(if(back)redo else undo,b.json())
        return Book.read(origin.removeLast())
    }
}
