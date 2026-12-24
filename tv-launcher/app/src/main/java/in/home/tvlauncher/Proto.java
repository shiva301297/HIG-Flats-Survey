package in.home.tvlauncher;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** The few pieces of protobuf encoding that the Android TV remote protocol needs. */
final class Proto {
    private static final int MAX_MESSAGE = 1 << 20;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    Proto num(int field, long value) {
        varint(out, (long) field << 3);
        varint(out, value);
        return this;
    }

    Proto bytes(int field, byte[] value) {
        varint(out, (long) field << 3 | 2);
        varint(out, value.length);
        out.write(value, 0, value.length);
        return this;
    }

    Proto text(int field, String value) {
        return bytes(field, value.getBytes(StandardCharsets.UTF_8));
    }

    Proto msg(int field, Proto value) {
        return bytes(field, value.out.toByteArray());
    }

    /** The message with its length in front, ready to be sent. */
    byte[] framed() {
        ByteArrayOutputStream framed = new ByteArrayOutputStream();
        varint(framed, out.size());
        byte[] body = out.toByteArray();
        framed.write(body, 0, body.length);
        return framed.toByteArray();
    }

    private static void varint(ByteArrayOutputStream out, long value) {
        while ((value & ~0x7FL) != 0) {
            out.write((int) (value & 0x7F | 0x80));
            value >>>= 7;
        }
        out.write((int) value);
    }

    static byte[] readFrame(InputStream in) throws IOException {
        long length = 0;
        int shift = 0;
        int b;
        do {
            b = in.read();
            if (b < 0) throw new EOFException("Connection closed by the box");
            length |= (long) (b & 0x7F) << shift;
            shift += 7;
        } while ((b & 0x80) != 0 && shift < 35);
        if (length > MAX_MESSAGE) throw new IOException("Unexpected message size " + length);
        byte[] body = new byte[(int) length];
        int read = 0;
        while (read < body.length) {
            int n = in.read(body, read, body.length - read);
            if (n < 0) throw new EOFException("Connection closed by the box");
            read += n;
        }
        return body;
    }

    /** Reads the fields of one message in turn. */
    static final class Reader {
        private final byte[] data;
        private int pos;
        int field;
        long number;
        byte[] bytes = new byte[0];

        Reader(byte[] data) {
            this.data = data;
        }

        boolean next() throws IOException {
            if (pos >= data.length) return false;
            long tag = varint();
            field = (int) (tag >>> 3);
            number = 0;
            bytes = new byte[0];
            switch ((int) (tag & 7)) {
                case 0:
                    number = varint();
                    break;
                case 1:
                    take(8);
                    break;
                case 2:
                    bytes = take(varint());
                    break;
                case 5:
                    take(4);
                    break;
                default:
                    throw new IOException("Malformed message");
            }
            return true;
        }

        private byte[] take(long count) throws IOException {
            if (count < 0 || count > data.length - pos) throw new IOException("Malformed message");
            byte[] result = new byte[(int) count];
            System.arraycopy(data, pos, result, 0, result.length);
            pos += result.length;
            return result;
        }

        private long varint() throws IOException {
            long value = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                if (pos >= data.length) throw new IOException("Malformed message");
                byte b = data[pos++];
                value |= (long) (b & 0x7F) << shift;
                if ((b & 0x80) == 0) return value;
            }
            throw new IOException("Malformed message");
        }
    }

    /** First number stored under {@code wanted}, or 0. */
    static long number(byte[] message, int wanted) throws IOException {
        Reader r = new Reader(message);
        while (r.next()) if (r.field == wanted) return r.number;
        return 0;
    }
}
