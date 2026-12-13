package com.alesssz.cuaderno;

import org.json.*;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.regex.Pattern;

/** Preserve imported fields. Rich output remains data and is never loaded into a web view. */
final class Notebook {
    static final int MAX_BYTES=8*1024*1024, MAX_CELLS=500, MAX_SOURCE=60000;
    JSONObject root;
    JSONArray cells;
    String name;
    static JSONObject put(JSONObject o,String key,Object v){
        try{return o.put(key,v);}catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    static JSONObject cell(String type,String text) {
        JSONObject o=new JSONObject();
        put(o,"id",UUID.randomUUID().toString().substring(0,12));
        put(o,"source",text);put(o,"cell_type",type);put(o,"metadata",new JSONObject());
        if(type.equals("code")) clear(o);
        return o;
    }
    static void clear(JSONObject o){put(o,"outputs",new JSONArray());put(o,"execution_count",JSONObject.NULL);}
    static void result(JSONObject cell, String content, boolean error, int count) {
        JSONObject o=new JSONObject();
        put(o,"output_type","stream");put(o,"name",error?"stderr":"stdout");put(o,"text",content);
        put(cell,"outputs",content.isEmpty()?new JSONArray():new JSONArray().put(o));
        put(cell,"execution_count",count);
    }
    static Notebook empty(boolean welcome) {
        Notebook n=new Notebook();
        n.root=new JSONObject();n.cells=new JSONArray();n.name=welcome?"Primer cuaderno":"Sin título";
        put(n.root,"nbformat",4);put(n.root,"nbformat_minor",5);put(n.root,"cells",n.cells);
        JSONObject kernel=new JSONObject();put(kernel,"name","python3");put(kernel,"language","python");put(kernel,"display_name","Python 3");
        put(n.root,"metadata",put(new JSONObject(),"kernelspec",kernel));
        if(welcome){
            n.cells.put(cell("markdown","# Python en tu teléfono\nPulsa ▶ para ejecutar la primera celda. La segunda puede usar sus variables."));
            n.cells.put(cell("code","datos = [8, 13, 21, 34]\ntotal = sum(datos)\nprint('Total:', total)"));
            n.cells.put(cell("code","media = total / len(datos)\nprint('Promedio:', media)"));
        }else n.cells.put(cell("code",""));
        return n;
    }
    static String read(InputStream stream) throws IOException {
        if(stream==null)throw new IOException();
        try (InputStream in=stream; ByteArrayOutputStream buf=new ByteArrayOutputStream()) {
            byte[] b=new byte[32768];int amount;
            while((amount=in.read(b))!=-1){if(buf.size()+amount>MAX_BYTES)throw new IOException();buf.write(b,0,amount);}
            return new String(buf.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    static Notebook parse(String json,String title)throws Exception {
        Notebook n=new Notebook();n.root=new JSONObject(json);
        if(n.root.getInt("nbformat")!=4)throw new IOException();
        n.name=title;n.cells=n.root.getJSONArray("cells");
        if(n.cells.length()>MAX_CELLS)throw new IOException();
        for(int i=0;i<n.cells.length();i++){
            JSONObject c=n.cells.getJSONObject(i);
            String type=c.getString("cell_type");
            if(!type.equals("code")&&!type.equals("markdown")&&!type.equals("raw"))throw new IOException();
            if(source(c).length()>MAX_SOURCE)throw new IOException();
        }
        return n;
    }
    static String join(Object value) {
        if(value instanceof String)return (String)value;
        if(!(value instanceof JSONArray))return "";
        StringBuilder b=new StringBuilder();JSONArray a=(JSONArray)value;
        for(int i=0;i<a.length();i++)b.append(a.optString(i));return b.toString();
    }
    static String source(JSONObject cell){return join(cell.opt("source"));}
    static String output(JSONObject cell) {
        JSONArray a=cell.optJSONArray("outputs");if(a==null)return "";
        StringBuilder b=new StringBuilder();
        for(int i=0;i<a.length()&&b.length()<32000;i++){
            JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if("stream".equals(o.optString("output_type")))b.append(join(o.opt("text")));
            else if(o.has("traceback"))b.append(join(o.opt("traceback")));
            else if(o.optJSONObject("data")!=null&&o.optJSONObject("data").has("text/plain"))b.append(join(o.optJSONObject("data").opt("text/plain")));
            else b.append("[Salida enriquecida conservada en el archivo]");
        }
        String result=b.length()>32000?b.substring(0,32000)+"…":b.toString();
        return result.replaceAll("\u001b\\[[0-9;]*[A-Za-z]","").trim();
    }
    JSONObject at(int i){return cells.optJSONObject(i);}
    boolean code(int i){return "code".equals(at(i).optString("cell_type"));}
    void insert(int i,JSONObject o) {
        JSONArray a=new JSONArray();
        for(int k=0;k<=cells.length();k++){if(k==i)a.put(o);if(k<cells.length())a.put(at(k));}
        cells=a;put(root,"cells",a);
    }
    void move(int from,int to){JSONObject c=at(from);cells.remove(from);insert(to,c);}
    String export(boolean hide)throws Exception {
        if(!hide)return root.toString();
        JSONObject copy=new JSONObject(root.toString());JSONArray parts=copy.getJSONArray("cells");
        for(int i=0;i<parts.length();i++)if(code(i))clear(parts.getJSONObject(i));
        return copy.toString();
    }
}
