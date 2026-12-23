package com.frostysys.rnaplugin;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pure-Java emergency ADB recovery console for re-enabling stock launchers,
 * clearing RNA TV data, listing home handlers, or running shell commands.
 */
public class AdbRecoveryActivity extends Activity {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private AdbClient adbClient;

    private TextView txtState;
    private TextView txtLog;
    private ScrollView scrollLog;
    private EditText edtHost;
    private EditText edtPort;
    private EditText edtCmd;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_adb_recovery);
            adbClient = new AdbClient(this);

            txtState = findViewById(R.id.txt_adb_state);
            txtLog = findViewById(R.id.txt_adb_log);
            scrollLog = findViewById(R.id.scroll_adb_log);
            edtHost = findViewById(R.id.edt_adb_host);
            edtPort = findViewById(R.id.edt_adb_port);
            edtCmd = findViewById(R.id.edt_adb_cmd);

            edtHost.setText(PluginPrefs.getAdbHost(this));
            edtPort.setText(String.valueOf(PluginPrefs.getAdbPort(this)));

            Button btnClose = findViewById(R.id.btn_adb_close);
            Button btnConnect = findViewById(R.id.btn_adb_connect);
            Button btnDisconnect = findViewById(R.id.btn_adb_disconnect);
            Button btnRun = findViewById(R.id.btn_adb_run);
            Button btnReenable = findViewById(R.id.btn_preset_reenable_stock);
            Button btnClearRna = findViewById(R.id.btn_preset_clear_rna);
            Button btnListHome = findViewById(R.id.btn_preset_list_home);
            Button btnReboot = findViewById(R.id.btn_preset_reboot);

            btnClose.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });

            btnConnect.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    doConnect();
                }
            });

            btnDisconnect.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    executor.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                adbClient.disconnect();
                            } catch (Throwable ignored) {
                            }
                            postState("Disconnected");
                            appendLog("Disconnected.\n");
                        }
                    });
                }
            });

            btnRun.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String cmd = edtCmd.getText().toString().trim();
                    if (!cmd.isEmpty()) {
                        runShell(cmd);
                    }
                }
            });

            btnReenable.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runShell("for p in com.google.android.apps.tv.launcherx com.google.android.tvlauncher com.google.android.leanbacklauncher com.mitv.tvhome com.amazon.tv.launcher; do pm enable --user 0 $p 2>/dev/null; done; echo DONE");
                }
            });

            btnClearRna.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runShell("pm clear " + RnaRecoveryUpdater.RNA_TV_PACKAGE);
                }
            });

            btnListHome.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runShell("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME");
                }
            });

            btnReboot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runShell("reboot");
                }
            });

            btnConnect.requestFocus();
        } catch (Throwable t) {
            appendLog("Init error: " + t.getMessage() + "\n");
        }
    }

    private void doConnect() {
        final String host = edtHost.getText().toString().trim().isEmpty()
                ? "127.0.0.1"
                : edtHost.getText().toString().trim();
        int parsedPort = 5555;
        try {
            parsedPort = Integer.parseInt(edtPort.getText().toString().trim());
        } catch (Throwable ignored) {
        }
        final int port = (parsedPort > 0 && parsedPort <= 65535) ? parsedPort : 5555;
        PluginPrefs.saveAdbEndpoint(this, host, port);
        postState("Connecting...");

        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    adbClient.connect(host, port, new AdbClient.StatusCallback() {
                        @Override
                        public void onStatus(String message) {
                            appendLog(message + "\n");
                        }
                    });
                    postState("Connected");
                } catch (Throwable t) {
                    postState("Error");
                    appendLog("Connect failed: " + t.getMessage() + "\n");
                }
            }
        });
    }

    private void runShell(final String command) {
        appendLog("$ " + command + "\n");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!adbClient.isConnected()) {
                        appendLog("Not connected. Click Connect first.\n");
                        return;
                    }
                    String output = adbClient.execShell(command);
                    if (output == null || output.trim().isEmpty()) {
                        appendLog("(no output)\n");
                    } else {
                        appendLog(output + (output.endsWith("\n") ? "" : "\n"));
                    }
                } catch (Throwable t) {
                    appendLog("Command error: " + t.getMessage() + "\n");
                }
            }
        });
    }

    private void postState(final String state) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (txtState != null) {
                    txtState.setText(state);
                }
            }
        });
    }

    private void appendLog(final String text) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (txtLog != null) {
                    txtLog.append(text);
                }
                if (scrollLog != null) {
                    scrollLog.post(new Runnable() {
                        @Override
                        public void run() {
                            scrollLog.fullScroll(View.FOCUS_DOWN);
                        }
                    });
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (adbClient != null) adbClient.disconnect();
        } catch (Throwable ignored) {
        }
        executor.shutdownNow();
    }
}
