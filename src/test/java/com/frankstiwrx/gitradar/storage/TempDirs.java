package com.frankstiwrx.gitradar.storage;

import java.io.IOException;
import java.nio.file.*;
import java.util.Comparator;
import java.util.stream.Stream;

/** Diretórios temporários de teste com limpeza tolerante a bloqueios transitórios do Windows. */
public final class TempDirs {

    private TempDirs() {
    }

    public static Path create() {
        try {
            return Files.createTempDirectory("gitradar-test-");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void cleanup(Path dir) {
        for (int attempt = 0; attempt < 5; attempt++) {
            try (Stream<Path> s = Files.walk(dir)) {
                s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            } catch (IOException ignored) {
                // melhor esforço
            }
            if (!Files.exists(dir)) {
                return;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
