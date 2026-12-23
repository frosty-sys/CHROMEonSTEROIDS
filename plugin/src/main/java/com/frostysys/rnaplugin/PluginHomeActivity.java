package com.frostysys.rnaplugin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bulletproof failsafe HOME launcher for RNA TV.
 * Pure Java + legacy XML Views with synchronous commit() crash-loop circuit breaker.
 */
public class PluginHomeActivity extends Activity {

    public static final String EXTRA_STAY_IN_FALLBACK = "stay_in_fallback";

    private final ExecutorService bgExecutor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<AppEntry> appEntries = new ArrayList<>();
    private AppGridAdapter gridAdapter;

    private TextView txtClock;
    private TextView txtFallbackBanner;
    private TextView txtRecoveryStatus;
    private LinearLayout panelRecovery;
    private ProgressBar progressDownload;
    private Button btnRestoreRna;
    private Button btnInstallDownloaded;
    private File downloadedApkFile;

    private final Runnable clockTicker = new Runnable() {
        @Override
        public void run() {
            updateClock();
            mainHandler.postDelayed(this, 30000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            if (!PluginPrefs.isSetupComplete(this)) {
                safeStartActivity(new Intent(this, SetupWizardActivity.class));
                finish();
                return;
            }

            setContentView(R.layout.activity_plugin_home);
            bindViews();

            downloadedApkFile = RnaRecoveryUpdater.getCachedDownloadedApk(this);
            updateInstallButtonState();

            boolean stayInFallback = getIntent() != null && getIntent().getBooleanExtra(EXTRA_STAY_IN_FALLBACK, false);
            handleLaunchOrCircuitBreaker(stayInFallback);

            loadInstalledAppsAsync();
        } catch (Throwable t) {
            // Last-resort safety: keep fallback UI alive even if anything unexpected occurs.
            try {
                setContentView(R.layout.activity_plugin_home);
                bindViews();
                showFallbackMode("Safe Fallback Mode active (recovered from error).");
                loadInstalledAppsAsync();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        boolean stay = intent != null && intent.getBooleanExtra(EXTRA_STAY_IN_FALLBACK, false);
        handleLaunchOrCircuitBreaker(stay);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateClock();
        mainHandler.removeCallbacks(clockTicker);
        mainHandler.postDelayed(clockTicker, 30000L);
        if (btnRestoreRna != null) {
            btnRestoreRna.requestFocus();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(clockTicker);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacks(clockTicker);
        bgExecutor.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        // HOME launcher: swallow Back so the user is never dropped to a black screen.
    }

    private void bindViews() {
        txtClock = findViewById(R.id.txt_clock);
        txtFallbackBanner = findViewById(R.id.txt_fallback_banner);
        txtRecoveryStatus = findViewById(R.id.txt_recovery_status);
        panelRecovery = findViewById(R.id.panel_recovery_ladder);
        progressDownload = findViewById(R.id.progress_recovery_download);
        btnRestoreRna = findViewById(R.id.btn_restore_rna);
        btnInstallDownloaded = findViewById(R.id.btn_install_downloaded_rna);

        Button btnToggleRecovery = findViewById(R.id.btn_toggle_recovery);
        Button btnClearStorage = findViewById(R.id.btn_clear_rna_storage);
        Button btnCheckLatest = findViewById(R.id.btn_check_latest_apk);
        Button btnUninstall = findViewById(R.id.btn_uninstall_rna);
        Button btnSettings = findViewById(R.id.btn_system_settings);
        Button btnAdb = findViewById(R.id.btn_adb_tools);
        Button btnSetup = findViewById(R.id.btn_setup_wizard);
        GridView gridApps = findViewById(R.id.grid_installed_apps);

        btnRestoreRna.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                attemptExplicitRestoreRna();
            }
        });

        btnToggleRecovery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean show = panelRecovery.getVisibility() != View.VISIBLE;
                panelRecovery.setVisibility(show ? View.VISIBLE : View.GONE);
            }
        });

        btnClearStorage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showClearStorageOptions();
            }
        });

        btnCheckLatest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkAndDownloadLatestRna();
            }
        });

        btnUninstall.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                uninstallRnaTv();
            }
        });

        btnInstallDownloaded.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                installDownloadedApk();
            }
        });

        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStartActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });

        btnAdb.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStartActivity(new Intent(PluginHomeActivity.this, AdbRecoveryActivity.class));
            }
        });

        btnSetup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStartActivity(new Intent(PluginHomeActivity.this, SetupWizardActivity.class));
            }
        });

        gridAdapter = new AppGridAdapter();
        gridApps.setAdapter(gridAdapter);
        gridApps.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < appEntries.size()) {
                    launchAppEntry(appEntries.get(position));
                }
            }
        });
    }

    private void handleLaunchOrCircuitBreaker(boolean stayInFallback) {
        Intent rnaIntent = getRnaLaunchIntent();
        if (rnaIntent == null) {
            PluginPrefs.setRecoveryLockSync(this, true);
            showFallbackMode(getString(R.string.fallback_banner_missing));
            return;
        }

        if (stayInFallback || PluginPrefs.isRecoveryLock(this)) {
            showFallbackMode(getString(R.string.fallback_banner_crash));
            return;
        }

        long now = System.currentTimeMillis();
        long lastLaunch = PluginPrefs.getLastLaunchMs(this);
        long elapsed = now - lastLaunch;

        if (lastLaunch > 0L && elapsed >= 0L && elapsed < PluginPrefs.CRASH_BOUNCE_WINDOW_MS) {
            int fails = PluginPrefs.getRapidFailCount(this) + 1;
            PluginPrefs.setRapidFailCountSync(this, fails);
            PluginPrefs.setRecoveryLockSync(this, true);
            showFallbackMode(getString(R.string.fallback_banner_crash) + " (rapid bounce #" + fails + ")");
            return;
        }

        if (lastLaunch > 0L && elapsed > PluginPrefs.HEALTHY_RESET_WINDOW_MS) {
            PluginPrefs.setRapidFailCountSync(this, 0);
        }

        // Persist timestamp synchronously BEFORE starting RNA TV so a rapid crash trips next resume.
        PluginPrefs.recordLaunchTimestampSync(this, now);
        if (!safeStartActivity(rnaIntent)) {
            PluginPrefs.setRecoveryLockSync(this, true);
            showFallbackMode(getString(R.string.fallback_banner_crash));
        }
    }

    private void attemptExplicitRestoreRna() {
        Intent rnaIntent = getRnaLaunchIntent();
        if (rnaIntent == null) {
            showFallbackMode(getString(R.string.fallback_banner_missing));
            setRecoveryStatus("RNA TV is not installed. Use 'Check Latest RNA TV APK' below.");
            return;
        }
        long now = System.currentTimeMillis();
        PluginPrefs.clearLaunchStateForExplicitRestoreSync(this, now);
        if (!safeStartActivity(rnaIntent)) {
            PluginPrefs.setRecoveryLockSync(this, true);
            showFallbackMode(getString(R.string.fallback_banner_crash));
            setRecoveryStatus("Launch failed. Try Clear RNA Storage or Reinstall Latest APK.");
        }
    }

    private void showFallbackMode(String message) {
        if (txtFallbackBanner != null) {
            txtFallbackBanner.setText(message);
            txtFallbackBanner.setVisibility(View.VISIBLE);
        }
        if (panelRecovery != null) {
            panelRecovery.setVisibility(View.VISIBLE);
        }
        if (btnRestoreRna != null) {
            btnRestoreRna.requestFocus();
        }
    }

    private void setRecoveryStatus(final String text) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (txtRecoveryStatus != null) {
                    txtRecoveryStatus.setText("Status: " + text);
                }
            }
        });
    }

    private void showClearStorageOptions() {
        try {
            new AlertDialog.Builder(this)
                    .setTitle("Clear RNA Storage")
                    .setMessage("Step 1 of recovery ladder: open RNA TV App Info to clear storage/cache, or use Emergency ADB to run pm clear.")
                    .setPositiveButton("Open App Info", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            i.setData(Uri.parse("package:" + RnaRecoveryUpdater.RNA_TV_PACKAGE));
                            if (!safeStartActivity(i)) {
                                Toast.makeText(PluginHomeActivity.this, "App Info unavailable.", Toast.LENGTH_SHORT).show();
                            }
                        }
                    })
                    .setNeutralButton("Open ADB Tools", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            safeStartActivity(new Intent(PluginHomeActivity.this, AdbRecoveryActivity.class));
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } catch (Throwable t) {
            Toast.makeText(this, "Could not show dialog.", Toast.LENGTH_SHORT).show();
        }
    }

    private void checkAndDownloadLatestRna() {
        setRecoveryStatus("Checking latest RNA TV release...");
        progressDownload.setVisibility(View.VISIBLE);
        progressDownload.setProgress(0);
        bgExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final RnaRecoveryUpdater.ReleaseInfo info = RnaRecoveryUpdater.fetchLatestRnaRelease();
                    setRecoveryStatus("Downloading RNA TV v" + info.version + "...");
                    final File apk = RnaRecoveryUpdater.downloadApkAtomic(
                            PluginHomeActivity.this,
                            info,
                            new RnaRecoveryUpdater.DownloadProgressListener() {
                                @Override
                                public void onProgress(final int percent, long downloadedBytes, long totalBytes) {
                                    mainHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            progressDownload.setProgress(percent);
                                            setRecoveryStatus("Downloading v" + info.version + " (" + percent + "%)");
                                        }
                                    });
                                }
                            }
                    );
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            downloadedApkFile = apk;
                            progressDownload.setProgress(100);
                            updateInstallButtonState();
                            setRecoveryStatus("Ready: " + apk.getName() + ". Uninstall old if signature differs, then Install.");
                        }
                    });
                } catch (final Throwable t) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            progressDownload.setVisibility(View.GONE);
                            setRecoveryStatus("Download failed: " + t.getMessage());
                        }
                    });
                }
            }
        });
    }

    private void uninstallRnaTv() {
        try {
            Intent del = new Intent(Intent.ACTION_DELETE);
            del.setData(Uri.parse("package:" + RnaRecoveryUpdater.RNA_TV_PACKAGE));
            del.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!safeStartActivity(del)) {
                Toast.makeText(this, "Uninstall dialog unavailable.", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            Toast.makeText(this, "Uninstall failed: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void installDownloadedApk() {
        if (downloadedApkFile == null || !downloadedApkFile.exists()) {
            downloadedApkFile = RnaRecoveryUpdater.getCachedDownloadedApk(this);
        }
        if (downloadedApkFile == null || !downloadedApkFile.exists()) {
            setRecoveryStatus("No downloaded APK yet. Click Check Latest RNA TV APK first.");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                if (!getPackageManager().canRequestPackageInstalls()) {
                    Intent allow = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                    allow.setData(Uri.parse("package:" + getPackageName()));
                    safeStartActivity(allow);
                    setRecoveryStatus("Allow Install Unknown Apps, then click Install again.");
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Uri uri = PluginApkFileProvider.getUriForApk(downloadedApkFile);
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!safeStartActivity(install)) {
                setRecoveryStatus("No package installer available on this TV.");
            }
        } catch (Throwable t) {
            setRecoveryStatus("Install launch failed: " + t.getMessage());
        }
    }

    private void updateInstallButtonState() {
        if (btnInstallDownloaded == null) return;
        boolean ready = downloadedApkFile != null && downloadedApkFile.exists();
        btnInstallDownloaded.setEnabled(ready);
        btnInstallDownloaded.setAlpha(ready ? 1.0f : 0.5f);
        if (ready) {
            String ver = PluginPrefs.getDownloadedApkVersion(this);
            btnInstallDownloaded.setText(ver.isEmpty() ? getString(R.string.btn_reinstall_rna) : ("Install RNA TV v" + ver));
        } else {
            btnInstallDownloaded.setText(R.string.btn_reinstall_rna);
        }
    }

    private Intent getRnaLaunchIntent() {
        try {
            PackageManager pm = getPackageManager();
            Intent lb = pm.getLeanbackLaunchIntentForPackage(RnaRecoveryUpdater.RNA_TV_PACKAGE);
            if (lb != null) {
                lb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                return lb;
            }
            Intent std = pm.getLaunchIntentForPackage(RnaRecoveryUpdater.RNA_TV_PACKAGE);
            if (std != null) {
                std.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                return std;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void loadInstalledAppsAsync() {
        bgExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final List<AppEntry> result = new ArrayList<>();
                try {
                    PackageManager pm = getPackageManager();
                    Map<String, ResolveInfo> dedup = new LinkedHashMap<>();

                    Intent leanback = new Intent(Intent.ACTION_MAIN);
                    leanback.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
                    for (ResolveInfo ri : pm.queryIntentActivities(leanback, 0)) {
                        if (ri == null || ri.activityInfo == null) continue;
                        String pkg = ri.activityInfo.packageName;
                        if (pkg == null || pkg.equals(getPackageName())) continue;
                        dedup.put(pkg, ri);
                    }

                    Intent launcher = new Intent(Intent.ACTION_MAIN);
                    launcher.addCategory(Intent.CATEGORY_LAUNCHER);
                    for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
                        if (ri == null || ri.activityInfo == null) continue;
                        String pkg = ri.activityInfo.packageName;
                        if (pkg == null || pkg.equals(getPackageName())) continue;
                        if (!dedup.containsKey(pkg)) {
                            dedup.put(pkg, ri);
                        }
                    }

                    for (ResolveInfo ri : dedup.values()) {
                        String pkg = ri.activityInfo.packageName;
                        String cls = ri.activityInfo.name;
                        CharSequence rawLabel = ri.loadLabel(pm);
                        String label = rawLabel != null ? rawLabel.toString() : pkg;
                        Drawable icon = null;
                        try {
                            icon = ri.loadIcon(pm);
                        } catch (Throwable ignored) {
                        }
                        result.add(new AppEntry(pkg, cls, label, icon));
                    }

                    Collections.sort(result, new Comparator<AppEntry>() {
                        @Override
                        public int compare(AppEntry a, AppEntry b) {
                            return a.label.compareToIgnoreCase(b.label);
                        }
                    });
                } catch (Throwable ignored) {
                }

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        appEntries.clear();
                        appEntries.addAll(result);
                        if (gridAdapter != null) {
                            gridAdapter.notifyDataSetChanged();
                        }
                    }
                });
            }
        });
    }

    private void launchAppEntry(AppEntry entry) {
        try {
            Intent launch = new Intent(Intent.ACTION_MAIN);
            launch.addCategory(Intent.CATEGORY_LAUNCHER);
            launch.setClassName(entry.packageName, entry.className);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!safeStartActivity(launch)) {
                Intent fallback = getPackageManager().getLaunchIntentForPackage(entry.packageName);
                if (fallback != null) {
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    safeStartActivity(fallback);
                } else {
                    Toast.makeText(this, "Cannot launch " + entry.label, Toast.LENGTH_SHORT).show();
                }
            }
        } catch (Throwable t) {
            Toast.makeText(this, "Launch error: " + entry.label, Toast.LENGTH_SHORT).show();
        }
    }

    private boolean safeStartActivity(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void updateClock() {
        if (txtClock == null) return;
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
            txtClock.setText(fmt.format(new Date()));
        } catch (Throwable ignored) {
        }
    }

    private static final class AppEntry {
        final String packageName;
        final String className;
        final String label;
        final Drawable icon;

        AppEntry(String packageName, String className, String label, Drawable icon) {
            this.packageName = packageName;
            this.className = className;
            this.label = label;
            this.icon = icon;
        }
    }

    private final class AppGridAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return appEntries.size();
        }

        @Override
        public Object getItem(int position) {
            return appEntries.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            ViewHolder holder;
            if (row == null) {
                row = LayoutInflater.from(PluginHomeActivity.this).inflate(R.layout.item_legacy_app, parent, false);
                holder = new ViewHolder();
                holder.icon = row.findViewById(R.id.img_app_icon);
                holder.label = row.findViewById(R.id.txt_app_label);
                row.setTag(holder);
            } else {
                holder = (ViewHolder) row.getTag();
            }
            AppEntry entry = appEntries.get(position);
            holder.label.setText(entry.label);
            if (entry.icon != null) {
                holder.icon.setImageDrawable(entry.icon);
            } else {
                holder.icon.setImageResource(R.drawable.ic_plugin_launcher);
            }
            return row;
        }
    }

    private static final class ViewHolder {
        ImageView icon;
        TextView label;
    }
}
