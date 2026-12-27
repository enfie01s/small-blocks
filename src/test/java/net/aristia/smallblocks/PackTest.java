package net.aristia.smallblocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

class PackTest {
    private static final Path ZIP = Path.of("pack/SmallBlocks-images.zip");

    /** Minecraft refuses a pack whose hash is different, so a rebuilt pack must come with its new hash. */
    @Test
    void hashMatchesThePack() throws Exception {
        Properties pack = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/pack.properties")) {
            pack.load(in);
        }
        byte[] sha1 = MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(ZIP));
        assertEquals(HexFormat.of().formatHex(sha1), pack.getProperty("sha1"));
        assertTrue(pack.getProperty("url").matches("https://.*/v\\d+\\.\\d+\\.\\d+/" + ZIP.getFileName()), pack.getProperty("url"));
    }

    @Test
    void everyShapeHasPictures() throws Exception {
        try (ZipFile zip = new ZipFile(ZIP.toFile())) {
            for (Shape shape : Shape.values()) {
                assertTrue(zip.getEntry("pieces/assets/smallblocks/models/" + shape.id() + "/stone.json") != null, shape.id());
            }
        }
    }
}
