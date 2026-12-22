import org.fireplay.ReceiverPolicy;
import java.net.InetAddress;

public class ReceiverPolicyTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        check("PowerCast-0123".equals(ReceiverPolicy.defaultName("01234567-89ab-cdef-0123-456789abcdef")), "stable default name");
        check("Living Room".equals(ReceiverPolicy.customName(" Living Room ")), "trim");
        check(ReceiverPolicy.customName("  ") == null, "empty");
        check(ReceiverPolicy.customName("é".repeat(25)) != null, "50 UTF-8 bytes");
        check(ReceiverPolicy.customName("é".repeat(26)) == null, "RAOP DNS label overflow");
        check(ReceiverPolicy.customName("ABC\nDE") == null, "control");
        check(ReceiverPolicy.customName("ABC.DEF") == null, "dot");
        check(ReceiverPolicy.customName("ABC\\DEF") == null, "escape");
        check(ReceiverPolicy.customName("TV \uD83D\uDCFA") == null, "no modified UTF-8 supplementary names");
        long[] delays = {2000,4000,8000,16000,32000,60000,60000};
        for (int i=0;i<delays.length;i++) check(ReceiverPolicy.retryMillis(i+1)==delays[i],"retry backoff");
        check(ReceiverPolicy.validDacp("9AFc", "123456789"), "valid DACP");
        check(!ReceiverPolicy.validDacp("9AFc", "123\r\nHost: evil"), "token injection");
        check(!ReceiverPolicy.validDacp("anything.example", "123"), "service injection");
        check(!ReceiverPolicy.validDacp("", "123"), "empty ID");
        check(!ReceiverPolicy.validDacp("9AFc", ""), "empty token");
        check("iTunes_Ctrl_9AFc".equals(ReceiverPolicy.dacpService("9AFc")), "exact DACP service");
        for (String command : new String[]{"playpause","play","pause","nextitem","previtem"})
            check(ReceiverPolicy.validCommand(command), "supported command");
        check(!ReceiverPolicy.validCommand("../other"), "no arbitrary URL path");
        InetAddress sender = InetAddress.getByName("192.0.2.5");
        InetAddress other = InetAddress.getByName("192.0.2.6");
        check(ReceiverPolicy.matchesPeer(sender, new InetAddress[]{other, sender}, 3689), "verified peer");
        check(!ReceiverPolicy.matchesPeer(sender, new InetAddress[]{other}, 3689), "reject unrelated host");
        check(!ReceiverPolicy.matchesPeer(sender, new InetAddress[]{sender}, 0), "reject invalid port");
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        check(!ReceiverPolicy.matchesPeer(loopback, new InetAddress[]{loopback}, 3689), "reject loopback");
        System.out.println("Receiver policy tests passed");
    }
}
