package com.frostysys.rnaplugin;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pure-Java hardened updater that resolves the latest RNA TV APK (ignoring RNA Plugin APKs)
 * from update.json or GitHub Releases API, enforces HTTPS + trusted hosts on every redirect hop,
 * and cryptographically verifies package name, signing certificate, anti-downgrade, and
 * SHA256SUMS.txt before staging the APK for installation.
 */
public final class RnaRecoveryUpdater {

    public static final String RNA_TV_PACKAGE = "com.frostysys.rnatv";
    public static final String WEBSITE_CHECKSUMS_URL = "https://frosty-sys.github.io/rnatv/update/SHA256SUMS.txt";
    private static final String UPDATE_JSON_URL = "https://frosty-sys.github.io/rnatv/update.json";
    private static final String GITHUB_LATEST_URL = "https://api.github.com/repos/frosty-sys/rnatv/releases/latest";
    private static final String USER_AGENT = "RNA-Plugin/0.04";
    private static final java.util.concurrent.ExecutorService BG_DOWNLOAD_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private static volatile boolean sDownloadRunning = false;

    /**
     * Optional pinned release signing cert SHA-256 hex allowlist (lowercase, no colons).
     * By default verification matches the running RNA Plugin APK's own signing certificate,
     * which stays synchronized across matching GitHub/F-Droid builds.
     */
    private static final Set<String> OFFICIAL_RELEASE_CERT_SHA256 = Collections.unmodifiableSet(
            new HashSet<String>()
    );

