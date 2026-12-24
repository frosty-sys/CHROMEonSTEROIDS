package com.frostysys.rnaplugin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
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
import android.view.Window;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageButton;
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
 * Pure-Java failsafe HOME launcher styled to match RNA. TV's dark glass UI.
 * Only Home (Favorites dock + recovery actions) and Apps tabs, live clock, About popup,
 * and Android Settings. Zero external dependencies + synchronous commit() circuit breaker.
 */
public class PluginHomeActivity extends Activity {

    public static final String EXTRA_STAY_IN_FALLBACK = "stay_in_fallback";
    public static final String EXTRA_OPEN_PLUGIN_UI = "com.frostysys.rnaplugin.EXTRA_OPEN_PLUGIN_UI";

    private static final String URL_WEBSITE = "https://frosty-sys.github.io/rnatv/";
    private static final String URL_GITHUB = "https://github.com/frosty-sys/rnatv";
    private static final String URL_RELEASES = "https://github.com/frosty-sys/rnatv/releases";
    private static final String URL_HELP = "https://frosty-sys.github.io/rnatv/help/";

    private final ExecutorService bgExecutor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<AppEntry> appEntries = new ArrayList<>();
    private final Map<String, AppEntry> entryByPackage = new LinkedHashMap<>();
    private AppGridAdapter gridAdapter;

    private int activeTab = 0; // 0 = Home, 1 = Apps
    private Button btnTabHome;
    private Button btnTabApps;
    private LinearLayout tabHomeContainer;
    private LinearLayout tabAppsContainer;
    private LinearLayout rowFavorites;

    private TextView txtClock;
    private TextView txtFallbackBanner;
    private TextView txtRecoveryStatus;
    private LinearLayout panelRecovery;
    private ProgressBar progressDownload;
    private Button btnInstallDownloaded;
    private View firstRestoreTile;
    private File downloadedApkFile;
    private boolean isForeground = false;
    private AlertDialog pendingUpdateDialog;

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
            selectTab(0);
            rebuildFavoritesDock();

            downloadedApkFile = RnaRecoveryUpdater.getCachedDownloadedApk(this);
            updateInstallButtonState();

            handleLaunchIntent(getIntent());

