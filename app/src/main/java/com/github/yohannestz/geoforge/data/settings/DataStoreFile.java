package com.github.yohannestz.geoforge.data.settings;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads a Jetpack DataStore preferences file (a protobuf PreferenceMap) without the DataStore library.
 * PreferenceMap { map<string, Value> preferences = 1; }
 * Value { oneof { bool boolean = 1; float float = 2; int32 integer = 3; int64 long = 4; string string = 5; ... } }
 */
final class DataStoreFile {
    static Map<String, Object> read(File file) throws IOException {
        byte[] data = new byte[(int) file.length()];
        try (InputStream in = new FileInputStream(file)) {
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
        }
        Map<String, Object> out = new HashMap<>();
        Reader r = new Reader(data, 0, data.length);
        while (r.more()) {
            int tag = (int) r.varint();
            if (tag >>> 3 == 1 && (tag & 7) == 2) {
                Reader entry = r.sub();
                String key = null;
                Object value = null;
                while (entry.more()) {
                    int t = (int) entry.varint();
                    if (t >>> 3 == 1 && (t & 7) == 2) key = entry.string();
                    else if (t >>> 3 == 2 && (t & 7) == 2) value = value(entry.sub());
                    else entry.skip(t & 7);
                }
                if (key != null && value != null) out.put(key, value);
            } else {
                r.skip(tag & 7);
            }
        }
        return out;
    }

    private static Object value(Reader r) throws IOException {
        Object v = null;
        while (r.more()) {
            int t = (int) r.varint();
            switch (t >>> 3) {
                case 1: v = r.varint() != 0; break;
                case 2: v = Float.intBitsToFloat(r.fixed32()); break;
                case 3: v = (int) r.varint(); break;
                case 4: v = r.varint(); break;
                case 5: v = r.string(); break;
                default: r.skip(t & 7);
            }
        }
        return v;
    }

    private static final class Reader {
        private final byte[] b;
        private int pos;
        private final int end;

        Reader(byte[] b, int pos, int end) {
            this.b = b;
            this.pos = pos;
            this.end = end;
        }

        boolean more() { return pos < end; }

        long varint() throws IOException {
            long v = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                if (pos >= end) throw new IOException("Truncated varint");
                int x = b[pos++] & 0xff;
                v |= (long) (x & 0x7f) << shift;
                if (x < 0x80) return v;
            }
            throw new IOException("Bad varint");
        }

        int fixed32() throws IOException {
            if (pos + 4 > end) throw new IOException("Truncated fixed32");
            int v = (b[pos] & 0xff) | (b[pos + 1] & 0xff) << 8 | (b[pos + 2] & 0xff) << 16 | (b[pos + 3] & 0xff) << 24;
            pos += 4;
            return v;
        }

        Reader sub() throws IOException {
            int len = (int) varint();
            if (len < 0 || pos + len > end) throw new IOException("Bad length");
            Reader r = new Reader(b, pos, pos + len);
            pos += len;
            return r;
        }

        String string() throws IOException {
            int len = (int) varint();
            if (len < 0 || pos + len > end) throw new IOException("Bad length");
            String s = new String(b, pos, len, StandardCharsets.UTF_8);
            pos += len;
            return s;
        }

        void skip(int wireType) throws IOException {
            switch (wireType) {
                case 0: varint(); break;
                case 1: pos += 8; break;
                case 2: pos += (int) varint(); break;
                case 5: pos += 4; break;
                default: throw new IOException("Unknown wire type " + wireType);
            }
            if (pos > end) throw new IOException("Truncated field");
        }
    }

    private DataStoreFile() {}
}