    private static final Set<String> TRUSTED_HOSTS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "frosty-sys.github.io",
                    "github.com",
                    "api.github.com",
                    "objects.githubusercontent.com",
                    "release-assets.githubusercontent.com",
                    "raw.githubusercontent.com"
            ))
    );

    private RnaRecoveryUpdater() {
    }

    public static final class ReleaseInfo {
        public final String version;
        public final String apkUrl;
        public final String apkName;
        public final String checksumsUrl;

        public ReleaseInfo(String version, String apkUrl, String apkName) {
            this(version, apkUrl, apkName, null);
        }

        public ReleaseInfo(String version, String apkUrl, String apkName, String checksumsUrl) {
            this.version = version;
            this.apkUrl = apkUrl;
            this.apkName = apkName;
            this.checksumsUrl = checksumsUrl;
        }
    }

    public static final class DownloadResult {
        public final boolean checksumFailed;
        public final File apkFile;
        public final String version;
        public final String expectedSha;
        public final String actualSha;
        public final String reason;

        public DownloadResult(
                boolean checksumFailed,
                File apkFile,
                String version,
                String expectedSha,
                String actualSha,
                String reason
        ) {
            this.checksumFailed = checksumFailed;
            this.apkFile = apkFile;
            this.version = version == null ? "" : version;
            this.expectedSha = expectedSha == null ? "" : expectedSha;
            this.actualSha = actualSha == null ? "" : actualSha;
            this.reason = reason == null ? "" : reason;
        }
    }

    public interface DownloadProgressListener {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
    }

    public interface BackgroundDownloadCallback {
        void onStatus(String message);
        void onProgress(int percent);
        void onComplete(DownloadResult result);
        void onError(String message);
    }

    public static boolean isDownloadRunning() {
        return sDownloadRunning;
    }

    public static void startBackgroundRecoveryDownload(
            final Context context,
            final BackgroundDownloadCallback callback
    ) {
        final Context appCtx = context.getApplicationContext();
        if (sDownloadRunning) {
            if (callback != null) callback.onStatus("Download already in progress...");
            return;
        }
        sDownloadRunning = true;
        BG_DOWNLOAD_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (callback != null) callback.onStatus("Checking latest release...");
                    final ReleaseInfo info = fetchLatestRnaRelease();
                    if (callback != null) callback.onStatus("Downloading v" + info.version + "...");
                    final DownloadResult result = downloadApkWithResult(
                            appCtx,
                            info,
                            new DownloadProgressListener() {
                                @Override
                                public void onProgress(int percent, long downloadedBytes, long totalBytes) {
                                    if (callback != null) {
                                        callback.onProgress(percent);
                                        callback.onStatus("Downloading v" + info.version + " (" + percent + "%)");
                                    }
                                }
                            }
                    );
                    if (callback != null) callback.onComplete(result);
                } catch (Throwable t) {
                    String msg = t.getMessage() != null ? t.getMessage() : "Download failed";
                    if (callback != null) callback.onError(msg);
                } finally {
                    sDownloadRunning = false;
                }
            }
        });
    }

    private static void requireTrustedHttpsUrl(String rawUrl) throws Exception {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            throw new SecurityException("Empty download URL.");
        }
        URL url = new URL(rawUrl.trim());
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new SecurityException("Blocked non-HTTPS URL: " + url.getProtocol());
        }
        String host = url.getHost();
        if (host == null || !TRUSTED_HOSTS.contains(host.toLowerCase(Locale.US))) {
            throw new SecurityException("Blocked untrusted release host: " + host);
        }
    }

    public static ReleaseInfo fetchLatestRnaRelease() throws Exception {
        // 1. Try lightweight static update.json first
        try {
            String body = httpGetString(UPDATE_JSON_URL, 10000);
            JSONObject obj = new JSONObject(body);
            String ver = obj.optString("version", obj.optString("latestVersion", "")).trim();
            String url = obj.optString("apk_url", obj.optString("apkUrl", obj.optString("downloadUrl", ""))).trim();
            String assetName = obj.optString("apk_name", "").trim();
            String checksumsUrl = obj.optString("sha256sums_url", obj.optString("checksumsUrl", "")).trim();
            if (!url.isEmpty()
                    && !url.toLowerCase(Locale.US).contains("plugin")
                    && !assetName.toLowerCase(Locale.US).contains("plugin")) {
                requireTrustedHttpsUrl(url);
                String name = assetName.isEmpty() ? extractFileName(url, ver) : sanitizeFileName(assetName);
                String derivedSums = !checksumsUrl.isEmpty() ? checksumsUrl : deriveChecksumsUrl(url);
                return new ReleaseInfo(ver.isEmpty() ? "latest" : ver, url, name, derivedSums);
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
        String checksumsUrl = null;
        int bestScore = -1;

        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) continue;
                String name = asset.optString("name", "").trim();
                String lower = name.toLowerCase(Locale.US);
                String dlUrl = asset.optString("browser_download_url", "").trim();
                if (dlUrl.isEmpty()) continue;

                if (lower.equals("sha256sums.txt")) {
                    try {
                        requireTrustedHttpsUrl(dlUrl);
                        checksumsUrl = dlUrl;
                    } catch (Throwable ignored) {
                    }
                    continue;
                }
                if (!lower.endsWith(".apk")) continue;
                // Strictly ignore RNA Plugin APKs when recovering RNA TV
                if (lower.contains("plugin")) continue;

                int score = 0;
                if (lower.contains("-github.apk")) score = 3;
                else if (lower.contains("rna-v")) score = 2;
                else score = 1;

                if (score > bestScore) {
                    try {
                        requireTrustedHttpsUrl(dlUrl);
                        bestScore = score;
                        bestUrl = dlUrl;
                        bestName = name;
                    } catch (Throwable ignored) {
                    }
                }
            }
        }

        if (bestUrl == null) {
            throw new IllegalStateException("No trusted RNA TV APK found in latest GitHub release.");
        }
        String finalSums = checksumsUrl != null ? checksumsUrl : deriveChecksumsUrl(bestUrl);
        return new ReleaseInfo(version.isEmpty() ? "latest" : version, bestUrl, bestName, finalSums);
    }

    public static File downloadApkAtomic(
            Context context,
            ReleaseInfo info,
            DownloadProgressListener listener
    ) throws Exception {
        return downloadApkWithResult(context, info, listener).apkFile;
    }

    public static DownloadResult downloadApkWithResult(
            Context context,
            ReleaseInfo info,
            DownloadProgressListener listener
    ) throws Exception {
        requireTrustedHttpsUrl(info.apkUrl);
        File dir = PluginApkFileProvider.getUpdatesDir(context);
        String safeName = sanitizeFileName(info.apkName != null && !info.apkName.isEmpty()
                ? info.apkName
                : ("RNA-v" + info.version + "-github.apk"));
        if (!safeName.toLowerCase(Locale.US).endsWith(".apk")) {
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

            // Verify package name, signing certificate allowlist, anti-downgrade (hard fail & delete),
            // then SHA256SUMS.txt (keep staged APK on disk so user can Cancel or Install Anyway).
            DownloadResult verify = verifyDownloadedApk(context, tmpFile, safeName, info.version, info.checksumsUrl);

            if (finalFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                finalFile.delete();
            }
            if (!tmpFile.renameTo(finalFile)) {
                throw new IllegalStateException("Failed to finalize downloaded APK.");
            }
            PluginPrefs.saveDownloadedApk(context, info.version, finalFile.getName());
            String pendingState = verify.checksumFailed
                    ? PluginPrefs.PENDING_STATE_CHECKSUM_FAILED
                    : PluginPrefs.PENDING_STATE_READY;
            PluginPrefs.savePendingUpdateSync(
                    context,
                    finalFile.getAbsolutePath(),
                    pendingState,
                    PluginPrefs.PENDING_TARGET_TV,
                    info.version,
                    verify.expectedSha,
                    verify.actualSha,
                    verify.reason
            );
            return new DownloadResult(
                    verify.checksumFailed,
                    finalFile,
                    info.version,
                    verify.expectedSha,
                    verify.actualSha,
                    verify.reason
            );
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

    private static DownloadResult verifyDownloadedApk(
            Context context,
            File apkFile,
            String expectedAssetName,
            String releaseVersion,
            String checksumsUrl
    ) throws Exception {
        PackageManager pm = context.getPackageManager();
        int archiveFlags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;

        PackageInfo archiveInfo = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), archiveFlags);
        if (archiveInfo == null) {
            throw new SecurityException("Downloaded file is not a valid Android APK.");
        }
        if (!RNA_TV_PACKAGE.equals(archiveInfo.packageName)) {
            throw new SecurityException("Unexpected package name: " + archiveInfo.packageName);
        }

        // Verify signing certificate matches this running :plugin APK OR the pinned official allowlist
        Set<String> allowedCerts = new HashSet<>(getPackageCertSha256Set(pm, context.getPackageName(), archiveFlags));
        allowedCerts.addAll(OFFICIAL_RELEASE_CERT_SHA256);
        Set<String> archiveCerts = extractCertSha256Set(archiveInfo);
        if (allowedCerts.isEmpty() || archiveCerts.isEmpty()) {
            throw new SecurityException("Could not read APK signing certificate.");
        }
        boolean matchedCert = false;
        for (String cert : archiveCerts) {
            if (allowedCerts.contains(cert)) {
                matchedCert = true;
                break;
            }
        }
        if (!matchedCert) {
            throw new SecurityException("APK signing certificate is not trusted by RNA Plugin.");
        }

        // Prevent downgrade if RNA TV is currently installed
        try {
            PackageInfo installed = pm.getPackageInfo(RNA_TV_PACKAGE, 0);
            if (installed != null) {
                long installedCode = getVersionCodeCompat(installed);
                long archiveCode = getVersionCodeCompat(archiveInfo);
                if (archiveCode < installedCode) {
                    throw new SecurityException("Refusing downgrade (vCode " + archiveCode + " < " + installedCode + ").");
                }
            }
        } catch (PackageManager.NameNotFoundException ignored) {
            // Normal during full recovery when RNA TV is uninstalled
        }

        // Check SHA256SUMS.txt (with GitHub Pages mirror + APK-versionName filename fallback). Never delete staged APK on SHA-256 failure.
        String actualSha = computeFileSha256Hex(apkFile);
        String expectedSha = fetchExpectedSha256(checksumsUrl, expectedAssetName);
        if ((expectedSha == null || expectedSha.isEmpty()) && archiveInfo.versionName != null && !archiveInfo.versionName.trim().isEmpty()) {
            String ver = archiveInfo.versionName.trim();
            if (ver.startsWith("v") || ver.startsWith("V")) ver = ver.substring(1);
            expectedSha = fetchExpectedSha256(checksumsUrl, "RNA-v" + ver + "-github.apk");
        }
        if (expectedSha == null || expectedSha.isEmpty()) {
            if (isAtLeastVersion415(releaseVersion) || isAtLeastVersion415(archiveInfo.versionName)) {
                return new DownloadResult(
                        true,
                        apkFile,
                        releaseVersion,
                        "",
                        actualSha,
                        "SHA-256 checksum unavailable in SHA256SUMS.txt"
                );
            }
            return new DownloadResult(false, apkFile, releaseVersion, "", actualSha, "");
        }
        if (!expectedSha.equalsIgnoreCase(actualSha)) {
            return new DownloadResult(
                    true,
                    apkFile,
                    releaseVersion,
                    expectedSha,
                    actualSha,
                    "SHA-256 checksum mismatch"
            );
        }
        return new DownloadResult(false, apkFile, releaseVersion, expectedSha, actualSha, "");
    }

    private static boolean isAtLeastVersion415(String rawVersion) {
        if (rawVersion == null) return false;
        String clean = rawVersion.trim();
        if (clean.startsWith("v") || clean.startsWith("V")) {
            clean = clean.substring(1);
        }
        String[] parts = clean.split("[^0-9]+");
        if (parts.length < 2) return false;
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = Integer.parseInt(parts[1]);
            int patch = parts.length >= 3 && !parts[2].isEmpty() ? Integer.parseInt(parts[2]) : 0;
            if (major != 4) return major > 4;
            if (minor != 1) return minor > 1;
            return patch >= 5;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static long getVersionCodeCompat(PackageInfo info) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return info.getLongVersionCode();
        }
        return info.versionCode;
    }

    private static Set<String> getPackageCertSha256Set(PackageManager pm, String pkg, int flags) {
        try {
            PackageInfo info = pm.getPackageInfo(pkg, flags);
            return extractCertSha256Set(info);
        } catch (Throwable ignored) {
            return Collections.emptySet();
        }
    }

    @SuppressWarnings("deprecation")
    private static Set<String> extractCertSha256Set(PackageInfo info) {
        Set<String> hashes = new HashSet<>();
        if (info == null) return hashes;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.signingInfo != null) {
                SigningInfo si = info.signingInfo;
                Signature[] sigs = si.hasMultipleSigners()
                        ? si.getApkContentsSigners()
                        : si.getSigningCertificateHistory();
                if (sigs != null) {
                    for (Signature s : sigs) {
                        if (s != null) hashes.add(sha256Hex(s.toByteArray()));
                    }
                }
            } else if (info.signatures != null) {
                for (Signature s : info.signatures) {
                    if (s != null) hashes.add(sha256Hex(s.toByteArray()));
                }
            }
        } catch (Throwable ignored) {
        }
        return hashes;
    }

    private static String fetchExpectedSha256(String checksumsUrl, String assetName) {
        if (assetName == null || assetName.trim().isEmpty()) return null;
        String[] candidates = new String[] { checksumsUrl, WEBSITE_CHECKSUMS_URL };
        String lowerTarget = assetName.toLowerCase(Locale.US);
        String lastTried = null;
        for (String url : candidates) {
            if (url == null || url.trim().isEmpty()) continue;
            String trimmedUrl = url.trim();
            if (trimmedUrl.equalsIgnoreCase(lastTried)) continue;
            lastTried = trimmedUrl;
            try {
                requireTrustedHttpsUrl(trimmedUrl);
                String body = httpGetString(trimmedUrl, 8000);
                BufferedReader br = new BufferedReader(new StringReader(body));
                String line;
                while ((line = br.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                    String[] parts = trimmed.split("\\s+");
                    if (parts.length < 2) continue;
                    String hash = parts[0].trim();
                    String filePart = parts[parts.length - 1].replace("*", "").trim();
                    int slash = filePart.lastIndexOf('/');
                    if (slash >= 0) filePart = filePart.substring(slash + 1);
                    if (filePart.toLowerCase(Locale.US).equals(lowerTarget) && hash.matches("^[0-9a-fA-F]{64}$")) {
                        return hash.toLowerCase(Locale.US);
                    }
                }
            } catch (Throwable ignored) {
                // Fall through to GitHub Pages mirror
            }
        }
        return null;
    }

    private static String deriveChecksumsUrl(String apkUrl) {
        try {
            int q = apkUrl.indexOf('?');
            String clean = q >= 0 ? apkUrl.substring(0, q) : apkUrl;
            int slash = clean.lastIndexOf('/');
            if (slash > 0) {
                String candidate = clean.substring(0, slash + 1) + "SHA256SUMS.txt";
                requireTrustedHttpsUrl(candidate);
                return candidate;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String computeFileSha256Hex(File file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(file);
            byte[] buf = new byte[16384];
            int r;
            while ((r = fis.read(buf)) != -1) {
                md.update(buf, 0, r);
            }
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (Throwable ignored) {}
            }
        }
        return bytesToHex(md.digest());
    }

    private static String sha256Hex(byte[] data) throws Exception {
        return bytesToHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.US, "%02x", b & 0xFF));
        }
        return sb.toString();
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
            int total = 0;
            while ((r = in.read(buf)) != -1) {
                total += r;
                if (total > 2 * 1024 * 1024) {
                    throw new SecurityException("Response exceeded maximum size limit.");
                }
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
            requireTrustedHttpsUrl(current);
            URL url = new URL(current);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs * 2);
            conn.setRequestProperty("User-Agent", USER_AGENT);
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
                String resolved = new URL(url, loc).toString();
                requireTrustedHttpsUrl(resolved);
                current = resolved;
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
