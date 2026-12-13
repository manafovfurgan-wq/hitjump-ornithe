package com.slate.manager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public final class SafeFiles {
    private SafeFiles() {}

    /** Writes to a temp file first, then moves it over the target so a crash can never leave a half-written config. */
    public static boolean writeAtomic(File target, String content) {
        if (target == null) return false;
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        File tmp = new File(target.getPath() + ".tmp");
        try {
            try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                w.write(content);
            }
            try {
                Files.move(tmp.toPath(), target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Throwable t) {
            System.err.println("[SlateOptimizer] Failed to write " + target.getName() + ": " + t);
            tmp.delete();
            return false;
        }
    }

    /** Copies an unreadable config to "<name>.bak-<time>" so it is never lost when defaults get saved over it. */
    public static File backupCorrupt(File file) {
        if (file == null || !file.exists()) return null;
        File bak = new File(file.getPath() + ".bak-" + System.currentTimeMillis());
        try {
            Files.copy(file.toPath(), bak.toPath(), StandardCopyOption.REPLACE_EXISTING);
            System.err.println("[SlateOptimizer] " + file.getName() + " was unreadable. Backup saved as " + bak.getName());
            return bak;
        } catch (Throwable t) {
            System.err.println("[SlateOptimizer] Could not back up " + file.getName() + ": " + t);
            return null;
        }
    }
}
