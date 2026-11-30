package com.fraugz.filemanager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class FolderZipperTest {

    private File root;

    @Before
    public void setUp() throws Exception {
        root = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(),
                "zipper-test");
        FileOperations.delete(root);
        File folder = new File(root, "Viaje a Cádiz");
        assertTrue(new File(folder, "fotos/vacía").mkdirs());
        write(new File(folder, "notas.txt"), "hola");
        write(new File(folder, "fotos/playa.txt"), "arena");
    }

    @After
    public void tearDown() {
        FileOperations.delete(root);
    }

    @Test
    public void zipRecreatesTheFolderWithItsFilesAndEmptySubfolders() throws Exception {
        File zip = new File(root, "out.zip");
        AtomicInteger filesDone = new AtomicInteger();

        boolean finished = FolderZipper.zip(folder(), zip, new AtomicBoolean(false),
                filesDone::incrementAndGet);

        assertTrue(finished);
        assertEquals(2, filesDone.get());
        Map<String, String> entries = readZip(zip);
        assertEquals(5, entries.size());
        assertEquals("hola", entries.get("Viaje a Cádiz/notas.txt"));
        assertEquals("arena", entries.get("Viaje a Cádiz/fotos/playa.txt"));
        assertTrue(entries.containsKey("Viaje a Cádiz/"));
        assertTrue(entries.containsKey("Viaje a Cádiz/fotos/"));
        assertTrue(entries.containsKey("Viaje a Cádiz/fotos/vacía/"));
    }

    @Test
    public void severalItemsGoToTheTopOfOneZipAndRepeatedNamesAreNumbered() throws Exception {
        File other = new File(root, "otra");
        assertTrue(other.mkdirs());
        write(new File(root, "notas.txt"), "fuera");
        write(new File(other, "notas.txt"), "otra");
        File zip = new File(root, "out.zip");

        assertTrue(FolderZipper.zip(
                Arrays.asList(new File(root, "Viaje a Cádiz"), new File(root, "notas.txt"), new File(other, "notas.txt")),
                zip, new AtomicBoolean(false), null));

        Map<String, String> entries = readZip(zip);
        assertEquals("hola", entries.get("Viaje a Cádiz/notas.txt"));
        assertEquals("fuera", entries.get("notas.txt"));
        assertEquals("otra", entries.get("notas (1).txt"));
    }

    @Test
    public void zipWrittenInsideTheFolderDoesNotIncludeItself() throws Exception {
        File zip = new File(root, "Viaje a Cádiz/out.zip");

        assertTrue(FolderZipper.zip(folder(), zip, new AtomicBoolean(false), null));

        assertFalse(readZip(zip).containsKey("Viaje a Cádiz/out.zip"));
    }

    @Test
    public void cancellingLeavesNoPartialZip() throws Exception {
        File zip = new File(root, "out.zip");

        boolean finished = FolderZipper.zip(folder(), zip, new AtomicBoolean(true), null);

        assertFalse(finished);
        assertFalse(zip.exists());
    }

    private List<File> folder() {
        return Collections.singletonList(new File(root, "Viaje a Cádiz"));
    }

    @Test
    public void oldSharesAreRemovedAndRecentOnesKept() throws Exception {
        long now = System.currentTimeMillis();
        File old = new File(root, "shares/old");
        File recent = new File(root, "shares/recent");
        assertTrue(old.mkdirs());
        assertTrue(recent.mkdirs());
        write(new File(old, "a.zip"), "x");
        write(new File(recent, "b.zip"), "x");
        assertTrue(old.setLastModified(now - 2 * 60 * 60 * 1000L));

        FolderZipper.removeSharesOlderThan(new File(root, "shares"), now - 60 * 60 * 1000L);

        assertFalse(old.exists());
        assertTrue(new File(recent, "b.zip").exists());
    }

    private static void write(File file, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static Map<String, String> readZip(File zip) throws Exception {
        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry entry;
            byte[] buffer = new byte[1024];
            while ((entry = in.getNextEntry()) != null) {
                ByteArrayOutputStream content = new ByteArrayOutputStream();
                int read;
                while ((read = in.read(buffer)) != -1) content.write(buffer, 0, read);
                entries.put(entry.getName(), new String(content.toByteArray(), StandardCharsets.UTF_8));
            }
        }
        return entries;
    }
}
