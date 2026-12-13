package com.alesssz.cuaderno;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

public final class MainActivity extends Documents {
    private TextView session;
    private ScrollView viewport;
    private LinearLayout list;
    private int first;
    private final Set<JSONObject> folded=new HashSet<>();
    private static final Pattern TOKENS=Pattern.compile("(?m)#[^\\n]*|'[^'\\n]*'|\"[^\"\\n]*\"|\\b(?:def|class|return|in|for|while|if|else|elif|try|except|import|from|as|with|True|False|None|and|not|or|print|len|sum|range)\\b|\\b[0-9.]+\\b");
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        home=column();window.addView(home,MATCH,MATCH);
        TextView loading=text(home,"Abriendo cuaderno…",16,muted);pad(loading,20,40);
        restore();
    }
    @Override void status(String s){if(session!=null)session.setText(s);}
    void redraw(){display(selected);}
    void after(int at){save();display(at);}
    @Override void display(int at){
        int size=book.cells.length();
        selected=Math.min(Math.max(0,at),Math.max(0,size-1));
        first=(selected/10)*10;
        home.removeAllViews();home.setBackgroundColor(bg);
        LinearLayout top=row();pad(top,4,4); add(home,top);
        add(top,action("menu","Menú",this::menu),48,48,0);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_lab);add(top,logo,34,34,0);
        space(top,6);TextView name=label(book.name,18,fg,true);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
        press(name,0,10,0,this::rename);add(top,name,0,42,1);
        add(top,action("file","Exportar copia",this::export),46,46,0);
        add(top,action("settings","Ajustes de Cuaderno",this::settings),46,46,0);
        LinearLayout strip=row();pad(strip,9,6);strip.setBackgroundColor(surface);add(home,strip);
        add(strip,chip("＋ Código",()->insert("code")),0,40,1);
        space(strip,5);add(strip,chip("＋ Texto",()->insert("markdown")),0,40,1);
        space(strip,5);add(strip,chip("▶ Todo",()->execute(0,true)),0,40,1);
        space(strip,5);add(strip,chip("Local ⌄",this::runtime),0,40,1);
        LinearLayout info=row();pad(info,13,4);add(home,info);
        session=label("Python 3.14  ·  "+size+(size==1?" celda":" celdas")+"  ·  CPU local",12,muted,false);
        add(info,session,0,WRAP,1);
        TextView stop=label("■  Detener",13,accent,true);stop.setGravity(CENTER);pad(stop,9,6);
        press(stop,0,16,0,()->{if(busy){disconnect("Sesión detenida. Las variables se liberaron.");redraw();status("Sesión detenida");}else runtime();});
        add(info,stop,WRAP,40,0);
        viewport=new ScrollView(this);viewport.setVerticalScrollBarEnabled(false);list=column();pad(list,12,4);
        viewport.addView(list);add(home,viewport,MATCH,0,1);
        if(first>0){add(list,button("↑ Anteriores",false,()->display(first-10)));space(list,12);}
        View active=null;
        for(int k=first;k<Math.min(first+10,size);k++){
            View card=render(k);if(k==selected)active=card;
        }
        if(size==0){text(list,"Añade una celda de código o texto.",16,muted);}
        if(first+10<size)add(list,button("Siguientes ↓",false,()->display(first+10)));
        space(list,12);
        add(list,button("＋ Añadir código",false,()->addAt("code",Math.min(size,first+10))));
        space(list,30);
        if(active!=null&&selected>first){
            View target=active;ScrollView sc=viewport;
            target.post(()->{if(target.getBottom()>sc.getHeight())sc.scrollTo(0,Math.max(0,target.getTop()-dp(28)));});
        }
    }
    TextView chip(String s,Runnable fn) {
        TextView v=label(s,13,fg,true);v.setGravity(CENTER);press(v,raised,17,0,fn);return v;
    }
    CharSequence highlight(String s) {
        if(!prefs.getBoolean("highlight",true))return s;
        SpannableString span=new SpannableString(s);
        Matcher m=TOKENS.matcher(s);
        while(m.find()){
            char c=m.group().charAt(0);
            int ink=c=='#'?(light?0xff4f6863:0xff91aba1):c=='\''||c=='"'?(light?0xffa23e1d:0xfff6ab91):
                Character.isDigit(c)?(light?0xff00694a:0xff90d5ae):(light?0xff4936ab:0xffb9a5fd);
            span.setSpan(new ForegroundColorSpan(ink),m.start(),m.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return span;
    }
    View render(int i) {
        JSONObject cell=book.at(i);String src=Notebook.source(cell);
        boolean code=book.code(i),isText="markdown".equals(cell.optString("cell_type"));
        LinearLayout card=column();pad(card,13,10);add(list,card);space(list,12);
        card.setBackground(round(surface,18,i==selected?accent:border));
        LinearLayout tools=row();add(card,tools);
        if(code) {
            TextView play=label("▶",16,onAccent,true);play.setGravity(CENTER);
            play.setContentDescription("Ejecutar celda "+(i+1));press(play,accent,22,0,()->execute(i,false));
            add(tools,play,40,40,0);space(tools,10);
        }
        String count=cell.isNull("execution_count")?" ":cell.optString("execution_count");
        TextView t=label((code?"[ "+count+" ]  Python":isText?"Texto":"Sin formato"),13,muted,true);
        add(tools,t,0,WRAP,1);
        add(tools,action("copy","Copiar celda "+(i+1),()->copy(src)),43,43,0);
        TextView more=label("⋮",25,fg,true); more.setGravity(CENTER);more.setContentDescription("Opciones celda "+(i+1));
        press(more,0,20,0,()->options(i));add(tools,more,40,43,0);space(card,6);
        String preview=src.length()>3500?src.substring(0,3500)+"\n…":src;
        LinearLayout lines=column();press(lines,0,9,0,()->edit(i));pad(lines,2,6);
        if(code){
            TextView codeText=label(src.isEmpty()?"Toca para escribir código…":highlight(preview),prefs.getInt("font",14),src.isEmpty()?muted:fg,false);
            codeText.setTypeface(Typeface.MONOSPACE);codeText.setLineSpacing(dp(4),1);codeText.setMaxLines(24);
            if(prefs.getBoolean("wrap",true))add(lines,codeText);
            else {HorizontalScrollView h=new HorizontalScrollView(this);h.addView(codeText);add(lines,h);}
        }else{
            String[] split=preview.split("\n",2);
            if(isText&&split[0].startsWith("#")){
                title(lines,split[0].replaceFirst("^#+\\s*",""),20);
                if(split.length>1){space(lines,6);text(lines,split[1],15,muted);}
            }else text(lines,src.isEmpty()?"Toca para escribir texto…":preview,16,fg);
        }
        add(card,lines);
        if(src.length()>3500||preview.split("\n").length>24)text(card,"Vista parcial · toca para editar",12,accent);
        space(card,5);
        String output=Notebook.output(cell);
        if(code && (!output.isEmpty()||!cell.isNull("execution_count"))){
            View rule=new View(this);rule.setBackgroundColor(border);add(card,rule,MATCH,1,0);
            LinearLayout out=row();add(card,out);
            boolean hide=folded.contains(cell);
            TextView fold=label(hide?"▸  Mostrar salida":"▾  Salida",13,accent,true);
            press(fold,0,12,0,()->{if(!folded.remove(cell))folded.add(cell);display(i);});
            add(out,fold,0,42,1);add(out,action("copy","Copiar salida "+(i+1),()->copy(output)),42,42,0);
            if(!hide){
                String display=output.length()>4000?output.substring(0,4000)+"…":output;
                TextView answer=text(card,output.isEmpty()?"Sin salida de texto":display,prefs.getInt("font",14),fg);
                answer.setTypeface(Typeface.MONOSPACE);answer.setTextIsSelectable(true);space(card,7);
                if(output.length()>4000)add(card,button("Ampliar salida",false,()->{
                    LinearLayout l=page("Salida");TextView full=text(l,output,14,fg);full.setTypeface(Typeface.MONOSPACE);full.setTextIsSelectable(true);
                }));
            }
        }
        if(animate && i==selected)appear(card,0);
        return card;
    }
    void insert(String type){addAt(type,Math.min(book.cells.length(),selected+1));}
    void addAt(String type,int i){
        if(!free())return;
        if(book.cells.length()>=Notebook.MAX_CELLS){notice("Límite de 500 celdas.");return;}
        book.insert(i,Notebook.cell(type,""));after(i);edit(i);
    }
    void edit(int i) {
        if(!free())return;
        JSONObject c=book.at(i);
        String old=Notebook.source(c);
        LinearLayout outer=column();outer.setBackgroundColor(bg);
        EditText field=input(book.code(i)?"Código Python":"Escribe tu texto",Notebook.MAX_SOURCE,true);
        field.setText(old);field.setTypeface(book.code(i)?Typeface.MONOSPACE:Typeface.DEFAULT);
        field.setTextSize(prefs.getInt("font",14)+1);field.setGravity(Gravity.TOP|Gravity.START);
        field.setBackgroundColor(surface);field.setLineSpacing(dp(4),1);
        field.setSelection(field.length());
        Runnable apply=()->{
            String newText=field.getText().toString();
            if(!old.equals(newText)){
                Notebook.put(c,"source",newText);
                if(book.code(i))Notebook.clear(c);save();
            }
            pop();display(i);
        };
        add(outer,header("Celda "+(i+1),false,this::back,"check","Guardar celda",apply));
        add(outer,field,MATCH,0,1);
        HorizontalScrollView bar=new HorizontalScrollView(this);LinearLayout keys=row();pad(keys,8,7);bar.addView(keys);add(outer,bar);
        for(String k:new String[]{"Tab","(",")","[","]",":","=","'","\"","_","#","/"}) {
            add(keys,chip(k,()->{int a=field.getSelectionStart(),b=field.getSelectionEnd();
                if(a>=0&&b>=0)field.getText().replace(Math.min(a,b),Math.max(a,b),k.equals("Tab")?"    ":k);}),46,43,0);space(keys,5);
        }
        overlay(outer,0);
        layers.peek().onDismiss=()->{
            String value=field.getText().toString();
            if(!Notebook.source(c).equals(value)){
                Notebook.put(c,"source",value);if(book.code(i))Notebook.clear(c);
                after(i);
            }
        };
        field.requestFocus();field.postDelayed(()->getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(field,1),210);
    }
    void options(int i) {
        if(!free())return;
        LinearLayout l=dialog("Celda "+(i+1));
        add(l,button("Editar",true,()->{pop();edit(i);}));
        if(i>0){space(l,9);add(l,button("Subir",false,()->{pop();book.move(i,i-1);after(i-1);}));}
        if(i+1<book.cells.length()){space(l,9);add(l,button("Bajar",false,()->{pop();book.move(i,i+1);after(i+1);}));}
        space(l,9);add(l,button("Duplicar",false,()->{
            if(book.cells.length()>=Notebook.MAX_CELLS){notice("Límite de celdas.");return;}
            pop();book.insert(i+1,Notebook.cell(book.at(i).optString("cell_type"),Notebook.source(book.at(i))));after(i+1);
        }));
        if(book.code(i)){space(l,9);add(l,button("Limpiar salida",false,()->{pop();Notebook.clear(book.at(i));after(i);}));}
        space(l,9);add(l,button("Eliminar",false,()->confirm("¿Eliminar celda?","Se quitará del borrador local.","Eliminar",()->{
            pop();book.cells.remove(i);after(Math.max(0,i-1));
        })));closeButton(l);
    }
    void rename(){
        LinearLayout l=dialog("Nombre del cuaderno");EditText e=add(l,input("Título",64,false));e.setText(book.name);space(l,14);
        add(l,button("Guardar nombre",true,()->{String s=e.getText().toString().trim().replaceAll("[/\\\\]","-");if(!s.isEmpty()){book.name=s;pop();after(selected);}}));
    }
    void menu(){
        ScrollView s=new ScrollView(this);s.setBackground(round(bg,18,0));LinearLayout l=column();pad(l,16,20);s.addView(l);
        title(l,"Cuaderno",25);space(l,18);
        option(l,"file",BLUE,1,"Abrir .ipynb","Archivos o Google Drive",()->{pop();pick();});
        option(l,"add",GREEN,0,"Nuevo cuaderno","Empezar en blanco",()->{pop();newBook();});
        option(l,"copy",YELLOW,2,"Exportar copia","Guardar en el teléfono o Drive",()->{pop();export();});
        option(l,"settings",BLUE,1,"Ajustes de Cuaderno","Opciones de esta app",this::settings);
        option(l,"globe",GREEN,0,"Google Colab","Opciones web y conexión",this::web);
        option(l,"prompt",YELLOW,2,"Índice","Ir a una celda",()->{
            LinearLayout page=page("Índice");
            for(int i=0;i<book.cells.length();i++){
                int k=i;String line=Notebook.source(book.at(i)).replace('\n',' ');
                add(page,button((i+1)+"   "+line.substring(0,Math.min(45,line.length())),false,()->{clearLayers();display(k);}));space(page,7);
            }
        });
        overlay(s,1);
    }
    void runtime() {
        LinearLayout l=dialog("Entorno de ejecución");
        option(l,"device",GREEN,0,"Python 3.14 local","CPU del teléfono · sin internet",this::pop);
        option(l,"globe",BLUE,1,"Google Colab","Abrir opciones web",this::web);
        text(l,"Las variables se comparten entre celdas hasta reiniciar o cerrar el proceso. Límite local de 40 s por celda. No incluye PyTorch, paquetes de Colab ni GPU.",14,muted);
        space(l,18);add(l,button("Reiniciar Python",false,()->confirm("¿Reiniciar?","Se liberarán las variables. Se conserva el código.","Reiniciar",()->{disconnect("Python reiniciado");pop();})));closeButton(l);
    }
    void web() {
        LinearLayout l=dialog("Google Colab");
        text(l,"Opciones del servicio web",16,fg);space(l,10);
        text(l,"Para usar tu sesión de Google, una GPU o bibliotecas de Colab, exporta primero una copia a Drive. Ábrela en Colab y cambia el entorno desde allí. Esta app no inicia máquinas ni sube tu código por su cuenta.",14,muted);
        space(l,18);add(l,button("Exportar .ipynb",false,()->{clearLayers();export();}));
        space(l,9);add(l,button("Abrir Colab en la web ↗",true,()->browse("https://colab.research.google.com/")));
        space(l,9);add(l,button("Ayuda de Colab ↗",false,()->browse("https://research.google.com/colaboratory/faq.html")));closeButton(l);
    }
    void browse(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(ActivityNotFoundException e){notice("No hay navegador disponible.");}}
    void toggle(LinearLayout l,String key,String name,boolean def){
        Switch sw=new Switch(this);sw.setTextColor(fg);sw.setTextSize(15);sw.setText(name);sw.setMinHeight(dp(50));sw.setChecked(prefs.getBoolean(key,def));
        sw.setOnCheckedChangeListener((v,b)->{prefs.edit().putBoolean(key,b).apply();colors();redraw();});add(l,sw);
    }
    void settings() {
        LinearLayout l=dialog("Ajustes de Cuaderno");text(l,"Solo en este teléfono",14,muted);heading(l,"Tema");
        String[] themes={"Sistema","Claro","Oscuro","AMOLED"};
        for(int r=0;r<2;r++){LinearLayout row=row();add(l,row);for(int c=0;c<2;c++){
            int k=r*2+c;add(row,button(themes[k],prefs.getInt("theme",0)==k,()->{
                prefs.edit().putInt("theme",k).apply();clearLayers();colors();redraw();settings();
            }),0,WRAP,1);if(c==0)space(row,6);
        }space(l,6);}
        LinearLayout font=row();add(l,font);TextView size=label("Código · "+prefs.getInt("font",14)+" sp",15,fg,true);add(font,size,0,WRAP,1);
        for(int delta:new int[]{-1,1}){
            add(font,chip(delta<0?"A−":"A+",()->{int f=Math.max(11,Math.min(23,prefs.getInt("font",14)+delta));prefs.edit().putInt("font",f).apply();size.setText("Código · "+f+" sp");redraw();}),48,44,0);space(font,4);
        }
        toggle(l,"wrap","Ajustar líneas",true);toggle(l,"highlight","Resaltar Python",true);
        toggle(l,"motion","Animaciones",true);toggle(l,"private","Exportar sin salidas",false);
        text(l,"El borrador local conserva las salidas. Los cambios se guardan al salir del editor de cada celda.",13,muted);
        space(l,12);add(l,button("Licencia de Python",false,()->{
            try{String license=Notebook.read(getAssets().open("py/LICENSE.txt"));text(page("Python"),license,13,muted);}
            catch(Exception e){notice("No se pudo leer la licencia.");}
        }));closeButton(l);
    }
}
