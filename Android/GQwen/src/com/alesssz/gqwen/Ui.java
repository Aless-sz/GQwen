package com.alesssz.gqwen;

import android.app.Activity;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.ArrayDeque;

abstract class Ui extends Activity {
    static final int MATCH=-1, WRAP=-2, CENTER=Gravity.CENTER, MID=Gravity.CENTER_VERTICAL;
    static final int BLUE=0xff477dec, RED=0xffdc4a43, GREEN=0xff208b58, YELLOW=0xffffcd50;
    int bg, surface, raised, fg, muted, accent, onAccent, border, bar;
    boolean light, animate;
    FrameLayout window;
    LinearLayout home;
    SharedPreferences prefs;
    final Handler main=new Handler(Looper.getMainLooper());
    final ArrayDeque<Layer> layers=new ArrayDeque<>();
    final PathInterpolator easing=new PathInterpolator(.18f,.86f,.24f,1f);
    static final class Layer {
        FrameLayout shade;
        View panel;
        int kind;
        Runnable onDismiss = () -> {};
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("display", MODE_PRIVATE);
        getWindow().setDecorFitsSystemWindows(false);
        window=new FrameLayout(this);
        setContentView(window);
        window.setOnApplyWindowInsetsListener((v,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);
            return WindowInsets.CONSUMED;
        });
        colors();
        if (Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
    }
    void colors() {
        int theme=prefs.getInt("theme",0);
        light=theme==1 || (theme==0 && (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)!=Configuration.UI_MODE_NIGHT_YES);
        animate=prefs.getBoolean("motion",true);
        bg=light?0xfff6f8fc:theme==3?Color.BLACK:0xff131416;
        surface=light?Color.WHITE:theme==3?0xff151517:0xff212225;
        raised=light?0xffe8edf6:theme==3?0xff202124:0xff303136;
        bar=light?0xfff6f8fc:theme==3?Color.BLACK:0xff131416;
        fg=light?0xff181c23:0xfff3f3f7;
        muted=light?0xff52596a:0xffbfc3cb;
        accent=light?0xff2058ac:0xffa8c7ff;
        onAccent=light?Color.WHITE:0xff092a54;
        border=light?0xffd9deea:0xff3e4147;
        window.setBackgroundColor(bg);
        int flags=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (getWindow().getInsetsController()!=null) getWindow().getInsetsController().setSystemBarsAppearance(light?flags:0,flags);
    }
    int dp(float d) { return Math.round(d*getResources().getDisplayMetrics().density); }
    int dim(int n) { return n<0?n:dp(n); }
    int width() { return getResources().getConfiguration().screenWidthDp; }
    void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout row() { LinearLayout l=new LinearLayout(this); l.setGravity(MID); return l; }
    <T extends View> T add(LinearLayout l,T v,int w,int h,float weight) {
        l.addView(v,new LinearLayout.LayoutParams(dim(w),dim(h),weight)); return v;
    }
    <T extends View> T add(LinearLayout l,T v) { return add(l,v,MATCH,WRAP,0); }
    void space(LinearLayout l,int n) {
        if (l.getOrientation()==LinearLayout.VERTICAL) add(l,new Space(this),1,n,0);
        else add(l,new Space(this),n,1,0);
    }
    void flex(LinearLayout l) { add(l,new Space(this),0,0,1); }
    TextView label(CharSequence s,float size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(TypedValue.COMPLEX_UNIT_SP,size); t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setIncludeFontPadding(false); t.setLineSpacing(dp(2),1);
        return t;
    }
    TextView text(LinearLayout l,String s,float size,int color) { return add(l,label(s,size,color,false)); }
    TextView title(LinearLayout l,String s,float size) { return add(l,label(s,size,fg,true)); }
    void heading(LinearLayout l,String s) { space(l,25); title(l,s,19); space(l,15); }
    GradientDrawable round(int color,int radius,int stroke) {
        GradientDrawable r=new GradientDrawable(); r.setColor(color); r.setCornerRadius(dp(radius));
        if (stroke!=0) r.setStroke(dp(1),stroke); return r;
    }
    void press(View v,int color,int radius,int stroke,Runnable action) {
        RippleDrawable ripple=new RippleDrawable(ColorStateList.valueOf(light?0x22000000:0x28ffffff),
            round(color,radius,stroke),round(Color.WHITE,radius,0));
        v.setBackground(ripple); v.setFocusable(true); v.setClickable(true);
        v.setOnClickListener(view -> {
            if (animate) {
                view.setScaleX(.966f); view.setScaleY(.966f);
                view.animate().scaleX(1f).scaleY(1f).setDuration(230).setInterpolator(easing).start();
            }
            action.run();
        });
    }
    Glyph icon(String name,int color,int fill,int mask) {
        Glyph g=new Glyph(this,name,color,fill,mask); g.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); return g;
    }
    void badge(LinearLayout l,String id,int color,int mask,int size) {
        add(l,icon(id,color==YELLOW?0xff4c3807:Color.WHITE,color,mask),size,size,0);
    }
    FrameLayout action(String icon,String desc,Runnable fn) {
        FrameLayout b=new FrameLayout(this); b.setContentDescription(desc);
        b.addView(icon(icon,fg,0,0),new FrameLayout.LayoutParams(dp(24),dp(24),CENTER));
        press(b,0,25,0,fn); return b;
    }
    TextView button(String s,boolean primary,Runnable fn) {
        TextView b=label(s,15,primary?onAccent:accent,true);
        b.setGravity(CENTER); b.setMinHeight(dp(48)); pad(b,16,12);
        press(b,primary?accent:0,26,primary?0:border,fn); return b;
    }
    EditText input(String hint, int max,boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setHintTextColor(muted); e.setTextColor(fg); e.setTextSize(16);
        e.setSingleLine(!multiline);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setBackground(round(raised,20,border)); pad(e,16,13); e.setMinHeight(dp(52));
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        return e;
    }
    void hideKeyboard() { getSystemService(InputMethodManager.class).hideSoftInputFromWindow(window.getWindowToken(),0); }
    void notice(String s) { Toast.makeText(this,s,Toast.LENGTH_SHORT).show(); }
    void copy(String s) {
        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("GQwen",s));
        if(Build.VERSION.SDK_INT<33) notice("Copiado");
    }
    LinearLayout header(String name,boolean front,Runnable left,String right,String desc,Runnable fn) {
        LinearLayout r=row(); r.setBackgroundColor(bar); pad(r,6,4);
        add(r,action(front?"menu":"back",front?"Menú":"Volver",left),48,48,0);
        LinearLayout center=row(); center.setGravity(CENTER);
        if(front) {
            ImageView q=new ImageView(this); q.setImageResource(R.drawable.ic_q);
            add(center,q,35,35,0); space(center,5);
        }
        TextView t=label(name,front?19:17,fg,true);
        t.setMaxLines(1); t.setEllipsize(TextUtils.TruncateAt.END);
        add(center,t,WRAP,WRAP,0);
        add(r,center,0,WRAP,1);
        if(fn!=null) add(r,action(right,desc,fn),48,48,0); else space(r,48);
        return r;
    }
    LinearLayout scroll(LinearLayout outer,int inset) {
        ScrollView s=new ScrollView(this); s.setVerticalScrollBarEnabled(false);
        LinearLayout l=column();
        s.addView(l,new ScrollView.LayoutParams(MATCH,WRAP));
        l.setPadding(dp(inset),dp(16),dp(inset),dp(30));
        add(outer,s,MATCH,0,1); return l;
    }
    LinearLayout option(LinearLayout l,String id,int color,int mask,String name,String desc,Runnable tap) {
        LinearLayout r=row(); press(r,surface,21,0,tap); pad(r,17,18);
        badge(r,id,color,mask,39); space(r,14);
        LinearLayout body=column(); title(body,name,16);
        if(!desc.isEmpty()) {space(body,4); text(body,desc,13,muted);}
        add(r,body,0,WRAP,1); space(r,5);
        add(r,icon("next",muted,0,0),18,18,0);
        add(l,r); space(l,10); return r;
    }
    LinearLayout tile(LinearLayout l,String id,int color,int mask,String name,String desc,boolean outline,Runnable fn) {
        LinearLayout box=column();
        press(box,outline?0:surface,22,outline?border:0,fn); pad(box,16,17);
        badge(box,id,color,mask,outline?33:39);
        space(box,outline?18:23); title(box,name,16); space(box,6);
        text(box,desc,13,muted); box.setMinimumHeight(dp(outline?135:158));
        add(l,box,0,WRAP,1); return box;
    }
    void appear(View v,int delay) {
        if (!animate) return;
        v.setTranslationY(dp(14)); v.setAlpha(0);
        v.animate().translationY(0).alpha(1).setInterpolator(easing).setStartDelay(delay).setDuration(370).start();
    }
    void overlay(View panel,int kind) {
        hideKeyboard();
        Layer layer=new Layer(); layer.shade=new FrameLayout(this); layer.panel=panel; layer.kind=kind;
        final FrameLayout shade=layer.shade;
        if (kind!=0) {
            shade.setBackgroundColor(0x99000000);
            shade.setOnClickListener(v->{if(layers.peek()==layer)pop();});
        }
        int w=kind==1?dp(Math.min(360,Math.round(width()*.86f))):kind==2?dp(Math.min(420,width()-40)):MATCH;
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(w,kind==2?WRAP:MATCH,kind==1?Gravity.START:CENTER);
        if(kind==2) { params.topMargin=dp(18); params.bottomMargin=dp(18); }
        panel.setClickable(true); shade.addView(panel,params);
        View old=layers.isEmpty()?home:layers.peek().shade;
        if(old!=null)old.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if(kind==0 && old!=null)old.setVisibility(View.INVISIBLE);
        layers.push(layer);
        window.addView(shade,MATCH,MATCH);
        if(animate) {
            shade.setAlpha(0); shade.animate().alpha(1).setDuration(190).start();
            panel.setTranslationX(kind==1?-w:kind==0?dp(52):0);
            if(kind==2) {panel.setScaleX(.91f);panel.setScaleY(.91f);panel.setTranslationY(dp(17));}
            panel.animate().translationX(0).translationY(0).scaleX(1).scaleY(1).setDuration(310).setInterpolator(easing).start();
        }
    }
    void pop() {
        if(layers.isEmpty()) return;
        hideKeyboard();
        Layer old=layers.pop(); old.onDismiss.run();
        View next=layers.isEmpty()?home:layers.peek().shade;
        if(next!=null) {next.setVisibility(View.VISIBLE);next.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
        if(!animate) {window.removeView(old.shade);return;}
        old.shade.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        old.panel.animate().cancel();
        if (old.kind==2) old.panel.animate().scaleX(.94f).scaleY(.94f).translationY(dp(16)).setDuration(165).start();
        else old.panel.animate().translationX(old.kind==1?-old.panel.getWidth():dp(45)).setDuration(185).start();
        old.shade.animate().alpha(0).setDuration(185).withEndAction(()->window.removeView(old.shade)).start();
    }
    void clearLayers() {
        while(!layers.isEmpty()) {Layer x=layers.pop();x.onDismiss.run();window.removeView(x.shade);}
        if(home!=null) {home.setVisibility(View.VISIBLE);home.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
    }
    LinearLayout page(String title) {
        LinearLayout root=column(); root.setBackgroundColor(bg);
        add(root,header(title,false,this::pop,null,null,null));
        LinearLayout area=scroll(root,20); overlay(root,0); return area;
    }
    LinearLayout dialog(String title) {
        ScrollView s=new ScrollView(this); s.setBackground(round(light?Color.WHITE:0xff323337,24,0));
        LinearLayout content=column(); pad(content,21,23); s.addView(content);
        title(content,title,23); space(content,11); overlay(s,2); return content;
    }
    void closeButton(LinearLayout l) {
        LinearLayout r=row(); flex(r); add(r,button("Cerrar",true,this::pop),WRAP,WRAP,0);
        space(l,20); add(l,r);
    }
    void confirm(String title,String body,String yes,Runnable action) {
        LinearLayout content=dialog(title); text(content,body,15,muted);
        space(content,21); LinearLayout r=row();
        add(r,button("Cancelar",false,this::pop),0,WRAP,1); space(r,9);
        add(r,button(yes,true,()->{pop();action.run();}),0,WRAP,1); add(content,r);
    }
    void back() { if(!layers.isEmpty()) pop(); else moveTaskToBack(true); }
    @SuppressWarnings("deprecation") @Override public void onBackPressed() { back(); }
}
