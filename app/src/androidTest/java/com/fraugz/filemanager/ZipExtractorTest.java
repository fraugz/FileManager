package com.fraugz.filemanager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class ZipExtractorTest {

    private File root;
    private File dest;

    @Before
    public void setUp() {
        root = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(),
                "extractor-test");
        FileOperations.delete(root);
        dest = new File(root, "dest");
        assertTrue(dest.mkdirs());
    }

    @After
    public void tearDown() {
        FileOperations.delete(root);
    }

    @Test
    public void extractHereRecreatesFilesFoldersAndEmptyFolders() throws Exception {
        File zip = zip("a.zip", StandardCharsets.UTF_8,
                "Viaje/notas.txt", "hola", "Viaje/fotos/playa.txt", "arena", "Viaje/vacía/", null, "suelto.txt", "x");
        AtomicInteger filesDone = new AtomicInteger();

        List<File> created = ZipExtractor.extract(zip, "", dest, null, new AtomicBoolean(false), filesDone::incrementAndGet);

        assertEquals(2, created.size());
        assertEquals(3, filesDone.get());
        assertEquals("hola", read(new File(dest, "Viaje/notas.txt")));
        assertEquals("arena", read(new File(dest, "Viaje/fotos/playa.txt")));
        assertTrue(new File(dest, "Viaje/vacía").isDirectory());
        assertEquals("x", read(new File(dest, "suelto.txt")));
    }

    @Test
    public void nothingExistingIsReplaced() throws Exception {
        File zip = zip("a.zip", StandardCharsets.UTF_8, "Viaje/notas.txt", "nuevo", "suelto.txt", "nuevo");
        write(new File(dest, "Viaje/notas.txt"), "antes");
        write(new File(dest, "suelto.txt"), "antes");

        ZipExtractor.extract(zip, "", dest, null, null, null);

        assertEquals("antes", read(new File(dest, "Viaje/notas.txt")));
        assertEquals("antes", read(new File(dest, "suelto.txt")));
        assertEquals("nuevo", read(new File(dest, "Viaje (1)/notas.txt")));
        assertEquals("nuevo", read(new File(dest, "suelto (1).txt")));
    }

    @Test
    public void extractToNamedFolderUsesANewFolderEvenWhenTheNameIsTaken() throws Exception {
        File zip = zip("a.zip", StandardCharsets.UTF_8, "notas.txt", "hola");
        assertTrue(new File(dest, "a").mkdirs());

        List<File> created = ZipExtractor.extract(zip, "", dest, "a", null, null);

        assertEquals(new File(dest, "a (1)"), created.get(0));
        assertEquals("hola", read(new File(dest, "a (1)/notas.txt")));
        assertEquals(0, new File(dest, "a").list().length);
    }

    @Test
    public void entryThatClimbsOutOfTheDestinationIsRejectedAndNothingIsLeft() throws Exception {
        File zip = zip("evil.zip", StandardCharsets.UTF_8, "ok.txt", "x", "../../fuera.txt", "malo");

        assertThrows(ZipExtractor.UnsafeZipException.class, () -> ZipExtractor.extract(zip, "", dest, null, null, null));
        // Before Android 14 the system lets such a ZIP through and only this check stops it.
        assertThrows(ZipExtractor.UnsafeZipException.class, () -> ZipExtractor.safePath("../../fuera.txt"));

        assertEquals(0, dest.list().length);
        assertFalse(new File(root.getParentFile(), "fuera.txt").exists());
    }

    @Test
    public void cancellingLeavesNothingBehind() throws Exception {
        File zip = zip("a.zip", StandardCharsets.UTF_8, "Viaje/notas.txt", "hola", "suelto.txt", "x");

        assertNull(ZipExtractor.extract(zip, "", dest, "a", new AtomicBoolean(true), null));

        assertEquals(0, dest.list().length);
    }

    @Test
    public void passwordProtectedZipIsReportedAsSuch() throws Exception {
        File zip = zip("secret.zip", StandardCharsets.UTF_8, "notas.txt", "hola");
        markEncrypted(zip);

        assertThrows(ZipExtractor.EncryptedZipException.class, () -> ZipExtractor.list(zip));
        assertThrows(ZipExtractor.EncryptedZipException.class, () -> ZipExtractor.extract(zip, "", dest, null, null, null));
        assertEquals(0, dest.list().length);
    }

    @Test
    public void namesFromAnOldWindowsZipKeepTheirAccents() throws Exception {
        File zip = zip("old.zip", Charset.forName("IBM850"), "años/canción.txt", "la la");

        List<ZipExtractor.Entry> entries = ZipExtractor.list(zip);

        assertEquals("años/canción.txt", entries.get(0).path);
    }

    @Test
    public void folderOfTheZipIsExtractedWithoutTheFoldersAboveIt() throws Exception {
        File zip = zip("a.zip", StandardCharsets.UTF_8, "a/b/c/hondo.txt", "c", "a/b/nota.txt", "b", "a/b/vacia/", null,
                "a/fuera.txt", "x", "a/bb/otro.txt", "x");

        List<File> here = ZipExtractor.extract(zip, "a/b", dest, null, null, null);
        assertEquals(3, here.size());
        assertEquals("c", read(new File(dest, "c/hondo.txt")));
        assertEquals("b", read(new File(dest, "nota.txt")));
        assertTrue(new File(dest, "vacia").isDirectory());
        assertEquals(3, dest.list().length);

        List<File> named = ZipExtractor.extract(zip, "a/b", dest, "b", null, null);
        assertEquals(new File(dest, "b"), named.get(0));
        assertEquals("c", read(new File(dest, "b/c/hondo.txt")));
        assertEquals(3, new File(dest, "b").list().length);

        List<ZipExtractor.Entry> inside = ZipExtractor.under("a/b", ZipExtractor.list(zip));
        assertEquals(2, ZipExtractor.totalSize(inside));
    }

    @Test
    public void singleFileIsUnpackedOnItsOwn() throws Exception {
        File zip = zip("a.zip", StandardCharsets.UTF_8, "Viaje/notas.txt", "hola", "Viaje/fotos/playa.txt", "arena");
        File target = new File(dest, "abierto/playa.txt");

        assertTrue(ZipExtractor.extractEntry(zip, "Viaje/fotos/playa.txt", target, null));
        assertEquals("arena", read(target));
        assertEquals(1, target.getParentFile().list().length);

        File other = new File(dest, "otro.txt");
        assertFalse(ZipExtractor.extractEntry(zip, "Viaje/notas.txt", other, new AtomicBoolean(true)));
        assertThrows(java.io.FileNotFoundException.class,
                () -> ZipExtractor.extractEntry(zip, "Viaje/no-esta.txt", other, null));
        assertEquals(1, dest.list().length);
    }

    @Test
    public void previewTreeIncludesFoldersTheZipOnlyImplies() throws Exception {
        File zip = zip("a.zip", StandardCharsets.UTF_8, "b.txt", "x", "Viaje/fotos/playa.txt", "arena", "a.txt", "x");

        Map<String, List<ZipExtractor.Entry>> tree = ZipExtractor.childrenByFolder(ZipExtractor.list(zip));

        assertEquals("Viaje,a.txt,b.txt", names(tree.get("")));
        assertEquals("fotos", names(tree.get("Viaje")));
        assertEquals("playa.txt", names(tree.get("Viaje/fotos")));
    }

    private static String names(List<ZipExtractor.Entry> entries) {
        List<String> names = new ArrayList<>();
        for (ZipExtractor.Entry entry : entries) names.add(entry.name);
        return String.join(",", names);
    }

    /** Pairs of entry name and content; a null content makes a folder entry. */
    private File zip(String name, Charset charset, String... namesAndContents) throws Exception {
        File zip = new File(root, name);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip), charset)) {
            for (int i = 0; i < namesAndContents.length; i += 2) {
                out.putNextEntry(new ZipEntry(namesAndContents[i]));
                if (namesAndContents[i + 1] != null) {
                    out.write(namesAndContents[i + 1].getBytes(StandardCharsets.UTF_8));
                }
                out.closeEntry();
            }
        }
        return zip;
    }

    /** Sets the "encrypted" flag of every entry, as a password-protected ZIP has it. */
    private static void markEncrypted(File zip) throws Exception {
        byte[] bytes = Files.readAllBytes(zip.toPath());
        try (RandomAccessFile file = new RandomAccessFile(zip, "rw")) {
            for (int i = 0; i + 4 <= bytes.length; i++) {
                if (bytes[i] != 'P' || bytes[i + 1] != 'K') continue;
                int flagOffset = bytes[i + 2] == 3 && bytes[i + 3] == 4 ? 6
                        : bytes[i + 2] == 1 && bytes[i + 3] == 2 ? 8 : -1;
                if (flagOffset < 0) continue;
                file.seek(i + flagOffset);
                file.write(bytes[i + flagOffset] | 1);
            }
        }
    }

    private static void write(File file, String text) throws Exception {
        assertTrue(file.getParentFile().isDirectory() || file.getParentFile().mkdirs());
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }
}
