import org.fireplay.VisualTheme;
import org.fireplay.PlaybackProgress;
import java.util.Arrays;

public final class VisualThemeProgressTest {
    static void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    static final long RATE = 44100;
    public static void main(String[] args) {
        int[] colors = {0xffff6633, 0xffff6633, 0xff314acc, 0xff314acc, 0xffff6633};
        int[] palette = VisualTheme.palette(colors);
        require(palette[0] == 0xffff6633, "dominant orange");
        require(palette[1] == 0xff314acc, "distinct blue accent");
        int[] transparent = VisualTheme.palette(new int[] {0x00000000, 0x00ffffff});
        require(transparent[0] == VisualTheme.FALLBACK, "transparent fallback");
        require(transparent[1] != transparent[0], "fallback gradient");
        int[] white = VisualTheme.palette(new int[] {0xffffffff, 0xffffffff});
        require(white[1] != white[0], "monochrome accent");
        int[] samples = {0xff000000, 0xffffffff, 0xfff9f9f9, 0xff0000ff, 0xff00ff00, 0xffff0000,
            0xffff00ff, 0xffffff00, 0xff00ffff, 0xffa8495f, 0xff123456};
        for (int c : samples) for (int b : new int[] {25, 50, 75, 100})
            for (int s : new int[] {0, 70, 100, 130}) {
                int graded = VisualTheme.grade(c, b, s);
                require((graded >>> 24) == 255, "opaque backdrop");
                require(VisualTheme.luminance(graded) <= .1301, "contrast at all settings");
                if (s == 0) require(((graded >> 16) & 255) == ((graded >> 8) & 255)
                    && ((graded >> 8) & 255) == (graded & 255), "grayscale");
            }
        require(VisualTheme.luminance(VisualTheme.grade(0xffffffff, 25, 100)) <
            VisualTheme.luminance(VisualTheme.grade(0xffffffff, 75, 100)), "brightness changes");

        long epoch = 7L << 32;
        PlaybackProgress p = PlaybackProgress.from(100, 100 + 30 * RATE, 100 + 180 * RATE, epoch | 1234);
        require(p != null && p.durationMillis() == 180_000, "duration");
        require(p.elapsedMillis(epoch | 1234) == 30_000, "sender position");
        require(p.elapsedMillis(epoch | (1234 + 2 * RATE)) == 32_000, "packet clock advances");
        require(p.elapsedMillis(epoch | 1234) == 30_000, "stationary packet clock");
        require(p.elapsedMillis(epoch | 1200) == 30_000, "backwards timestamp");
        require(p.elapsedMillis((8L << 32) | (1234 + RATE)) == 30_000, "flush generation");
        require(p.elapsedMillis(-1) == 30_000, "missing clock");
        long start = 0xffff0000L;
        long mask = 0xffffffffL;
        PlaybackProgress wrap = PlaybackProgress.from(start, (start + 2 * RATE) & mask,
            (start + 100 * RATE) & mask, epoch | start);
        require(wrap != null && wrap.elapsedMillis(epoch | ((start + RATE) & mask)) == 3000,
            "unsigned RTP wrap");
        require(PlaybackProgress.from(0, 10 * RATE, 5 * RATE, -1) == null, "invalid order");
        require(PlaybackProgress.from(0, 0, 0, -1) == null, "no duration");
        require(PlaybackProgress.from(-1, 0, RATE, -1) == null, "negative timestamp");
        PlaybackProgress end = PlaybackProgress.from(0, 4 * RATE, 5 * RATE, epoch);
        require(end.elapsedMillis(epoch | (2 * RATE)) == 5000, "final packet clamp");
        System.out.println("PowerCast visual theme and RTP progress: PASS (palette/contrast matrix and timeline checks)");
    }
}
