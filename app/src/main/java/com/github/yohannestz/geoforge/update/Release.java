package com.github.yohannestz.geoforge.update;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** A published GeoForge release: the newest one on GitHub with an APK attached. */
public final class Release {
    public final String version, notes, apkUrl, pageUrl;
    public final long apkSize;

    Release(String version, String notes, String apkUrl, long apkSize, String pageUrl) {
        this.version = version;
        this.notes = notes;
        this.apkUrl = apkUrl;
        this.apkSize = apkSize;
        this.pageUrl = pageUrl;
    }

    /** Parses GitHub's "latest release" JSON; null when it has no APK or is a draft or pre-release. */
    static Release parse(JSONObject o) {
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null;
        String version = stripV(o.optString("tag_name", ""));
        if (version.isEmpty()) return null;
        JSONArray assets = o.optJSONArray("assets");
        if (assets == null) return null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null) continue;
            String url = a.optString("browser_download_url", "");
            if (a.optString("name", "").toLowerCase(java.util.Locale.ROOT).endsWith(".apk") && !url.isEmpty()) {
                return new Release(version, o.optString("body", ""), url, a.optLong("size", 0), o.optString("html_url", ""));
            }
        }
        return null;
    }

    static String stripV(String tag) {
        int i = 0;
        while (i < tag.length() && !Character.isDigit(tag.charAt(i))) i++;
        return tag.substring(i).trim();
    }

    /** Compares dotted versions number by number ("2.10.0" is newer than "2.9.3"); text after a number is ignored. */
    public static int compare(String a, String b) {
        int[] x = numbers(a), y = numbers(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? x[i] : 0, q = i < y.length ? y[i] : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    private static int[] numbers(String v) {
        String[] parts = stripV(v).split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            int n = 0, j = 0;
            String p = parts[i];
            while (j < p.length() && Character.isDigit(p.charAt(j)) && n < 100_000) n = n * 10 + (p.charAt(j++) - '0');
            out[i] = n;
        }
        return out;
    }

    /** Release notes as plain lines: Markdown bullets become "•", headings stay as their text, links keep their label. */
    public List<String> noteLines() {
        List<String> out = new ArrayList<>();
        for (String raw : notes.replace("\r", "").split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            boolean bullet = line.startsWith("- ") || line.startsWith("* ") || line.startsWith("+ ");
            if (bullet) line = line.substring(2).trim();
            while (line.startsWith("#")) line = line.substring(1);
            line = plain(line.trim());
            if (line.isEmpty()) continue;
            out.add(bullet ? "•  " + line : line);
        }
        return out;
    }

    /** Removes **bold**, `code` and [label](url) markup, character by character (no Regex). */
    private static String plain(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '*' || ch == '`' || ch == '_' && (i == 0 || i == s.length() - 1 || s.charAt(i - 1) == ' ' || s.charAt(i + 1) == ' ')) continue;
            if (ch == '[') {
                int close = s.indexOf("](", i), end = close < 0 ? -1 : s.indexOf(')', close);
                if (close > i && end > close) {
                    b.append(s, i + 1, close);
                    i = end;
                    continue;
                }
            }
            b.append(ch);
        }
        return b.toString().trim();
    }
}
