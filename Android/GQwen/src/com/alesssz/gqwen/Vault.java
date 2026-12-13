package com.alesssz.gqwen;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** One atomic, authenticated snapshot. A failed read must never become an empty write. */
final class Vault {
    private static final String ALIAS = "gqwen.history.1";
    private final AtomicFile file;
    private boolean opened;
    Vault(File root) { file = new AtomicFile(new File(root, "local.v1")); }
    private SecretKey key(boolean create) throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        if (!create) throw new IOException();
        KeyGenerator gen = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return gen.generateKey();
    }
    synchronized String load() throws Exception {
        if (!file.getBaseFile().exists()) { opened = true; return "{}"; }
        byte[] data = file.readFully();
        if (data.length < 28) throw new IOException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, Arrays.copyOf(data, 12)));
        String result = new String(cipher.doFinal(data, 12, data.length-12), StandardCharsets.UTF_8);
        opened = true;
        return result;
    }
    synchronized void save(String json) throws Exception {
        if (!opened) throw new IOException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] encrypted = cipher.doFinal(json.getBytes(StandardCharsets.UTF_8));
        if (cipher.getIV().length != 12) throw new IOException();
        FileOutputStream stream = file.startWrite();
        try {
            stream.write(cipher.getIV());
            stream.write(encrypted);
            file.finishWrite(stream);
        } catch (Exception e) { file.failWrite(stream); throw e; }
    }
}
