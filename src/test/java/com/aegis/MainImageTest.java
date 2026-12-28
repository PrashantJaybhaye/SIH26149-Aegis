package com.aegis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MainImageTest {
    @TempDir Path dir;

    @Test
    void confirmsTheImagePathAndHonorsCancellation() throws IOException {
        for (String extension : new String[]{".img", ".raw"}) {
            Path image = Files.writeString(dir.resolve("test image" + extension), "untouched");
            String output = runCli("2\n" + image + "\n3\ncancel\n7\n");
            assertTrue(output.contains("PERMANENTLY WIPE " + image.toAbsolutePath()));
            assertTrue(output.contains("[ABORTED]"));
            assertEquals("untouched", Files.readString(image));
        }
    }

    @Test
    void rejectsInvalidImagesBeforeConfirmation() throws IOException {
        for (Path path : new Path[]{dir.resolve("missing.img"), Files.createFile(dir.resolve("empty.raw")),
                Files.writeString(dir.resolve("other.txt"), "data")}) {
            String output = runCli("2\n" + path + "\n7\n");
            assertTrue(output.contains("Enter path to a disposable disk image"));
            assertFalse(output.contains("Select Standard"));
        }
    }

    private String runCli(String input) {
        var in = System.in;
        var out = System.out;
        var bytes = new ByteArrayOutputStream();
        try (var capture = new PrintStream(bytes)) {
            System.setIn(new ByteArrayInputStream(input.getBytes()));
            System.setOut(capture);
            Main.main(new String[]{"--cli"});
            return bytes.toString();
        } finally {
            System.setIn(in);
            System.setOut(out);
        }
    }
}
