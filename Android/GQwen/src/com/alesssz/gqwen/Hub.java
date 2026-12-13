package com.alesssz.gqwen;
import java.net.*;
import java.io.*;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
final class Hub {
    static final String EXAMPLE="Qwen/Qwen2.5-0.5B-Instruct-GGUF";
    static String path(String s)throws IOException{
        if(!s.matches("[a-zA-Z0-9_.-]+(/[a-zA-Z0-9_.-]+)*")||s.contains("..")||s.contains("/./")||s.length()>512)throw new IOException("Ruta de Hugging Face no válida.");
        return s;
    }
    static JSONObject repo(String id)throws Exception{
        if(id.split("/").length!=2)throw new IOException("Usa el formato autor/repositorio.");
        return WebPage.response(WebPage.connect("https://huggingface.co/api/models/"+path(id)+"?blobs=true"));
    }
    static InputStream download(String repo,String revision,String file)throws Exception{
        if(!revision.matches("[0-9a-f]{40}")||!file.toLowerCase(Locale.ROOT).endsWith(".gguf"))throw new IOException("Revisión o extensión no válida.");
        URL url=new URL("https://huggingface.co/"+path(repo)+"/resolve/"+revision+"/"+path(file)+"?download=true");
        for(int i=0;i<6;i++){
            String h=url.getHost().toLowerCase(Locale.ROOT);
            if(!url.getProtocol().equals("https")||url.getUserInfo()!=null||(url.getPort()!=-1&&url.getPort()!=443)||
                !(h.equals("huggingface.co")||h.endsWith(".huggingface.co")||h.endsWith(".hf.co")))throw new IOException("Destino de descarga no autorizado.");
            HttpsURLConnection c=WebPage.connect(url.toString());c.setReadTimeout(45000);c.setRequestProperty("Accept","application/octet-stream");
            int code=c.getResponseCode();
            if(code==200&&c.getContentLengthLong()<=Library.LIMIT){
                return new FilterInputStream(c.getInputStream()){@Override public void close()throws IOException{try{super.close();}finally{c.disconnect();}}};
            }
            String loc=c.getHeaderField("Location");c.disconnect();
            if(code<300||code>=400||loc==null)throw new IOException("Descarga HTTP "+code+". Solo se admiten archivos públicos de hasta 64 GiB.");
            url=new URL(url,loc);
        }throw new IOException("Demasiadas redirecciones.");
    }
}
