package com.alesssz.gqwen;

import android.net.Uri;
import android.widget.*;
import android.view.inputmethod.EditorInfo;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

abstract class WebPage extends Ui {
    final ExecutorService worker=Executors.newFixedThreadPool(2);
    abstract void external(String url);
    abstract void useSource(String title,String body);
    static JSONObject response(HttpsURLConnection con) throws Exception {
        try {
            if (con.getResponseCode()!=200)throw new IOException();
            try(InputStream in=con.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
                byte[] chunk=new byte[4096]; int n;
                while((n=in.read(chunk))!=-1) {
                    if(bytes.size()+n>256*1024)throw new IOException();
                    bytes.write(chunk,0,n);
                }
                return new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
            }
        } finally {con.disconnect();}
    }
    static HttpsURLConnection connect(String https) throws IOException {
        HttpsURLConnection c=(HttpsURLConnection)new URL(https).openConnection();
        c.setConnectTimeout(6000);c.setReadTimeout(9000);c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent","GQwenAndroid/0.1 (https://github.com/Aless-sz/GQwen)");
        c.setRequestProperty("Accept","application/json"); return c;
    }
    void search() {
        LinearLayout l=page("Buscar en la web"); Layer here=layers.peek();
        EditText e=add(l,input("Escribe un tema",160,false));space(l,12);
        text(l,"Solo se enviará lo que escribas aquí a la fuente que elijas. El historial y los adjuntos quedan fuera de la consulta.",14,muted);
        space(l,17);
        TextView wiki=add(l,button("Buscar en Wikipedia",true,()->{}));
        space(l,9);add(l,button("Abrir búsqueda de Google ↗",false,()->{
            String q=e.getText().toString().trim();
            if(q.isEmpty()){notice("Escribe un tema.");return;}
            external("https://www.google.com/search?q="+Uri.encode(q));
        }));
        space(l,19);LinearLayout results=column();add(l,results);
        wiki.setOnClickListener(v->{
            String q=e.getText().toString().trim();
            if(q.isEmpty()){notice("Escribe un tema.");return;}
            hideKeyboard();results.removeAllViews();wiki.setEnabled(false);wiki.setText("Buscando…");
            worker.execute(()->{
                ArrayList<String[]> rows=new ArrayList<>();boolean failed=false;
                try {
                    JSONObject root=response(connect("https://es.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search&gsrnamespace=0&gsrlimit=3&prop=extracts&exintro=1&explaintext=1&exchars=600&exlimit=3&gsrsearch="+Uri.encode(q)));
                    if(root.has("error"))throw new IOException();
                    JSONArray pages=root.has("query")?root.getJSONObject("query").getJSONArray("pages"):new JSONArray();
                    for(int i=0;i<pages.length();i++) {
                        JSONObject item=pages.getJSONObject(i);
                        String body=item.optString("extract").trim();
                        if(!body.isEmpty())rows.add(new String[]{item.getString("title"),body,
                                "https://es.wikipedia.org/?curid="+item.getLong("pageid")});
                    }
                } catch(Exception ex) {failed=true;}
                final boolean error=failed;
                runOnUiThread(()->{
                    if(isDestroyed() || !layers.contains(here))return;
                    wiki.setEnabled(true);wiki.setText("Buscar en Wikipedia");
                    if(rows.isEmpty())text(results,error?"No se pudo consultar Wikipedia. Revisa tu conexión o prueba de nuevo.":"No hay resúmenes para esa consulta.",15,muted);
                    for(String[] item:rows) {
                        title(results,item[0],18);space(results,9);text(results,item[1],15,muted).setTextIsSelectable(true);
                        space(results,9);add(results,button("Wikipedia · Ver fuente ↗",false,()->external(item[2])));
                        space(results,8);add(results,button("Adjuntar al chat",false,()->{
                            pop();useSource(item[0],item[1]+"\nWikipedia · "+item[2]);
                        }));space(results,24);
                    }
                    if(!rows.isEmpty())text(results,"Extractos de Wikipedia en español · CC BY-SA 4.0",12,muted);
                    appear(results,0);
                });
            });
        });
        e.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setOnEditorActionListener((v,id,event)->{if(id==EditorInfo.IME_ACTION_SEARCH){wiki.performClick();return true;}return false;});
    }
}
