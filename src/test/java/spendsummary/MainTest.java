package spendsummary;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(String... args) {
        return Main.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    @Test
    void sampleFileSucceeds() {
        assertEquals(Main.OK, run("data/transactions.csv"));
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("2026-10"));
        assertEquals("", err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void noArgumentsPrintsUsage() {
        assertEquals(Main.USAGE_ERROR, run());
        assertTrue(err.toString(StandardCharsets.UTF_8).startsWith("Usage:"));
    }

    @Test
    void tooManyArgumentsPrintsUsage() {
        assertEquals(Main.USAGE_ERROR, run("a.csv", "b.csv"));
    }

    @Test
    void missingFileIsAClearErrorNotACrash() {
        assertEquals(Main.FILE_ERROR, run("does/not/exist.csv"));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("File not found"));
    }

    @Test
    void emptyFileIsReported(@TempDir Path dir) throws IOException {
        Path empty = Files.createFile(dir.resolve("empty.csv"));
        assertEquals(Main.FILE_ERROR, run(empty.toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("File is empty"));
    }

    @Test
    void directoryInsteadOfFileIsReported(@TempDir Path dir) {
        assertEquals(Main.FILE_ERROR, run(dir.toString()));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("Could not read"));
    }
}
