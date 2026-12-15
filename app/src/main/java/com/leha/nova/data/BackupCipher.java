package com.leha.nova.data;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.*;

/** NVA2: per-archive salt, independently authenticated chunks, mandatory empty end frame. */
public final class BackupCipher {
    private static final int MAGIC = 0x4e564132;
    private static final int CHUNK = 65536;
    private final SecretKey key;
    private long index;

    private BackupCipher(char[] password, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, 310000, 256);
        try {
            byte[] bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            key = new SecretKeySpec(bytes, "AES");
            Arrays.fill(bytes, (byte)0);
        } finally { spec.clearPassword(); }
    }

    private byte[] frame(int mode, byte[] bytes, int len) throws IOException {
        byte[] nonce = ByteBuffer.allocate(12).putInt(MAGIC).putLong(index++).array();
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            return cipher.doFinal(bytes, 0, len);
        } catch (GeneralSecurityException ex) { throw new IOException("Sai mật khẩu hoặc bản sao bị hỏng", ex); }
    }

    public static OutputStream encrypt(OutputStream dest, char[] pass) throws Exception {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        BackupCipher state = new BackupCipher(pass, salt);
        DataOutputStream output = new DataOutputStream(dest);
        output.writeInt(MAGIC);
        output.write(salt);
        return new BufferedOutputStream(new OutputStream() {
            private boolean closed;
            private void send(byte[] data, int size) throws IOException {
                byte[] frame = state.frame(Cipher.ENCRYPT_MODE, data, size);
                output.writeInt(frame.length);
                output.write(frame);
            }
            @Override public void write(int b) throws IOException { send(new byte[]{(byte)b}, 1); }
            @Override public void write(byte[] b, int off, int len) throws IOException {
                while (len > 0) {
                    int count = Math.min(CHUNK, len);
                    send(off == 0 ? b : Arrays.copyOfRange(b,off,off+count),count);
                    len -= count;
                    off += count;
                }
            }
            @Override public void close() throws IOException {
                if (!closed) {
                    closed = true;
                    send(new byte[0],0);
                    output.flush();
                }
            }
        }, CHUNK);
    }

    public static void decrypt(InputStream src, OutputStream staging, char[] pass) throws Exception {
        DataInputStream input = new DataInputStream(src);
        if (input.readInt() != MAGIC) throw new IOException("Sai định dạng");
        byte[] salt = new byte[16];
        input.readFully(salt);
        BackupCipher state = new BackupCipher(pass, salt);
        while (true) {
            int size = input.readInt();
            if (size < 16 || size > CHUNK + 16) throw new IOException("Khung dữ liệu không hợp lệ");
            byte[] bytes = new byte[size];
            input.readFully(bytes);
            byte[] decoded = state.frame(Cipher.DECRYPT_MODE, bytes, bytes.length);
            if (decoded.length == 0) break;
            staging.write(decoded);
        }
        if (input.read() != -1) throw new IOException("Dữ liệu thừa");
    }
}
