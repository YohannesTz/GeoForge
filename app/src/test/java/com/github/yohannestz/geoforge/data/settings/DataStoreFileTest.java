package com.github.yohannestz.geoforge.data.settings;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Map;

import org.junit.Test;

/** The one-time import must read every value the Compose version saved, including the Google key. */
public class DataStoreFileTest {
    // A PreferenceMap protobuf as DataStore writes it.
    private static final byte[] FILE = {10, 20, 10, 10, 116, 104, 101, 109, 101, 95, 109, 111, 100, 101, 18, 6, 42, 4, 68, 65, 82, 75, 10, 34, 10, 14, 103, 111, 111, 103, 108, 101, 95, 97, 112, 105, 95, 107, 101, 121, 18, 16, 42, 14, 65, 73, 122, 97, 84, 101, 115, 116, 75, 101, 121, 49, 50, 51, 10, 19, 10, 10, 97, 99, 99, 117, 114, 97, 99, 121, 95, 109, 18, 5, 21, 0, 0, 72, 65, 10, 25, 10, 18, 117, 112, 100, 97, 116, 101, 95, 105, 110, 116, 101, 114, 118, 97, 108, 95, 109, 115, 18, 3, 32, -48, 15, 10, 21, 10, 15, 102, 108, 111, 97, 116, 105, 110, 103, 95, 119, 105, 110, 100, 111, 119, 18, 2, 8, 0};

    @Test
    public void readsAllValueTypes() throws Exception {
        File f = File.createTempFile("settings", ".preferences_pb");
        f.deleteOnExit();
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(FILE);
        }
        Map<String, Object> m = DataStoreFile.read(f);
        assertEquals(5, m.size());
        assertEquals("DARK", m.get("theme_mode"));
        assertEquals("AIzaTestKey123", m.get("google_api_key"));
        assertEquals(12.5f, (Float) m.get("accuracy_m"), 0f);
        assertEquals(2000L, m.get("update_interval_ms"));
        assertEquals(false, m.get("floating_window"));
    }
}
