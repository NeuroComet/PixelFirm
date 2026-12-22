package com.pixelfirm.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/** Minimal protobuf (proto2) wire-format writer and reader. */
public final class Proto {
    private Proto() {}

    static final Charset UTF8 = Charset.forName("UTF-8");

    public static final class Writer {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        private void varint(long v) {
            while ((v & ~0x7FL) != 0) {
                out.write((int) ((v & 0x7F) | 0x80));
                v >>>= 7;
            }
            out.write((int) v);
        }

        private void tag(int field, int wire) {
            varint(((long) field << 3) | wire);
        }

        public Writer int64(int field, long v) {
            tag(field, 0);
            varint(v);
            return this;
        }

        public Writer int32(int field, int v) {
            tag(field, 0);
            varint(v); // negative int32 is sign-extended to 10 bytes, as protobuf does
            return this;
        }

        public Writer bool(int field, boolean v) {
            tag(field, 0);
            varint(v ? 1 : 0);
            return this;
        }

        public Writer bytes(int field, byte[] b) {
            tag(field, 2);
            varint(b.length);
            out.write(b, 0, b.length);
            return this;
        }

        public Writer string(int field, String s) {
            return bytes(field, s.getBytes(UTF8));
        }

        public Writer message(int field, Writer w) {
            return bytes(field, w.toByteArray());
        }

        public Writer fixed64(int field, long v) {
            tag(field, 1);
            for (int i = 0; i < 8; i++) out.write((int) (v >>> (8 * i)) & 0xFF);
            return this;
        }

        public byte[] toByteArray() {
            return out.toByteArray();
        }
    }

    public static final class Field {
        public int number;
        public int wire;
        public long varint;
        public byte[] bytes;

        public String string() {
            return bytes == null ? null : new String(bytes, UTF8);
        }
    }

    /** Reads all top-level fields of a message. Groups are skipped. */
    public static List<Field> read(byte[] buf) throws IOException {
        List<Field> out = new ArrayList<Field>();
        int[] pos = {0};
        while (pos[0] < buf.length) {
            long key = readVarint(buf, pos);
            int field = (int) (key >>> 3);
            int wire = (int) (key & 7);
            Field f = new Field();
            f.number = field;
            f.wire = wire;
            switch (wire) {
                case 0:
                    f.varint = readVarint(buf, pos);
                    break;
                case 1:
                    f.varint = readFixed(buf, pos, 8);
                    break;
                case 5:
                    f.varint = readFixed(buf, pos, 4);
                    break;
                case 2: {
                    int len = (int) readVarint(buf, pos);
                    if (len < 0 || pos[0] + len > buf.length) throw new IOException("bad length");
                    f.bytes = new byte[len];
                    System.arraycopy(buf, pos[0], f.bytes, 0, len);
                    pos[0] += len;
                    break;
                }
                case 3:
                    skipGroup(buf, pos, field);
                    continue;
                case 4:
                    continue;
                default:
                    throw new IOException("bad wire type " + wire);
            }
            out.add(f);
        }
        return out;
    }

    private static void skipGroup(byte[] buf, int[] pos, int field) throws IOException {
        while (pos[0] < buf.length) {
            long key = readVarint(buf, pos);
            int f = (int) (key >>> 3);
            int wire = (int) (key & 7);
            if (wire == 4 && f == field) return;
            switch (wire) {
                case 0: readVarint(buf, pos); break;
                case 1: pos[0] += 8; break;
                case 5: pos[0] += 4; break;
                case 2: pos[0] += (int) readVarint(buf, pos); break;
                case 3: skipGroup(buf, pos, f); break;
                default: throw new IOException("bad wire type in group");
            }
        }
        throw new IOException("unterminated group");
    }

    private static long readVarint(byte[] buf, int[] pos) throws IOException {
        long result = 0;
        int shift = 0;
        while (true) {
            if (pos[0] >= buf.length) throw new IOException("truncated varint");
            int b = buf[pos[0]++] & 0xFF;
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return result;
            shift += 7;
            if (shift > 63) throw new IOException("varint too long");
        }
    }

    private static long readFixed(byte[] buf, int[] pos, int n) throws IOException {
        if (pos[0] + n > buf.length) throw new IOException("truncated fixed");
        long v = 0;
        for (int i = 0; i < n; i++) v |= (long) (buf[pos[0] + i] & 0xFF) << (8 * i);
        pos[0] += n;
        return v;
    }
}
