package com.frostysys.rnaplugin;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Pure-Java updater that resolves the latest RNA TV APK (ignoring RNA Plugin APKs)
 * from update.json or GitHub Releases API and performs an atomic .tmp -> .apk download.
 */
public final class RnaRecoveryUpdater {

    public static final String RNA_TV_PACKAGE = "com.frostysys.rnatv";
    private static final String UPDATE_JSON_URL = "https://frosty-sys.github.io/rnatv/update.json";
    private static final String GITHUB_LATEST_URL = "https://api.github.com/repos/frosty-sys/rnatv/releases/latest";

    private RnaRecoveryUpdater() {
    }

    public static final class ReleaseInfo {
        public final String version;
        public final String apkUrl;
        public final String apkName;

        public ReleaseInfo(String version, String apkUrl, String apkName) {
            this.version = version;
            this.apkUrl = apkUrl;
            this.apkName = apkName;
        }
    }

    public interface DownloadProgressListener {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
    }

    public static ReleaseInfo fetchLatestRnaRelease() throws Exception {
        // 1. Try lightweight static update.json first
        try {
            String body = httpGetString(UPDATE_JSON_URL, 10000);
            JSONObject obj = new JSONObject(body);
            String ver = obj.optString("version", obj.optString("latestVersion", "")).trim();
            String url = obj.optString("apk_url", obj.optString("apkUrl", obj.optString("downloadUrl", ""))).trim();
            String assetName = obj.optString("apk_name", "").trim();
            if (!url.isEmpty() && !url.toLowerCase().contains("plugin") && !assetName.toLowerCase().contains("plugin")) {
                String name = assetName.isEmpty() ? extractFileName(url, ver) : sanitizeFileName(assetName);
                return new ReleaseInfo(ver.isEmpty() ? "latest" : ver, url, name);
            }
        } catch (Throwable ignored) {
            // Fall through to GitHub Releases API
        }

        // 2. Fallback to GitHub Releases API
        String ghBody = httpGetString(GITHUB_LATEST_URL, 12000);
        JSONObject root = new JSONObject(ghBody);
        String tag = root.optString("tag_name", "").trim();
        String version = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        JSONArray assets = root.optJSONArray("assets");
        String bestUrl = null;
        String bestName = null;
        int bestScore = -1;

        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) continue;
                String name = asset.optString("name", "").trim();
                String lower = name.toLowerCase();
                if (!lower.endsWith(".apk")) continue;
                // Strictly ignore RNA Plugin APKs when recovering RNA TV
                if (lower.contains("plugin")) continue;
                String dlUrl = asset.optString("browser_download_url", "").trim();
                if (dlUrl.isEmpty()) continue;

                int score = 0;
                if (lower.contains("-github.apk")) score = 3;
                else if (lower.contains("rna-v")) score = 2;
                else score = 1;

                if (score > bestScore) {
                    bestScore = score;
                    bestUrl = dlUrl;
                    bestName = name;
                }
            }
        }

        if (bestUrl == null) {
            throw new IllegalStateException("No RNA TV APK found in latest GitHub release.");
        }
        return new ReleaseInfo(version.isEmpty() ? "latest" : version, bestUrl, bestName);
    }

    public static File downloadApkAtomic(
            Context context,
            ReleaseInfo info,
            DownloadProgressListener listener
    ) throws Exception {
        File dir = PluginApkFileProvider.getUpdatesDir(context);
        String safeName = sanitizeFileName(info.apkName != null && !info.apkName.isEmpty()
                ? info.apkName
                : ("RNA-v" + info.version + "-github.apk"));
        if (!safeName.toLowerCase().endsWith(".apk")) {
            safeName = safeName + ".apk";
        }
        File finalFile = new File(dir, safeName);
        File tmpFile = new File(dir, safeName + ".tmp");
        if (tmpFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            tmpFile.delete();
        }

        HttpURLConnection conn = null;
        InputStream in = null;
        FileOutputStream out = null;
        try {
            conn = openFollowRedirects(info.apkUrl, 15000);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code + " downloading APK");
            }
            long total = conn.getContentLength();
            in = new BufferedInputStream(conn.getInputStream(), 16384);
            out = new FileOutputStream(tmpFile);
            byte[] buf = new byte[16384];
            long downloaded = 0;
            int lastPercent = -1;
            int read;
            while ((read = in.read(buf)) != -1) {
                out.write(buf, 0, read);
                downloaded += read;
                if (listener != null) {
                    int pct = total > 0 ? (int) Math.min(100L, (downloaded * 100L) / total) : 0;
                    if (pct != lastPercent) {
                        lastPercent = pct;
                        listener.onProgress(pct, downloaded, total);
                    }
                }
            }
            out.flush();
            out.getFD().sync();
            out.close();
            out = null;

            if (downloaded < 100_000L) {
                throw new IllegalStateException("Downloaded APK is unexpectedly small (" + downloaded + " bytes).");
            }

            if (finalFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                finalFile.delete();
            }
            if (!tmpFile.renameTo(finalFile)) {
                throw new IllegalStateException("Failed to finalize downloaded APK.");
            }
            PluginPrefs.saveDownloadedApk(context, info.version, finalFile.getName());
            return finalFile;
        } catch (Exception e) {
            if (tmpFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tmpFile.delete();
            }
            throw e;
        } finally {
            if (out != null) {
                try { out.close(); } catch (Throwable ignored) {}
            }
            if (in != null) {
                try { in.close(); } catch (Throwable ignored) {}
            }
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    public static File getCachedDownloadedApk(Context context) {
        String name = PluginPrefs.getDownloadedApkName(context);
        if (name == null || name.isEmpty()) return null;
        File f = new File(PluginApkFileProvider.getUpdatesDir(context), sanitizeFileName(name));
        return (f.exists() && f.isFile() && f.length() > 100_000L) ? f : null;
    }

    private static String httpGetString(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            conn = openFollowRedirects(urlStr, timeoutMs);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code + " for " + urlStr);
            }
            in = new BufferedInputStream(conn.getInputStream(), 8192);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int r;
            while ((r = in.read(buf)) != -1) {
                baos.write(buf, 0, r);
            }
            return new String(baos.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable ignored) {}
            }
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    private static HttpURLConnection openFollowRedirects(String urlStr, int timeoutMs) throws Exception {
        String current = urlStr;
        for (int hops = 0; hops < 6; hops++) {
            URL url = new URL(current);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs * 2);
            conn.setRequestProperty("User-Agent", "RNA-Plugin/0.01");
            conn.setRequestProperty("Accept", "application/json, application/vnd.github+json, */*");
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new IllegalStateException("Redirect missing Location header");
                }
                current = new URL(url, loc).toString();
                continue;
            }
            return conn;
        }
        throw new IllegalStateException("Too many redirects");
    }

    private static String extractFileName(String url, String version) {
        try {
            int q = url.indexOf('?');
            String clean = q >= 0 ? url.substring(0, q) : url;
            int slash = clean.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < clean.length()) {
                return sanitizeFileName(clean.substring(slash + 1));
            }
        } catch (Throwable ignored) {
        }
        return "RNA-v" + (version == null || version.isEmpty() ? "latest" : version) + "-github.apk";
    }

    private static String sanitizeFileName(String raw) {
        String cleaned = raw.replaceAll("[^a-zA-Z0-9._-]", "_");
        while (cleaned.contains("..")) {
            cleaned = cleaned.replace("..", "_");
        }
        return cleaned.isEmpty() ? "rna_recovery.apk" : cleaned;
    }
}
