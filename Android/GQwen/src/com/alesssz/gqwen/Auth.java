package com.alesssz.gqwen;

import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Base64;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Optional hosted Auth0 Universal Login. No embedded password form or client secret.
 * Register the native client and add its callback filter only in a configured build. */
final class Auth {
    static final String DOMAIN="", CLIENT="";
    static final String CALLBACK="com.alesssz.gqwen://login/callback";
    private final Workspace ui;
    private String verifier, state;
    private long started, epoch;
    String email;
    Auth(Workspace activity){ui=activity;}
    boolean enabled(){return DOMAIN.matches("[a-z0-9.-]+\\.auth0\\.com") && CLIENT.matches("[A-Za-z0-9_-]{16,128}");}
    String url64(byte[] b){return Base64.encodeToString(b,Base64.NO_PADDING|Base64.NO_WRAP|Base64.URL_SAFE);}
    String random(){byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);return url64(bytes);}
    void clear(){verifier=null;state=null;email=null;epoch++;}
    void start(boolean google) {
        if(!enabled())return;
        clear();
        try {
            verifier=random();state=random();started=SystemClock.elapsedRealtime();
            String challenge=url64(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
            Uri.Builder u=Uri.parse("https://"+DOMAIN+"/authorize").buildUpon()
                .appendQueryParameter("client_id",CLIENT).appendQueryParameter("response_type","code")
                .appendQueryParameter("scope","openid email").appendQueryParameter("redirect_uri",CALLBACK)
                .appendQueryParameter("state",state).appendQueryParameter("prompt","login")
                .appendQueryParameter("connection",google?"google-oauth2":"Username-Password-Authentication")
                .appendQueryParameter("code_challenge",challenge).appendQueryParameter("code_challenge_method","S256");
            ui.external(u.build().toString());
        }catch(Exception e){clear();ui.notice("No se pudo iniciar sesión.");}
    }
    void handle(Intent i) {
        if(!enabled() || state==null || i==null || i.getData()==null)return;
        Uri u=i.getData();
        if(!u.isHierarchical() || !CALLBACK.equals(u.buildUpon().clearQuery().fragment(null).build().toString())
            || !state.equals(u.getQueryParameter("state")) || SystemClock.elapsedRealtime()-started>300000)return;
        String code=u.getQueryParameter("code"),v=verifier;
        clear(); long request=epoch;
        if(code==null || code.length()>4096){ui.notice("Acceso cancelado.");return;}
        ui.worker.execute(()->{
            try {
                HttpsURLConnection c=WebPage.connect("https://"+DOMAIN+"/oauth/token");
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
                String form="grant_type=authorization_code&client_id="+CLIENT+"&code_verifier="+v+"&redirect_uri="+Uri.encode(CALLBACK)+"&code="+Uri.encode(code);
                try(OutputStream out=c.getOutputStream()){out.write(form.getBytes(StandardCharsets.UTF_8));}
                String token=WebPage.response(c).getString("access_token");
                HttpsURLConnection user=WebPage.connect("https://"+DOMAIN+"/userinfo");
                user.setRequestProperty("Authorization","Bearer "+token);
                JSONObject info=WebPage.response(user);
                if(!info.optBoolean("email_verified") || info.optString("sub").isEmpty())throw new SecurityException();
                String address=info.getString("email");
                ui.runOnUiThread(()->{if(epoch==request && !ui.isDestroyed()){email=address;ui.clearLayers();ui.notice("Acceso verificado.");}});
            }catch(Exception e){ui.runOnUiThread(()->{if(epoch==request)ui.notice("No se pudo verificar el acceso.");});}
        });
    }
}
