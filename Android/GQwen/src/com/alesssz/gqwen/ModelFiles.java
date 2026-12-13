package com.alesssz.gqwen;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.function.LongConsumer;
import java.util.function.BooleanSupplier;

final class ModelFiles {
    private final File dir;
    ModelFiles(File dir) { this.dir = dir; }
    File item(boolean adapter) { return new File(dir, adapter ? "adapter.gguf" : "model.gguf"); }
    boolean ready(boolean adapter) { return item(adapter).isFile(); }

    // Files become visible only after digest verification and fsync. The picker
    // grants read access to one document only. Never modify the original.
    String install(InputStream in, boolean adapter, BooleanSupplier cancel, LongConsumer progress) throws Exception {
        if (in == null) throw new IOException("El proveedor no entregó el archivo.");
        long max = adapter ? Core.MAX_ADAPTER : Core.MAX_MODEL;
        if (dir.getUsableSpace() < max + 128 * Core.MB) throw new IOException("Libera espacio de almacenamiento e inténtalo otra vez.");
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        File pending = new File(dir, "import.part");
        byte[] buf = new byte[256 * 1024];
        long count = 0, next = 0;
        try {
            try (FileOutputStream out = new FileOutputStream(pending)) {
                for (int n; (n = in.read(buf)) >= 0;) {
                    if (cancel.getAsBoolean()) throw new InterruptedIOException();
                    count += n;
                    if (count > max) throw new IOException("El tamaño supera el del archivo admitido.");
                    hash.update(buf, 0, n);
                    out.write(buf, 0, n);
                    if (count >= next) { progress.accept(count / Core.MB); next = count + 16 * Core.MB; }
                }
                out.getFD().sync();
            }
            byte[] digest = hash.digest();
            if (!Core.trusted(digest, adapter)) throw new IOException("La huella SHA-256 no corresponde al archivo admitido. La copia anterior sigue intacta.");
            if (cancel.getAsBoolean()) throw new InterruptedIOException();
            Files.move(pending.toPath(), item(adapter).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return Core.hex(digest);
        } finally { pending.delete(); }
    }
}
