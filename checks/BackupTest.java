import com.leha.nova.data.BackupCipher;
import java.io.*;
import java.util.*;

public class BackupTest {
    private static final char[] PASSWORD = "Mật khẩu thử".toCharArray();
    static byte[] read(byte[] data, char[] password) throws Exception {
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        BackupCipher.decrypt(new ByteArrayInputStream(data),plain,password);
        return plain.toByteArray();
    }
    static void fails(byte[] data, char[] password) throws Exception {
        try { read(data,password); throw new AssertionError("Invalid input accepted"); }
        catch (IOException expected) { }
    }
    public static void main(String[] args) throws Exception {
        for (int count : new int[] {0, 1, 65535, 65536, 65537, 2600000}) {
            byte[] original = new byte[count];
            new Random(2342).nextBytes(original);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (OutputStream encrypted = BackupCipher.encrypt(out,PASSWORD)) {
                encrypted.write(original);
            }
            byte[] archive = out.toByteArray();
            if (!Arrays.equals(original,read(archive,PASSWORD))) throw new AssertionError(count);
            if (count == 65537) {
                fails(archive, "incorrect".toCharArray());
                fails(Arrays.copyOf(archive,archive.length-20),PASSWORD);
                fails(Arrays.copyOf(archive,archive.length+1),PASSWORD);
                archive[234] ^= 1;
                fails(archive,PASSWORD);
            }
        }
        System.out.println("Passed 6 round trips and 4 rejection tests.");
    }
}
