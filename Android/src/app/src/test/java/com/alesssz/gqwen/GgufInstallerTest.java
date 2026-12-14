package com.alesssz.gqwen;

import java.io.*;
import java.net.URL;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class GgufInstallerTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();
    private final byte[] payload={71,71,85,70,3,0,0,0};
    private String sha(byte[] b)throws Exception {
        return GgufInstaller.hex(MessageDigest.getInstance("SHA-256").digest(b));
    }
    private File dest(){return new File(folder.getRoot(),"fixture.gguf");}
    private File install(byte[] data,long size,String digest)throws Exception {
        return GgufInstaller.install(new ByteArrayInputStream(data),dest(),size,digest,()->false,n->{});
    }
    private void empty(){assertEquals(0,folder.getRoot().list().length);}
    @Test public void verifiedAtomicInstallAndNoReplacement()throws Exception {
        File f=install(payload,payload.length,sha(payload));
        assertArrayEquals(payload,Files.readAllBytes(f.toPath()));
        assertEquals(f,install(new byte[0],payload.length,sha(payload)));
        try {install(new byte[]{1},1,sha(new byte[]{1}));fail();} catch(IOException expected){}
        assertArrayEquals(payload,Files.readAllBytes(f.toPath()));
        assertEquals(1,folder.getRoot().list().length);
    }
    @Test public void truncatedRejected()throws Exception {
        try {install(new byte[]{1},payload.length,sha(payload));fail();} catch(IOException expected){}
        empty();
    }
    @Test public void oversizedRejected()throws Exception {
        try {install(payload,1,sha(payload));fail();} catch(IOException expected){}
        empty();
    }
    @Test public void wrongHashRejected()throws Exception {
        try {install(payload,payload.length,sha(new byte[]{1}));fail();} catch(IOException expected){}
        empty();
    }
    @Test public void cancellationRemovesTemporaryFile()throws Exception {
        AtomicBoolean cancel=new AtomicBoolean(false);
        try {
            GgufInstaller.install(new ByteArrayInputStream(payload),dest(),payload.length,
                    sha(payload),cancel::get,n->cancel.set(true));
            fail();
        } catch(InterruptedIOException expected){}
        empty();
    }
    @Test public void failingSourceRemovesTemporaryFile()throws Exception {
        InputStream in=new InputStream(){@Override public int read()throws IOException{throw new IOException("fixture");}};
        try {GgufInstaller.install(in,dest(),payload.length,sha(payload),()->false,n->{});fail();}
        catch(IOException expected){}
        empty();
    }
    @Test public void restrictedRedirects()throws Exception {
        assertTrue(GgufInstaller.allowedUrl(new URL("https://huggingface.co/a")));
        assertTrue(GgufInstaller.allowedUrl(new URL("https://cas-bridge.xethub.hf.co/a")));
        for(String s:new String[]{"http://huggingface.co/a","https://huggingface.co.evil.example/a",
                "https://evil.example/a","https://u@huggingface.co/a","https://huggingface.co:444/a",
                "file:/tmp/x","https://localhost/a"})
            assertFalse(s,GgufInstaller.allowedUrl(new URL(s)));
    }
}
