package com.alesssz.gqwen;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

/** Foreground, opt-in installation of the two pinned laboratory artifacts. */
public final class GgufInstaller {
    private GgufInstaller() {}
    public static final String BASE_NAME = "gemma-4-E4B-it-Q4_K_M.gguf";
    public static final String LORA_NAME = "GQwen-v0.3-LoRA.gguf";
    private static final String BASE_URL =
            "https://huggingface.co/unsloth/gemma-4-E4B-it-GGUF/resolve/bfc15c382204943c3a8fff0c750b94ae2364d7a3/" + BASE_NAME;
    public static File destination(File directory, boolean lora) {
        return new File(directory, lora ? LORA_NAME : BASE_NAME);
    }
    static boolean allowedUrl(URL u) {
        String h=u.getHost().toLowerCase(Locale.ROOT);
        return u.getProtocol().equals("https") && u.getUserInfo()==null &&
                (u.getPort()==-1 || u.getPort()==443) &&
                (h.equals("huggingface.co") || h.endsWith(".huggingface.co") ||
                 h.equals("hf.co") || h.endsWith(".hf.co"));
    }
    private static void checkCancelled(BooleanSupplier cancelled) throws IOException {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new InterruptedIOException("Cancelled");
    }
    static String hex(byte[] bytes) {
        StringBuilder b=new StringBuilder(64);
        for (byte x:bytes) b.append(String.format(Locale.ROOT,"%02x",x & 255));
        return b.toString();
    }
    private static void checkDirectory(File dir) throws IOException {
        if ((!dir.isDirectory() && !dir.mkdirs()) || !dir.isDirectory())
            throw new IOException("Cannot create private directory");
    }
    private static boolean verifyExisting(File file,long size,String sha,BooleanSupplier cancelled) throws Exception {
        if (!file.isFile() || file.length()!=size) return false;
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        long count=0;
        try(InputStream in=new BufferedInputStream(new FileInputStream(file))) {
            byte[] buf=new byte[256*1024];
            for(int n;(n=in.read(buf))!=-1;) {
                checkCancelled(cancelled);
                if ((count+=n)>size) return false;
                hash.update(buf,0,n);
            }
        }
        return count==size && hex(hash.digest()).equals(sha);
    }
    // Package-private so fixture tests exercise the identical write/verify/commit path.
    static synchronized File install(InputStream input, File dest, long size, String sha,
                                     BooleanSupplier cancelled, LongConsumer progress) throws Exception {
        if(input==null || size<=0 || !sha.matches("[a-f0-9]{64}")) throw new IOException("Invalid source");
        checkCancelled(cancelled);
        checkDirectory(dest.getParentFile());
        if (dest.exists()) {
            if (verifyExisting(dest,size,sha,cancelled)) { progress.accept(size); return dest; }
            throw new IOException("Existing file differs; preserved");
        }
        if (dest.getParentFile().getUsableSpace()<size+128L*GgufPilotSpec.MIB)
            throw new IOException("Insufficient disk space");
        File part = File.createTempFile("install-", ".part", dest.getParentFile());
        long count=0, next=0;
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try {
            try(FileOutputStream out=new FileOutputStream(part)) {
                byte[] buf=new byte[256*1024];
                for(;;) {
                    checkCancelled(cancelled);
                    int n=input.read(buf);
                    if(n==-1) break;
                    if(n==0) throw new IOException("No data");
                    if(n>size-count) throw new IOException("Oversized file");
                    count+=n; hash.update(buf,0,n); out.write(buf,0,n);
                    if(count>=next) { progress.accept(count); next=count+16L*GgufPilotSpec.MIB; }
                }
                if(count!=size || !hex(hash.digest()).equals(sha)) throw new IOException("SHA-256 or size mismatch");
                out.getFD().sync();
            }
            checkCancelled(cancelled);
            if(dest.exists()) throw new IOException("Destination already exists");
            // Same private filesystem; never deliberately replace an existing verified file.
            Files.move(part.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE);
            progress.accept(count);
            return dest;
        } finally {
            Files.deleteIfExists(part.toPath());
        }
    }
    public static synchronized File importLora(InputStream input,File dir,BooleanSupplier cancelled,
                                                LongConsumer progress) throws Exception {
        return install(input,destination(dir,true),GgufPilotSpec.LORA_BYTES,GgufPilotSpec.LORA_SHA,cancelled,progress);
    }
    public static synchronized File downloadBase(File dir,BooleanSupplier cancelled,
                                                  LongConsumer progress) throws Exception {
        File dest=destination(dir,false);
        checkCancelled(cancelled);
        checkDirectory(dir);
        if(dest.exists()) {
            if(verifyExisting(dest,GgufPilotSpec.BASE_BYTES,GgufPilotSpec.BASE_SHA,cancelled)) {
                progress.accept(GgufPilotSpec.BASE_BYTES);return dest;
            }
            throw new IOException("Existing file differs; preserved");
        }
        if(dir.getUsableSpace()<GgufPilotSpec.BASE_BYTES+128L*GgufPilotSpec.MIB)
            throw new IOException("Insufficient disk space");
        URL url=new URL(BASE_URL);
        for(int hop=0;hop<=6;hop++) {
            checkCancelled(cancelled);
            if(!allowedUrl(url)) throw new IOException("Unexpected download host");
            HttpURLConnection conn=(HttpURLConnection)url.openConnection();
            try {
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(20000);conn.setReadTimeout(20000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Accept-Encoding","identity");
                int status=conn.getResponseCode();
                if(status==301||status==302||status==303||status==307||status==308) {
                    String location=conn.getHeaderField("Location");
                    if(location==null) throw new IOException("Missing redirect");
                    url=new URL(url,location);
                    continue;
                }
                if(status!=200) throw new IOException("Download unavailable");
                long length=conn.getContentLengthLong();
                if(length>=0 && length!=GgufPilotSpec.BASE_BYTES) throw new IOException("Unexpected length");
                String encoding=conn.getHeaderField("Content-Encoding");
                if(encoding!=null && !encoding.equalsIgnoreCase("identity")) throw new IOException("Unexpected encoding");
                try(InputStream in=conn.getInputStream()) {
                    return install(in,dest,GgufPilotSpec.BASE_BYTES,GgufPilotSpec.BASE_SHA,cancelled,progress);
                }
            } finally {conn.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
}
