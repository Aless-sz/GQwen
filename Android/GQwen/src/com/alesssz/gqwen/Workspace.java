package com.alesssz.gqwen;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

abstract class Workspace extends Chat {
    final ArrayList<String> events=new ArrayList<>();
    Auth auth;
    private static final int BASE=10, ADAPTER=11, DOCUMENT=12;
    private static final java.util.concurrent.atomic.AtomicBoolean importing=new java.util.concurrent.atomic.AtomicBoolean();
    private volatile boolean cancel;
    private TextView progress;

    void initialize(Bundle state) {
        files=new Library(this);
        auth=new Auth(this);
        vault=new Vault(getNoBackupFilesDir());
        io.execute(()->{
            try {
                JSONObject root=new JSONObject(vault.load());
                runOnUiThread(()->{
                    if (isDestroyed()) return;
                    if(root.optJSONArray("chats")!=null) chats=root.optJSONArray("chats");
                    if(root.optJSONArray("notes")!=null) notes=root.optJSONArray("notes");
                    ready=true;
                });
            } catch(Exception e) { runOnUiThread(()->notice("Historial protegido. No se pudo abrir y no se sobrescribirá.")); }
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("chat",chatLayer!=null);
    }
    void event(String msg) {
        if(events.size()>=25)events.remove(events.size()-1);
        events.add(0,LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))+"   "+msg);
        notice(msg);
    }
    void external(String url) {
        if(!url.startsWith("https://"))return;
        try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch(ActivityNotFoundException e){notice("No hay un navegador disponible.");}
    }
    void picker(int request) {
        if(importing.get()) {notice("Hay una importación en curso.");return;}
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION); i.setType("*/*");
        if(request==DOCUMENT) i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/*","application/json","application/x-python-code","application/csv","application/xml"});
        try { startActivityForResult(i,request); }
        catch(ActivityNotFoundException e) {notice("No se encontró el selector de documentos.");}
    }
    @Override void chooseDocument() { picker(DOCUMENT); }
    @Override protected void onActivityResult(int code,int status,Intent data) {
        super.onActivityResult(code,status,data);
        if(status!=RESULT_OK || data==null || data.getData()==null)return;
        Uri u=data.getData();
        if(!"content".equals(u.getScheme())) {notice("Elige un archivo con el selector de Android.");return;}
        if(code==DOCUMENT) {
            Layer target=chatLayer;
            worker.execute(()->{
                try(InputStream in=getContentResolver().openInputStream(u)) {
                    if(in==null)throw new IOException();
                    byte[] buf=new byte[12001]; int count=0, n;
                    while(count<buf.length && (n=in.read(buf,count,buf.length-count))>0) count+=n;
                    String s=new String(buf,0,count,StandardCharsets.UTF_8).trim();
                    if(s.isEmpty()||s.indexOf(0)>=0||s.contains("\ufffd"))throw new IOException();
                    if(s.length()>3000 || count==buf.length) {
                        runOnUiThread(()->notice("Selecciona un texto de hasta 3000 caracteres."));return;
                    }
                    runOnUiThread(()->{if(chatLayer==target && target!=null) attach("Documento",s);});
                } catch(Exception e) {runOnUiThread(()->notice("Elige un archivo de texto UTF-8 legible."));}
            });
            return;
        }
        if(code==BASE||code==ADAPTER||code==IMPORT||code==LINK)
            install(u,code==BASE?1:code==ADAPTER?2:0,code==LINK,null);
    }
    static final int IMPORT=18,LINK=19;
    void install(Uri uri,int kind,boolean link,String[] hub){
        if(!importing.compareAndSet(false,true)){notice("Ya hay una importación en curso.");return;}
        cancel=false;
        LinearLayout d=dialog(hub==null?"Verificar archivo":"Descargar GGUF");
        progress=text(d,"Leyendo y calculando la huella SHA-256…",14,muted);
        space(d,16);ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setIndeterminate(true);add(d,bar);
        space(d,14);add(d,button("Cancelar",false,this::pop));
        Layer screen=layers.peek();screen.onDismiss=()->cancel=true;
        worker.execute(()->{
            String result;boolean success=false;
            try(InputStream net=hub==null?null:Hub.download(hub[0],hub[1],hub[2])){
                result=files.install(uri,net,hub==null?"":hub[3],kind,link,()->cancel,mb->runOnUiThread(()->{
                    if(layers.peek()==screen)progress.setText((hub==null?"Verificando":"Descargando")+" · "+mb+" MiB");
                }));success=true;
            }catch(InterruptedIOException e){result=cancel?"Importación cancelada":"Se agotó el tiempo de lectura. Revisa la conexión.";}
            catch(Exception e){result=e.getClass()==IOException.class&&e.getMessage()!=null&&!e.getMessage().contains("://")?e.getMessage():"No se pudo leer el archivo. Comprueba la red, el permiso y el espacio libre.";}
            final String msg=result;final boolean ok=success;
            runOnUiThread(()->{
                importing.set(false);if(isDestroyed())return;
                if(layers.peek()==screen){pop();if(ok){
                    while(!layers.isEmpty()&&layers.peek()!=chatLayer)pop();
                    buildHome();refreshModel();models();
                }else{LinearLayout err=dialog("No se importó");text(err,msg,16,fg);closeButton(err);}}
                event(msg);
            });
        });
    }
    @Override void models() {
        if(running()){notice("Detén la respuesta antes de cambiar de modelo.");return;}
        LinearLayout l=page("Mis modelos");
        option(l,"add",BLUE,1,"Importar GGUF","Modelo o LoRA desde Archivos",this::importOptions);
        option(l,"globe",YELLOW,2,"Hugging Face","Descargar de un repositorio público",this::hubPage);
        ArrayList<JSONObject> all=files.entries();
        heading(l,"Modelos locales");
        if(all.isEmpty())text(l,"Elige un GGUF de texto de confianza. Qwen, Llama, Gemma, Mistral y DeepSeek dependen de la arquitectura admitida por llama.cpp.",15,muted);
        for(boolean adapter:new boolean[]{false,true}){
            if(adapter)heading(l,"Adaptadores opcionales");
            for(JSONObject o:all)if(o.optBoolean("adapter")==adapter) {
                boolean active=files.index.getString("active","").equals(o.optString("id"));
                option(l,active?"check":"models",active?GREEN:BLUE,1,o.optString("name"),
                    (active?"Activo · ":"")+o.optString("arch")+" · "+o.optString("quant")+" · "+Library.human(o.optLong("bytes")),()->detail(o));
            }
        }
        text(l,"No necesitas un LoRA. Si lo importas, actívalo en los ajustes de su modelo base.",14,muted);
        space(l,20);add(l,button("Referencias oficiales de GQwen",false,()->{
            LinearLayout c=dialog("GQwen · Referencias");
            text(c,"Solo estas dos opciones exigen la huella oficial. Para otros modelos usa Importar GGUF.",14,muted);space(c,15);
            add(c,button("Base Gemma 4 E4B",false,()->picker(BASE)));space(c,8);
            add(c,button("LoRA GQwen v0.3",false,()->picker(ADAPTER)));space(c,8);
            add(c,button("Ver base original ↗",false,()->external(Core.BASE_URL)));closeButton(c);
        }));
        space(l,10);add(l,button("Estado del dispositivo",false,this::device));
    }
    void importOptions(){
        LinearLayout l=dialog("Importar GGUF");
        text(l,"Se revisan la estructura, los metadatos y la huella del archivo. Solo el motor puede confirmar si funciona. Elige archivos de confianza.",14,muted);
        space(l,18);option(l,"file",GREEN,0,"Vincular sin copiar","Almacenamiento interno. Se vuelve a comprobar antes de usar.",()->{pop();picker(LINK);});
        option(l,"copy",BLUE,1,"Copia privada","Desde Descargas, Drive u otro proveedor. El original se conserva.",()->{pop();picker(IMPORT);});
        closeButton(l);
    }
    void closeLibrary(){
        while(!layers.isEmpty()&&layers.peek()!=chatLayer)pop();
        buildHome();refreshModel();if(chatLayer==null)openChat(draft,-1);
    }
    void detail(JSONObject o){
        boolean adapter=o.optBoolean("adapter");String id=o.optString("id");
        LinearLayout l=page(adapter?"Adaptador":"Configurar modelo");
        title(l,o.optString("name"),21);space(l,8);
        text(l,"GGUF v"+o.optInt("version")+" · "+o.optString("arch")+" · "+o.optString("quant")+" · "+Library.human(o.optLong("bytes"))+"\n"+o.optInt("tensors")+" tensores · "+(o.optString("uri").isEmpty()?"Copia privada":"Vinculado")+"\n"+(o.optBoolean("official")?"Referencia verificada":"Archivo externo"),14,muted);
        if(!adapter){
            ActivityManager.MemoryInfo mem=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(mem);
            space(l,16);long ram=Library.estimate(o);
            text(l,"RAM estimada "+Library.human(ram)+" · Libre "+Library.human(mem.availMem),16,accent);
            text(l,"Estimación de pesos, caché y trabajo. El uso real depende del modelo.",13,muted);
            space(l,12);add(l,button("Usar en el chat",true,()->{files.select(id);closeLibrary();}));
            heading(l,"Contexto · "+o.optInt("ctx")+" tokens");
            int max=o.optInt("train");
            LinearLayout row=row();add(l,row);
            for(int n:new int[]{1024,2048,4096,8192})if(max<=0||n<=max){
                TextView b=button((n/1024)+"K",n==o.optInt("ctx"),()->change(o,"ctx",n));pad(b,2,4);add(row,b,0,WRAP,1);
            }
            heading(l,"Hilos de CPU");
            LinearLayout cpu=row();add(l,cpu);
            for(int n:new int[]{1,2,4,6})add(cpu,button(""+n,n==o.optInt("threads"),()->change(o,"threads",n)),0,WRAP,1);
            heading(l,"Plantilla de chat");
            add(l,button(Library.FORMATS[o.optInt("style")]+"  ⌄",false,()->{
                LinearLayout d=dialog("Formato de conversación");
                for(int i=0;i<Library.FORMATS.length;i++){int ix=i;space(d,5);add(d,button(Library.FORMATS[i],i==o.optInt("style"),()->{pop();change(o,"style",ix);}));}closeButton(d);
            }));
            heading(l,"Adaptador LoRA");
            add(l,button("Sin adaptador",o.optString("lora").isEmpty(),()->change(o,"lora","")));
            for(JSONObject a:files.entries())if(a.optBoolean("adapter")&&a.optString("arch").equals(o.optString("arch"))&&(!a.optBoolean("official")||o.optBoolean("official"))){
                String key=a.optString("id");space(l,7);
                add(l,button(a.optString("name"),key.equals(o.optString("lora")),()->change(o,"lora",key)));
            }
            text(l,"La arquitectura debe coincidir. El motor comprueba las dimensiones al cargar.",13,muted);
        }
        heading(l,"SHA-256");text(l,id,13,muted).setTextIsSelectable(true);space(l,17);
        add(l,button("Quitar de la biblioteca",false,()->confirm("¿Quitar archivo?",o.optString("uri").isEmpty()?"Se eliminará solo la copia privada.":"Se quitará el vínculo y se conservará el original.","Quitar",()->{
            try{files.remove(o);pop();pop();refreshModel();buildHome();models();}
            catch(Exception e){notice("No se pudo quitar el archivo.");}
        })));
    }
    void change(JSONObject o,String k,Object v){files.update(Library.set(o,k,v));pop();detail(o);refreshModel();}
    void hubPage(){
        LinearLayout l=page("Hugging Face");Layer here=layers.peek();
        text(l,"Repositorio público",16,fg);space(l,9);
        EditText e=add(l,input("autor/repositorio",180,false));e.setText(Hub.EXAMPLE);space(l,10);
        TextView go=add(l,button("Consultar archivos",true,()->{}));
        space(l,10);text(l,"Se consulta Hugging Face al pulsar. Revisa la licencia, la procedencia y el tamaño antes de descargar. El archivo se verifica con el SHA-256 publicado.",14,muted);
        LinearLayout rows=column();add(l,rows);go.setOnClickListener(v->{
            String name=e.getText().toString().trim();hideKeyboard();rows.removeAllViews();go.setEnabled(false);go.setText("Consultando…");
            worker.execute(()->{
                JSONObject data;try{data=Hub.repo(name);}catch(Exception ex){data=null;}
                JSONObject root=data;
                runOnUiThread(()->{
                    if(isDestroyed()||!layers.contains(here))return;
                    go.setEnabled(true);go.setText("Consultar archivos");
                    JSONArray fs=root==null?null:root.optJSONArray("siblings");
                    if(fs==null){text(rows,"No se pudo consultar. Comprueba la conexión o el nombre del repositorio público.",15,muted);return;}
                    int n=0;
                    for(int i=0;i<fs.length()&&n<100;i++){
                        JSONObject f=fs.optJSONObject(i);if(f==null)continue;
                        String path=f.optString("rfilename");JSONObject lfs=f.optJSONObject("lfs");
                        if(!path.toLowerCase(Locale.ROOT).endsWith(".gguf")||lfs==null)continue;
                        String sha=lfs.optString("sha256");if(!sha.matches("[a-f0-9]{64}"))continue;
                        long bytes=lfs.optLong("size");n++;
                        option(rows,"file",BLUE,1,path,Library.human(bytes),()->confirm("Descargar GGUF",path+"\n"+Library.human(bytes)+" · Se usará tu conexión y almacenamiento.","Descargar",()->{
                            if(bytes+160*Core.MB>getFilesDir().getUsableSpace()){notice("No hay suficiente espacio.");return;}
                            install(null,0,false,new String[]{name,root.optString("sha"),path,sha});
                        }));
                    }
                    if(n==0)text(rows,"Sin archivos GGUF con SHA-256 publicado.",14,muted);
                    space(rows,12);add(rows,button("Ver licencia en el repositorio ↗",false,()->external("https://huggingface.co/"+name)));
                });
            });
        });
    }
    void device() {
        LinearLayout l=page("Dispositivo");
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(m);
        title(l,Build.MODEL,21); space(l,8);
        text(l,"Android "+Build.VERSION.RELEASE+" · "+Build.SUPPORTED_ABIS[0],14,muted);
        heading(l,"Memoria disponible");
        text(l,String.format(Locale.US,"%.2f de %.2f GiB",m.availMem/(1024.0*Core.MB),m.totalMem/(1024.0*Core.MB)),19,accent);
        space(l,10);text(l,"El proceso del modelo se detiene si detecta un pico de 4992 MiB. Esta protección necesita validación en el teléfono.",14,muted);
        heading(l,"Batería");BatteryManager bm=getSystemService(BatteryManager.class);
        text(l,bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)+" %"+(bm.isCharging()?" · Cargando":""),16,fg);
        heading(l,"Estado térmico");
        int state=getSystemService(PowerManager.class).getCurrentThermalStatus();
        String[] levels={"Normal","Ligero","Moderado","Alto","Crítico","Emergencia","Apagado"};
        text(l,state>=0 && state<levels.length?levels[state]:"Sin lectura",17,fg);
        space(l,8);text(l,"Android informa el nivel térmico del sistema. Se pausa la generación si llega a alto.",14,muted);
        heading(l,"Almacenamiento libre");
        text(l,String.format(Locale.US,"%.2f GiB",getFilesDir().getUsableSpace()/(1024.0*Core.MB)),17,fg);
        space(l,22);add(l,button("Actualizar",false,()->{pop();device();}));
    }
    void calculator() {
        LinearLayout l=page("Calculadora");
        EditText e=add(l,input("(120 + 30) × 2",200,false));
        space(l,18); TextView out=text(l,"",29,accent); out.setTextIsSelectable(true);
        Runnable go=()->{
            try {out.setText(Core.calculate(e.getText().toString()));hideKeyboard();}
            catch(ArithmeticException ex){out.setText("División por cero");}
            catch(IllegalArgumentException ex){out.setText("Revisa la operación");}
        };
        String[][] labels={{"C","(",")","⌫"},{"7","8","9","÷"},{"4","5","6","×"},{"1","2","3","−"},{"0",",","%","+"}};
        for(String[] row:labels) {
            space(l,9); LinearLayout r=row(); add(l,r);
            for(String key:row) {
                if(r.getChildCount()>0)space(r,8);
                TextView b=button(key,false,()->{
                    String value=e.getText().toString();
                    if(key.equals("C")) {e.setText("");out.setText("");return;}
                    int a=Math.max(0,e.getSelectionStart()),z=Math.max(a,e.getSelectionEnd());
                    if(key.equals("⌫")){ if(a==z && a>0)a--; e.getText().delete(a,z); }
                    else e.getText().replace(a,z,key);
                });
                b.setTextSize(19); pad(b,0,5); add(r,b,0,53,1);
            }
        }
        space(l,14);add(l,button("Calcular",true,go)); space(l,14);
        text(l,"Usa la coma para decimales. 15 % equivale a 0,15.",13,muted);
    }
    void prompts() {
        LinearLayout l=page("Plantillas");
        String[] names={"Explicar","Comparar","Resumir","Programar","Verificar"};
        String[] samples={"Explícame paso a paso, con un ejemplo sencillo, cómo funciona ",
            "Compara estas opciones con los mismos criterios y recomienda una según mis prioridades. ",
            "Resume este texto en tres puntos y separa los hechos de las opiniones. ",
            "Revisa este código. Encuentra la causa del error y propón una prueba para comprobar la corrección. ",
            "Comprueba el resultado por dos métodos independientes e indica qué datos faltan. "};
        for(int i=0;i<names.length;i++) {
            String template=samples[i];
            option(l,"prompt",BLUE,1,names[i],template,()->openChat(template,-1));
        }
    }
    void notes() {
        if(!storageReady())return;
        LinearLayout l=page("Notas");
        add(l,button("Nueva nota",true,()->editNote(-1))); space(l,16);
        if(notes.length()==0)text(l,"Guarda un texto aquí y adjúntalo desde el chat con el botón +.",15,muted);
        for(int i=notes.length()-1;i>=0;i--) {
            int idx=i; String n=notes.optString(i);
            option(l,"note",YELLOW,2,shorten(n,42),"Editar o usar en el chat",()->editNote(idx));
        }
    }
    void editNote(int idx) {
        LinearLayout l=dialog(idx<0?"Nueva nota":"Editar nota");
        EditText edit=add(l,input("Escribe una idea…",3000,true));
        edit.setMinLines(4); edit.setMaxLines(10); edit.setGravity(Gravity.TOP);
        if(idx>=0)edit.setText(notes.optString(idx));
        space(l,17);add(l,button("Guardar",true,()->{
            String value=edit.getText().toString().trim(); if(value.isEmpty()){notice("Escribe algo primero.");return;}
            if(idx<0 && notes.length()>=100){notice("Has llegado a 100 notas.");return;}
            try {if(idx<0)notes.put(value);else notes.put(idx,value);}catch(JSONException e){return;}
            persist();pop();pop();notes();
        }));
        if(idx>=0) {
            space(l,9);add(l,button("Usar en el chat",false,()->{String t=edit.getText().toString();pop();openChat(draft,-1);attach("Nota",t);}));
            space(l,9);add(l,button("Eliminar nota",false,()->confirm("Eliminar nota","Se borrará solo esta nota del teléfono.","Eliminar",()->{
                notes.remove(idx);persist();pop();pop();notes();
            })));
        }
    }
    @Override protected void onDestroy() {cancel=true;auth.clear();super.onDestroy();}
}
