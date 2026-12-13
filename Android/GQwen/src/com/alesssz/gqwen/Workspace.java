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
        files=new ModelFiles(getFilesDir());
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
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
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
        if((code!=BASE && code!=ADAPTER)|| !importing.compareAndSet(false,true))return;
        cancel=false;
        LinearLayout d=dialog("Verificar archivo");
        progress=text(d,"Preparando la copia local…",14,muted);
        space(d,16); add(d,new ProgressBar(this, null,android.R.attr.progressBarStyleHorizontal));
        ((ProgressBar)d.getChildAt(d.getChildCount()-1)).setIndeterminate(true);
        space(d,18);add(d,button("Cancelar",false,this::pop));
        Layer screen=layers.peek();screen.onDismiss=()->cancel=true;
        worker.execute(()->{
            String msg;
            try (InputStream in=getContentResolver().openInputStream(u)) {
                String hash=files.install(in,code==ADAPTER,()->cancel,mb->runOnUiThread(()->{
                    if(screen==layers.peek())progress.setText("Verificando SHA-256 · "+mb+" MiB");
                }));
                msg="Archivo verificado · "+hash.substring(0,12);
            } catch(InterruptedIOException e) {msg="Copia cancelada";}
            catch(Exception e) {msg=e.getClass()==IOException.class && e.getMessage()!=null && e.getMessage().startsWith("La huella")?
                e.getMessage():"No se pudo importar. Revisa el archivo y el espacio disponible.";}
            String result=msg;
            importing.set(false);
            runOnUiThread(()->{
                if (isDestroyed()) return;
                if(screen==layers.peek()) { pop(); if(!layers.isEmpty())pop(); models(); }
                event(result);buildHome();
            });
        });
    }
    @Override void models() {
        LinearLayout l=page("Modelos");
        title(l,"Motor local",20);space(l,8);
        text(l,"CPU · ARM64 · llama.cpp",14,muted);space(l,18);
        option(l,files.ready(false)?"check":"file",BLUE,1,"Gemma 4 E4B",files.ready(false)?"Base verificada":"Importar GGUF Q4_K_M · 4,64 GiB",()->picker(BASE));
        option(l,files.ready(true)?"check":"add",GREEN,0,"GQwen LoRA",files.ready(true)?"Adaptador verificado":"Importar adaptador v0.3 · 33,3 MiB",()->picker(ADAPTER));
        space(l,8);text(l,"Solo se admiten los dos archivos de referencia. Se verifica la huella SHA-256 antes de guardar una copia privada. Tus originales se conservan.",14,muted);
        space(l,18);add(l,button("Cómo importar",false,()->{
            LinearLayout d=dialog("Importar desde Archivos");
            text(d,"1. Elige gemma-4-E4B-it-Q4_K_M.gguf en la fila de Gemma. Deja al menos 5 GiB de almacenamiento libre.\n\n2. Para activar tu adaptador, elige GQwen-v0.3-LoRA.gguf en la segunda fila.\n\n3. Espera la verificación de cada archivo con la app abierta. Si usas Drive, puede necesitar internet.",14,muted);
            space(d,15);add(d,button("Ver base en Hugging Face",false,()->external(Core.BASE_URL)));closeButton(d);
        }));
        heading(l,"Antes de empezar");
        text(l,"El motor de texto es experimental. El adaptador personaliza la base. Los módulos híbridos del laboratorio todavía no están incluidos.",14,muted);
        space(l,15);add(l,button("Revisar el dispositivo",false,this::device));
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