            loadInstalledAppsAsync();
        } catch (Throwable t) {
            try {
                setContentView(R.layout.activity_plugin_home);
                bindViews();
                selectTab(0);
                rebuildFavoritesDock();
                showFallbackMode("Safe Fallback active.");
                loadInstalledAppsAsync();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        isForeground = true;
        updateClock();
        mainHandler.removeCallbacks(clockTicker);
        mainHandler.postDelayed(clockTicker, 30000L);
        refreshPendingUpdatePrompt();
        if (activeTab == 0 && firstRestoreTile != null) {
            firstRestoreTile.requestFocus();
        }
    }

    @Override
    protected void onPause() {
        isForeground = false;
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
        // HOME launcher: if on Apps tab or Recovery panel open, go back to Home; never exit to black screen.
        if (activeTab == 1) {
            selectTab(0);
            return;
        }
        if (panelRecovery != null && panelRecovery.getVisibility() == View.VISIBLE
                && !PluginPrefs.isRecoveryLock(this)) {
            panelRecovery.setVisibility(View.GONE);
            if (firstRestoreTile != null) firstRestoreTile.requestFocus();
        }
    }

    private void bindViews() {
        btnTabHome = findViewById(R.id.btn_tab_home);
        btnTabApps = findViewById(R.id.btn_tab_apps);
        tabHomeContainer = findViewById(R.id.tab_home_container);
        tabAppsContainer = findViewById(R.id.tab_apps_container);
        rowFavorites = findViewById(R.id.row_favorites);

        txtClock = findViewById(R.id.txt_clock);
        txtFallbackBanner = findViewById(R.id.txt_fallback_banner);
        txtRecoveryStatus = findViewById(R.id.txt_recovery_status);
        panelRecovery = findViewById(R.id.panel_recovery_ladder);
        progressDownload = findViewById(R.id.progress_recovery_download);
        btnInstallDownloaded = findViewById(R.id.btn_install_downloaded_rna);

        Button btnClearStorage = findViewById(R.id.btn_clear_rna_storage);
        Button btnCheckLatest = findViewById(R.id.btn_check_latest_apk);
        Button btnUninstall = findViewById(R.id.btn_uninstall_rna);
        Button btnAdb = findViewById(R.id.btn_adb_tools);
        Button btnSetup = findViewById(R.id.btn_setup_wizard);
        ImageButton btnAbout = findViewById(R.id.btn_about_plugin);
        ImageButton btnSettings = findViewById(R.id.btn_system_settings);
        GridView gridApps = findViewById(R.id.grid_installed_apps);

        btnTabHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(0);
            }
        });

        btnTabApps.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(1);
            }
        });

        btnAbout.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAboutDialog();
            }
        });

        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                safeStartActivity(new Intent(Settings.ACTION_SETTINGS));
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
        gridApps.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < appEntries.size()) {
                    showAppOptionsDialog(appEntries.get(position), false);
                    return true;
                }
                return false;
            }
        });
    }

    private void selectTab(int tab) {
        activeTab = tab;
        boolean isHome = (tab == 0);
        if (tabHomeContainer != null) {
            tabHomeContainer.setVisibility(isHome ? View.VISIBLE : View.GONE);
        }
        if (tabAppsContainer != null) {
            tabAppsContainer.setVisibility(isHome ? View.GONE : View.VISIBLE);
        }
        if (btnTabHome != null) {
            btnTabHome.setSelected(isHome);
            btnTabHome.setTextColor(isHome ? Color.parseColor("#FF070A12") : Color.parseColor("#FF9AA3B5"));
        }
        if (btnTabApps != null) {
            btnTabApps.setSelected(!isHome);
            btnTabApps.setTextColor(!isHome ? Color.parseColor("#FF070A12") : Color.parseColor("#FF9AA3B5"));
        }
    }

    private void rebuildFavoritesDock() {
        if (rowFavorites == null) return;
        rowFavorites.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        // 1. Restore RNA — ALWAYS FIRST in Favorites dock (matches RNA TV failsafe rule)
        View restoreView = createDockActionTile(inflater, R.drawable.bg_fav_restore_circle, "↻", "Restore RNA",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        attemptExplicitRestoreRna();
                    }
                });
        firstRestoreTile = restoreView;
        rowFavorites.addView(restoreView);

        // 2. Pinned Favorite Apps (persisted in PluginPrefs)
        List<String> favPkgs = PluginPrefs.getFavoritePackages(this);
        for (final String pkg : favPkgs) {
            final AppEntry entry = entryByPackage.get(pkg);
            if (entry == null) continue;
            View tile = inflater.inflate(R.layout.item_favorite_app, rowFavorites, false);
            ImageView icon = tile.findViewById(R.id.img_fav_icon);
            TextView label = tile.findViewById(R.id.txt_fav_label);
            label.setText(entry.label);
            if (entry.icon != null) {
                icon.setImageDrawable(entry.icon);
            } else {
                icon.setImageResource(R.drawable.ic_plugin_launcher);
            }
            tile.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchAppEntry(entry);
                }
            });
            tile.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showAppOptionsDialog(entry, true);
                    return true;
                }
            });
            rowFavorites.addView(tile);
        }

        // 3. Add Apps (+), matching RNA TV's Favorites dock end tile
        View addView = createDockActionTile(inflater, R.drawable.bg_fav_action_circle, "+", "Add Apps",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showAddFavoriteDialog();
                    }
                });
        rowFavorites.addView(addView);

        // 4. Recovery ladder toggle
        View recView = createDockActionTile(inflater, R.drawable.bg_fav_action_circle, "⚙", "Recovery",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (panelRecovery != null) {
                            boolean show = panelRecovery.getVisibility() != View.VISIBLE;
                            panelRecovery.setVisibility(show ? View.VISIBLE : View.GONE);
                        }
                    }
                });
        rowFavorites.addView(recView);
    }

    private View createDockActionTile(LayoutInflater inflater, int bgRes, String glyph, String label, View.OnClickListener clickListener) {
        View tile = inflater.inflate(R.layout.item_favorite_app, rowFavorites, false);
        FrameLayout frame = tile.findViewById(R.id.fav_circle_frame);
        ImageView icon = tile.findViewById(R.id.img_fav_icon);
        TextView txtGlyph = tile.findViewById(R.id.txt_fav_glyph);
        TextView txtLabel = tile.findViewById(R.id.txt_fav_label);
        frame.setBackgroundResource(bgRes);
        icon.setVisibility(View.GONE);
        txtGlyph.setVisibility(View.VISIBLE);
        txtGlyph.setText(glyph);
        txtLabel.setText(label);
        tile.setOnClickListener(clickListener);
        return tile;
    }

    private void showAddFavoriteDialog() {
        if (appEntries.isEmpty()) {
            Toast.makeText(this, "Apps are still loading...", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> currentFavs = PluginPrefs.getFavoritePackages(this);
        final List<AppEntry> candidates = new ArrayList<>();
        for (AppEntry e : appEntries) {
            if (!currentFavs.contains(e.packageName)) {
                candidates.add(e);
            }
        }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "All apps are already in Favorites", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            names[i] = candidates.get(i).label;
        }
        new AlertDialog.Builder(this)
                .setTitle("Add to Favorites")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which >= 0 && which < candidates.size()) {
                            currentFavs.add(candidates.get(which).packageName);
                            PluginPrefs.saveFavoritePackages(PluginHomeActivity.this, currentFavs);
                            rebuildFavoritesDock();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAppOptionsDialog(final AppEntry entry, final boolean fromFavorites) {
        final List<String> favs = PluginPrefs.getFavoritePackages(this);
        final boolean isFav = favs.contains(entry.packageName);
        final int idx = favs.indexOf(entry.packageName);

        final List<String> options = new ArrayList<>();
        options.add("Open");
        if (fromFavorites && idx > 0) options.add("Move Left");
        if (fromFavorites && idx >= 0 && idx < favs.size() - 1) options.add("Move Right");
        options.add(isFav ? "Remove from Favorites" : "Add to Favorites");
        options.add("App Info");

        new AlertDialog.Builder(this)
                .setTitle(entry.label)
                .setItems(options.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String choice = options.get(which);
                        if ("Open".equals(choice)) {
                            launchAppEntry(entry);
                        } else if ("Move Left".equals(choice) && idx > 0) {
                            Collections.swap(favs, idx, idx - 1);
                            PluginPrefs.saveFavoritePackages(PluginHomeActivity.this, favs);
                            rebuildFavoritesDock();
                        } else if ("Move Right".equals(choice) && idx >= 0 && idx < favs.size() - 1) {
                            Collections.swap(favs, idx, idx + 1);
                            PluginPrefs.saveFavoritePackages(PluginHomeActivity.this, favs);
                            rebuildFavoritesDock();
                        } else if ("Remove from Favorites".equals(choice)) {
                            favs.remove(entry.packageName);
                            PluginPrefs.saveFavoritePackages(PluginHomeActivity.this, favs);
                            rebuildFavoritesDock();
                        } else if ("Add to Favorites".equals(choice)) {
                            if (!favs.contains(entry.packageName)) {
                                favs.add(entry.packageName);
                                PluginPrefs.saveFavoritePackages(PluginHomeActivity.this, favs);
                                rebuildFavoritesDock();
                                Toast.makeText(PluginHomeActivity.this, "Added to Favorites", Toast.LENGTH_SHORT).show();
                            }
                        } else if ("App Info".equals(choice)) {
                            Intent info = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            info.setData(Uri.parse("package:" + entry.packageName));
                            safeStartActivity(info);
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAboutDialog() {
        try {
            View view = LayoutInflater.from(this).inflate(R.layout.dialog_plugin_about, null);
            TextView ver = view.findViewById(R.id.txt_about_version);
            if (ver != null) {
                ver.setText("v" + BuildConfig.VERSION_NAME + " (code " + BuildConfig.VERSION_CODE + ") • Created by frosty-sys (FrostySYS)");
            }
            final AlertDialog dialog = new AlertDialog.Builder(this)
                    .setView(view)
                    .create();
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
            view.findViewById(R.id.btn_about_website).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openUrl(URL_WEBSITE);
                }
            });
            view.findViewById(R.id.btn_about_github).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openUrl(URL_GITHUB);
                }
            });
            view.findViewById(R.id.btn_about_releases).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openUrl(URL_RELEASES);
                }
            });
            view.findViewById(R.id.btn_about_help).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openUrl(URL_HELP);
                }
            });
            View closeBtn = view.findViewById(R.id.btn_about_close);
            closeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                }
            });
            dialog.show();
            closeBtn.requestFocus();
        } catch (Throwable t) {
            Toast.makeText(this, "RNA Plugin v" + BuildConfig.VERSION_NAME + " by frosty-sys (GPL-3.0)", Toast.LENGTH_LONG).show();
        }
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!safeStartActivity(i)) {
                Toast.makeText(this, url, Toast.LENGTH_LONG).show();
            }
        } catch (Throwable t) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }

    private boolean isIntentionalManualOpen(Intent intent) {
        if (intent == null) return false;
        if (intent.getBooleanExtra(EXTRA_OPEN_PLUGIN_UI, false)) return true;
        if (intent.getBooleanExtra(EXTRA_STAY_IN_FALLBACK, false)) return true;
        return Intent.ACTION_MAIN.equals(intent.getAction()) && !intent.hasCategory(Intent.CATEGORY_HOME);
    }

    private void handleLaunchIntent(Intent intent) {
        if (isIntentionalManualOpen(intent)) {
            // Intentional manual open from RNA TV or app drawer:
            // never auto-redirect back to RNA TV, never record auto-launch timestamp,
            // and never increment rapid_fail_count or show a false crash banner.
            PluginPrefs.clearAutoLaunchTimestampSync(this);
            if (PluginPrefs.isRecoveryLock(this)) {
                showFallbackMode(getString(R.string.fallback_banner_crash));
            } else if (getRnaLaunchIntent() == null) {
                showFallbackMode(getString(R.string.fallback_banner_missing));
            } else {
                showNormalPluginUi();
            }
            return;
        }
        handleHomeLaunchOrCircuitBreaker();
    }

    private void handleHomeLaunchOrCircuitBreaker() {
        Intent rnaIntent = getRnaLaunchIntent();
        if (rnaIntent == null) {
            PluginPrefs.setRecoveryLockSync(this, true);
            showFallbackMode(getString(R.string.fallback_banner_missing));
            return;
        }

        if (PluginPrefs.isRecoveryLock(this)) {
            showFallbackMode(getString(R.string.fallback_banner_crash));
            return;
        }

        long now = System.currentTimeMillis();
        long lastAutoLaunch = PluginPrefs.getLastAutoLaunchMs(this);
        long elapsed = now - lastAutoLaunch;

        if (lastAutoLaunch > 0L && elapsed >= 0L && elapsed < PluginPrefs.CRASH_BOUNCE_WINDOW_MS) {
            int fails = PluginPrefs.getRapidFailCount(this) + 1;
            PluginPrefs.setRapidFailCountSync(this, fails);
            PluginPrefs.setRecoveryLockSync(this, true);
            showFallbackMode(getString(R.string.fallback_banner_crash) + " (#" + fails + ")");
            return;
        }

        if (lastAutoLaunch > 0L && elapsed > PluginPrefs.HEALTHY_RESET_WINDOW_MS) {
            PluginPrefs.setRapidFailCountSync(this, 0);
        }

        PluginPrefs.recordAutoLaunchTimestampSync(this, now);
        if (!safeStartActivity(rnaIntent)) {
            PluginPrefs.setRecoveryLockSync(this, true);
            showFallbackMode(getString(R.string.fallback_banner_crash));
        }
    }

    private void showNormalPluginUi() {
        if (txtFallbackBanner != null) {
            txtFallbackBanner.setVisibility(View.GONE);
        }
        if (panelRecovery != null) {
            panelRecovery.setVisibility(View.GONE);
        }
        if (firstRestoreTile != null) {
            firstRestoreTile.requestFocus();
        }
    }

    private void attemptExplicitRestoreRna() {
        Intent rnaIntent = getRnaLaunchIntent();
        if (rnaIntent == null) {
            showFallbackMode(getString(R.string.fallback_banner_missing));
            setRecoveryStatus("RNA. TV not installed");
            return;
        }
        long now = System.currentTimeMillis();
        PluginPrefs.clearLaunchStateForExplicitRestoreSync(this, now);
        if (!safeStartActivity(rnaIntent)) {
            PluginPrefs.setRecoveryLockSync(this, true);
            showFallbackMode(getString(R.string.fallback_banner_crash));
            setRecoveryStatus("Launch failed");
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
        if (firstRestoreTile != null) {
            firstRestoreTile.requestFocus();
        }
    }

    private void setRecoveryStatus(final String text) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (txtRecoveryStatus != null) {
                    txtRecoveryStatus.setText(text);
                }
            }
        });
    }

    private void showClearStorageOptions() {
        try {
            new AlertDialog.Builder(this)
                    .setTitle("Clear RNA Storage")
                    .setMessage("Open RNA. TV App Info to clear storage/cache, or use Emergency ADB.")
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
                    .setNeutralButton("ADB Tools", new DialogInterface.OnClickListener() {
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
        setRecoveryStatus("Checking latest release...");
        progressDownload.setVisibility(View.VISIBLE);
        progressDownload.setProgress(0);
        RnaRecoveryUpdater.startBackgroundRecoveryDownload(this, new RnaRecoveryUpdater.BackgroundDownloadCallback() {
            @Override
            public void onStatus(final String message) {
                setRecoveryStatus(message);
            }

            @Override
            public void onProgress(final int percent) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (progressDownload != null) {
                            progressDownload.setVisibility(View.VISIBLE);
                            progressDownload.setProgress(percent);
                        }
                    }
                });
            }

            @Override
            public void onComplete(final RnaRecoveryUpdater.DownloadResult result) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        downloadedApkFile = result.apkFile;
                        if (progressDownload != null) progressDownload.setProgress(100);
                        updateInstallButtonState();
                        if (result.checksumFailed) {
                            setRecoveryStatus("SHA-256 checksum failed");
                        } else {
                            setRecoveryStatus("Ready: " + result.apkFile.getName());
                        }
                        if (isForeground && !isFinishing()) {
                            refreshPendingUpdatePrompt();
                        }
                    }
                });
            }

            @Override
            public void onError(final String message) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (progressDownload != null) progressDownload.setVisibility(View.GONE);
                        setRecoveryStatus("Failed: " + message);
                    }
                });
            }
        });
    }

    private void refreshPendingUpdatePrompt() {
        final String state = PluginPrefs.getPendingUpdateState(this);
        final String path = PluginPrefs.getPendingUpdatePath(this);
        if (state == null || state.isEmpty() || path == null || path.isEmpty()) return;
        final File apk = new File(path);
        if (!apk.exists() || apk.length() < 10_000L) {
            PluginPrefs.clearPendingUpdateSync(this);
            return;
        }
        downloadedApkFile = apk;
        updateInstallButtonState();
        if (pendingUpdateDialog != null && pendingUpdateDialog.isShowing()) return;

        final boolean checksumFailed = PluginPrefs.PENDING_STATE_CHECKSUM_FAILED.equals(state);
        final String ver = PluginPrefs.getPendingUpdateVersion(this);
        final String expectedSha = PluginPrefs.getPendingUpdateExpectedSha(this);
        final String actualSha = PluginPrefs.getPendingUpdateActualSha(this);
        final String reason = PluginPrefs.getPendingUpdateReason(this);

        String title = checksumFailed
                ? "SHA-256 checksum failed"
                : ("Update ready" + (ver.isEmpty() ? "" : (" (v" + ver + ")")));
        StringBuilder msg = new StringBuilder();
        if (checksumFailed) {
            if (!reason.isEmpty()) msg.append(reason).append("\n");
            if (!expectedSha.isEmpty()) {
                msg.append("Expected: ").append(expectedSha.substring(0, Math.min(12, expectedSha.length()))).append("…\n");
            }
            if (!actualSha.isEmpty()) {
                msg.append("Actual: ").append(actualSha.substring(0, Math.min(12, actualSha.length()))).append("…\n");
            }
            msg.append("File: ").append(apk.getName());
        } else {
            msg.append(apk.getName());
        }

        pendingUpdateDialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg.toString())
                .setCancelable(false)
                .setPositiveButton(checksumFailed ? "Install Anyway" : "Install", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        PluginPrefs.clearPendingUpdateSync(PluginHomeActivity.this);
                        downloadedApkFile = apk;
                        installDownloadedApk();
                    }
                })
                .setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            if (apk.exists()) {
                                //noinspection ResultOfMethodCallIgnored
                                apk.delete();
                            }
                        } catch (Throwable ignored) {
                        }
                        PluginPrefs.clearPendingUpdateSync(PluginHomeActivity.this);
                        downloadedApkFile = null;
                        updateInstallButtonState();
                        setRecoveryStatus("Update cancelled");
                    }
                })
                .show();
    }

    private void uninstallRnaTv() {
        try {
            Intent del = new Intent(Intent.ACTION_DELETE);
            del.setData(Uri.parse("package:" + RnaRecoveryUpdater.RNA_TV_PACKAGE));
            del.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!safeStartActivity(del)) {
                Toast.makeText(this, "Uninstall unavailable.", Toast.LENGTH_SHORT).show();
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
            setRecoveryStatus("No downloaded APK yet");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                if (!getPackageManager().canRequestPackageInstalls()) {
                    Intent allow = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                    allow.setData(Uri.parse("package:" + getPackageName()));
                    safeStartActivity(allow);
                    setRecoveryStatus("Allow Install Unknown Apps first");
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
                setRecoveryStatus("No package installer available");
            }
        } catch (Throwable t) {
            setRecoveryStatus("Install failed: " + t.getMessage());
        }
    }

    private void updateInstallButtonState() {
        if (btnInstallDownloaded == null) return;
        boolean ready = downloadedApkFile != null && downloadedApkFile.exists();
        btnInstallDownloaded.setEnabled(ready);
        btnInstallDownloaded.setAlpha(ready ? 1.0f : 0.45f);
        if (ready) {
            String ver = PluginPrefs.getDownloadedApkVersion(this);
            btnInstallDownloaded.setText(ver.isEmpty() ? getString(R.string.btn_reinstall_rna) : ("Install v" + ver));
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
                        entryByPackage.clear();
                        for (AppEntry e : result) {
                            entryByPackage.put(e.packageName, e);
                        }
                        // Seed default favorites on first launch if none saved
                        List<String> existingFavs = PluginPrefs.getFavoritePackages(PluginHomeActivity.this);
                        if (existingFavs.isEmpty() && !result.isEmpty()) {
                            List<String> defaults = new ArrayList<>();
                            for (int i = 0; i < Math.min(5, result.size()); i++) {
                                String p = result.get(i).packageName;
                                if (!RnaRecoveryUpdater.RNA_TV_PACKAGE.equals(p)) {
                                    defaults.add(p);
                                }
                            }
                            if (!defaults.isEmpty()) {
                                PluginPrefs.saveFavoritePackages(PluginHomeActivity.this, defaults);
                            }
                        }
                        rebuildFavoritesDock();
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
