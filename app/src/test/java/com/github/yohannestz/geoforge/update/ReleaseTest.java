package com.github.yohannestz.geoforge.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;

public class ReleaseTest {
    @Test
    public void comparesVersionsNumberByNumber() {
        assertTrue(Release.compare("2.4.0", "2.3.1") > 0);
        assertTrue(Release.compare("v2.10.0", "2.9.9") > 0);
        assertEquals(0, Release.compare("v2.4", "2.4.0"));
        assertTrue(Release.compare("2.3.1", "2.4.0") < 0);
        assertEquals(0, Release.compare("2.4.0-beta", "2.4.0"));
    }

    @Test
    public void parsesLatestReleaseWithApk() throws Exception {
        JSONObject o = new JSONObject("{\"tag_name\":\"v2.4.0\",\"body\":\"- One\",\"html_url\":\"https://github.com/x\","
                + "\"assets\":[{\"name\":\"notes.txt\",\"browser_download_url\":\"https://a/notes.txt\",\"size\":3},"
                + "{\"name\":\"GeoForge-2.4.0.apk\",\"browser_download_url\":\"https://a/g.apk\",\"size\":20023442}]}");
        Release r = Release.parse(o);
        assertNotNull(r);
        assertEquals("2.4.0", r.version);
        assertEquals("https://a/g.apk", r.apkUrl);
        assertEquals(20023442L, r.apkSize);
    }

    @Test
    public void ignoresReleasesWithoutApkOrPrerelease() throws Exception {
        assertNull(Release.parse(new JSONObject("{\"tag_name\":\"v2.4.0\",\"assets\":[]}")));
        assertNull(Release.parse(new JSONObject("{\"tag_name\":\"v2.4.0\",\"prerelease\":true,"
                + "\"assets\":[{\"name\":\"a.apk\",\"browser_download_url\":\"https://a/a.apk\"}]}")));
    }

    @Test
    public void notesBecomePlainLines() {
        Release r = new Release("2.4.0", "## What's new\r\n\r\n- **Faster** trips\n* See [the docs](https://x)\nPlain `code` line\n", "u", 0, "");
        assertEquals(Arrays.asList("What's new", "•  Faster trips", "•  See the docs", "Plain code line"), r.noteLines());
    }
}
