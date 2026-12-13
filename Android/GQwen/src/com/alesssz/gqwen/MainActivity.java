package com.alesssz.gqwen;

import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.function.IntConsumer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONArray;

public final class MainActivity extends Workspace {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        initialize(state);
        buildHome();
        openChat(draft,-1);
        auth.handle(getIntent());
    }
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i); auth.handle(i);
    }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (layers.isEmpty()) { colors(); buildHome(); }
    }
    LinearLayout grid(LinearLayout parent) {
        LinearLayout r=new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec,int heightSpec) {
                super.onMeasure(widthSpec,heightSpec);
                // Measure text at its actual width first. A ScrollView gives its
                // children unlimited height, so MATCH_PARENT would collapse.
                for (int i=0;i<getChildCount();i++) {
                    View child=getChildAt(i);
                    if (!(child instanceof Space) && child.getMeasuredHeight()<getMeasuredHeight())
                        child.measure(View.MeasureSpec.makeMeasureSpec(child.getMeasuredWidth(),View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(getMeasuredHeight(),View.MeasureSpec.EXACTLY));
                }
            }
        };
        r.setGravity(Gravity.TOP);add(parent,r);space(parent,13);return r;
    }
    @Override void buildHome() {
        if (home!=null) window.removeView(home);
        home=column();
        home.setBackgroundColor(bg);
        window.addView(home,0,new FrameLayout.LayoutParams(MATCH,MATCH));
        add(home,header("GQwen",true,this::drawer,"user","Perfil",this::profile));
        LinearLayout l=scroll(home,Math.max(20,(width()-620)/2));
        GradientDrawable wash=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{light?0xffe0ecff:0xff202d48, bg});
        wash.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        wash.setGradientCenter(.93f,.18f); wash.setGradientRadius(dp(260));
        if(prefs.getInt("theme",0)!=3)l.setBackground(wash);
        space(l,8);
        SpannableString heading=new SpannableString("GQwen Intelligence");
        heading.setSpan(new ForegroundColorSpan(accent),6,heading.length(),0);
        add(l,label(heading,23,fg,true));
        space(l,8);
        text(l,files.ready(false)?(files.label()+(files.ready(true)?" + LoRA":" · Local")):"Tus chats y notas se guardan en este dispositivo.",14,muted);
        space(l,22);
        LinearLayout chat=option(l,"chat",RED,0,"Chat local",files.ready(false)?"Conversar sin conexión":"Escribe o resuelve un cálculo",()->openChat(draft,-1));
        LinearLayout models=option(l,"models",BLUE,1,"Modelos",files.ready(false)?"Ver archivos y memoria":"Gestiona tus archivos GGUF",this::models);
        space(l,14); title(l,"Herramientas",19); space(l,15);
        LinearLayout a=grid(l);
        tile(a,"globe",GREEN,0,"Buscar en la web","Consulta fuentes y usa el texto en el chat",false,this::search);
        space(a,13);
        tile(a,"note",YELLOW,2,"Notas","Guarda ideas para tus conversaciones",false,this::notes);
        LinearLayout b=grid(l);
        tile(b,"prompt",BLUE,1,"Plantillas","Empieza con una pregunta guiada",false,this::prompts);
        space(b,13);
        tile(b,"calc",RED,0,"Calculadora","Resuelve operaciones sin conexión",false,this::calculator);
        LinearLayout c=grid(l);
        tile(c,"clock",YELLOW,2,"Historial","Retoma un chat guardado",false,this::history);
        space(c,13);
        tile(c,"device",GREEN,0,"Dispositivo","Revisa memoria y temperatura",false,this::device);
        space(l,5);
        option(l,"out",BLUE,1,"Abrir ChatGPT","Se abre aparte, sin enviar tu chat",()->external("https://chatgpt.com/"));
        appear(chat,0); appear(models,45); appear(a,85); appear(b,125); appear(c,165);
        if(!layers.isEmpty()) home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    @Override void drawer() {
        ScrollView s=new ScrollView(this);
        GradientDrawable d=round(light?0xfff8f9ff:0xff1b1c1f,0,0);
        float corner=dp(22); d.setCornerRadii(new float[]{0,0,corner,corner,corner,corner,0,0});
        s.setBackground(d);
        LinearLayout l=column(); pad(l,14,17); s.addView(l);
        LinearLayout r=row(); add(l,r);
        space(r,5); add(r,label("GQwen",19,fg,true),0,WRAP,1);
        add(r,action("close","Cerrar menú",this::pop),48,48,0); space(l,14);
        LinearLayout a=grid(l);
        tile(a,"settings",BLUE,1,"Ajustes","Tema y conversación",true,this::settings); space(a,12);
        tile(a,"models",GREEN,0,"Modelos","Archivos locales",true,this::models);
        LinearLayout b=grid(l);
        tile(b,"bell",RED,0,"Avisos","Actividad de la app",true,this::notifications); space(b,12);
        tile(b,"clock",YELLOW,2,"Historial","Tus conversaciones",true,this::history);
        LinearLayout c=grid(l);
        tile(c,"user",BLUE,1,"Cuenta","Perfil personal",true,this::profile); space(c,12);
        tile(c,"shield",GREEN,0,"Privacidad","Datos y permisos",true,this::privacy);
        heading(l,"Conversaciones");
        add(l,button("Ver todas",false,this::history));space(l,10);
        for(int i=chats.length()-1;i>=Math.max(0,chats.length()-7);i--){
            JSONArray chain=chats.optJSONArray(i);int k=i;
            if(chain!=null&&chain.length()>0)add(l,button(shorten(chain.optJSONObject(0).optString("q"),40),false,()->openChat("",k)));
        }
        space(l,8);add(l,button("Más herramientas",false,this::clearLayers));
        overlay(s,1); appear(a,60); appear(b,95); appear(c,130);
    }
    void segments(LinearLayout l,String[] choices,int selected,IntConsumer tap) {
        LinearLayout group=column(); add(l,group);
        LinearLayout line=null;
        boolean compact=width()<380 || getResources().getConfiguration().fontScale>1.05f;
        for(int i=0;i<choices.length;i++) {
            if (i==0 || (compact && i==2)) { line=row(); add(group,line); if(i==0 && compact)space(group,6); }
            int idx=i;
            TextView v=label(choices[i],13,i==selected?onAccent:fg,true);
            v.setGravity(CENTER); v.setMinHeight(dp(46)); v.setSelected(i==selected); pad(v,2,8);
            press(v,i==selected?accent:0,22,i==selected?0:border,()->tap.accept(idx));
            if (line.getChildCount()>0)space(line,4); add(line,v,0,WRAP,1);
        }
    }
    void settings() {
        LinearLayout l=dialog("Configuración");
        text(l,"GQwen 0.2.0",13,muted);
        heading(l,"Tema");
        segments(l,Core.THEMES,prefs.getInt("theme",0),i->{
            prefs.edit().putInt("theme",i).apply();
            clearLayers(); colors(); buildHome(); settings();
        });
        heading(l,"Modo del chat");
        segments(l,Core.MODES,mode(),i->{setMode(i);pop();settings();});
        space(l,10); text(l,"Auto ajusta el largo de la respuesta según tu consulta y el estado del teléfono.",13,muted);
        space(l,18);
        Switch sw=new Switch(this); sw.setText("Animaciones"); sw.setTextColor(fg);
        sw.setChecked(animate); sw.setMinHeight(dp(48)); sw.setTextSize(16);
        sw.setOnCheckedChangeListener((v,isOn)->{animate=isOn;prefs.edit().putBoolean("motion",isOn).apply();});
        add(l,sw); space(l,12);
        add(l,button("Privacidad y licencias",false,this::privacy)); closeButton(l);
    }
    void privacy() {
        LinearLayout l=page("Privacidad");
        title(l,"En este dispositivo",19); space(l,9);
        text(l,"El historial y las notas se cifran con una clave de Android. La app no los sincroniza ni los usa para entrenar. Al desinstalarla se pierden las copias locales.",15,muted);
        heading(l,"Conexiones");
        text(l,"La búsqueda solo envía la consulta que confirmes. Al abrir un enlace externo, tu navegador o la app elegida gestiona la conexión. Los archivos seleccionados desde un proveedor en la nube pueden necesitar datos.",15,muted);
        heading(l,"Licencias");
        text(l,"GQwen para Android · Apache 2.0\nMotor de texto local · llama.cpp",14,muted);
        space(l,12);
        try (InputStream in=getAssets().open("llama.txt")) {
            byte[] bytes=new byte[4096]; int n=in.read(bytes);
            if(n>0)text(l,new String(bytes,0,n,StandardCharsets.UTF_8),12,muted);
        } catch(IOException e) { notice("No se pudo abrir la licencia."); }
    }
    void notifications() {
        LinearLayout l=page("Notificaciones");
        if (events.isEmpty()) {
            space(l,28);
            TextView t=text(l,"Sin avisos por ahora",16,muted);t.setGravity(CENTER);
        } else for(String event:events) { text(l,event,15,fg); space(l,18); }
    }
    void profile() {
        LinearLayout l=dialog("Cuenta");
        if(auth.email!=null) {
            text(l, auth.email,15,fg);
            space(l,10); text(l,"Sesión temporal. Los chats permanecen en tu teléfono.",14,muted);
            space(l,18); add(l,button("Cerrar sesión local",false,()->{auth.clear();pop();}));
        } else {
            text(l,"Perfil local",17,fg); space(l,8);
            text(l,"Puedes usar GQwen sin iniciar sesión.",15,muted);
            if(auth.enabled()) {
                space(l,20); add(l,button("Continuar con Google",true,()->auth.start(true)));
                space(l,10); add(l,button("Continuar con correo",false,()->auth.start(false)));
            } else {
                space(l,18); text(l,"El acceso con Google y correo aún no está configurado en esta versión.",14,muted);
            }
        }
        closeButton(l);
    }
    @Override void modePicker(Runnable changed) {
        LinearLayout l=dialog("Modo de respuesta");
        String[] desc={"Ajusta el límite según la consulta","Hasta 128 tokens","Hasta 320 tokens","Hasta 640 tokens"};
        for(int i=0;i<4;i++) {
            int selected=i;
            option(l,mode()==i?"check":"chat",mode()==i?GREEN:BLUE,0,Core.MODES[i],desc[i],()->{setMode(selected);pop();changed.run();});
        }
        text(l,"Con ahorro de batería o calor, se reduce el límite. La profundidad del razonamiento híbrido sigue en pruebas.",13,muted);
        closeButton(l);
    }
}
