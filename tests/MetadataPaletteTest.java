import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.fireplay.DmapMetadata;
import org.fireplay.ArtworkPalette;

public class MetadataPaletteTest {
    static byte[] tag(String key, byte[] payload) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.write(key.getBytes(StandardCharsets.US_ASCII));
        out.writeInt(payload.length);
        out.write(payload);
        return bytes.toByteArray();
    }
    static byte[] text(String k, String v) throws Exception {
        return tag(k, v.getBytes(StandardCharsets.UTF_8));
    }
    static byte[] concat(byte[]... chunks) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] chunk : chunks) out.write(chunk);
        return out.toByteArray();
    }
    static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
    public static void main(String[] args) throws Exception {
        byte[] dmap = tag("mlit", concat(text("minm", "Night Drive"), text("asar", "Beyoncé"),
            text("asal", "Red & Blue"), tag("astm", new byte[]{0,0,0,1})));
        DmapMetadata m = DmapMetadata.parse(dmap);
        require(m != null && m.title.equals("Night Drive") && m.artist.equals("Beyoncé")
            && m.album.equals("Red & Blue"), "nested Unicode fields");
        require(DmapMetadata.parse(Arrays.copyOf(dmap, dmap.length - 1)) == null, "truncation");
        require(DmapMetadata.parse(new byte[]{'m','i','n','m',-1,-1,-1,-1}) == null, "unsigned overflow");
        require(DmapMetadata.parse(text("xxxx", "ignore")) == null, "unknown tag");
        require(DmapMetadata.parse(text("asal", "New album")).title == null, "partial update");
        byte[] nested = text("minm", "deep");
        for (int i = 0; i < 10; i++) nested = tag("mlit", nested);
        require(DmapMetadata.parse(nested) == null, "recursive depth bound");
        require(ArtworkPalette.dominant(new int[]{0xffdf162e, 0xffdf162e, 0xff103052}) == 0xffdf162e, "dominant red");
        require(ArtworkPalette.dominant(new int[]{0x00ff0000, 0xff123456}) == 0xff123456, "ignore transparency");
        require(ArtworkPalette.dominant(new int[]{0xfffcfcfc, 0xfff9f9f9}) == 0xfffafafa, "light artwork");
        require(ArtworkPalette.dominant(new int[]{0x00000000}) == 0xff200c16, "transparent fallback");
        System.out.println("PowerCast metadata and artwork palette: PASS (10 checks)");
    }
}
