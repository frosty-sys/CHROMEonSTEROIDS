package com.frostysys.rnaplugin;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Pure-Java 3-step first-time setup wizard explaining RNA Plugin's failsafe purpose
 * and offering direct buttons for optional recovery permissions.
 */
public class SetupWizardActivity extends Activity {

    private int currentStep = 1;
    private TextView txtStepBadge;
    private LinearLayout step1;
    private LinearLayout step2;
    private LinearLayout step3;
    private Button btnBack;
    private Button btnNext;
    private TextView txtInstallStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_setup_wizard);
            txtStepBadge = findViewById(R.id.txt_wizard_step_badge);
            step1 = findViewById(R.id.wizard_step_1);
            step2 = findViewById(R.id.wizard_step_2);
            step3 = findViewById(R.id.wizard_step_3);
            btnBack = findViewById(R.id.btn_wizard_back);
            btnNext = findViewById(R.id.btn_wizard_next);
            txtInstallStatus = findViewById(R.id.txt_perm_install_status);

            Button btnInstallUnknown = findViewById(R.id.btn_perm_install_unknown);
            Button btnA11y = findViewById(R.id.btn_perm_accessibility);
            Button btnOpenAdb = findViewById(R.id.btn_wizard_open_adb);
            Button btnHomeSettings = findViewById(R.id.btn_wizard_home_settings);

            btnInstallUnknown.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openUnknownAppSourcesSettings();
                }
            });

            btnA11y.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                            "Accessibility settings unavailable on this TV.");
                }
            });

            btnOpenAdb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    safeStart(new Intent(SetupWizardActivity.this, AdbRecoveryActivity.class),
                            "Could not open ADB recovery tools.");
                }
            });

            btnHomeSettings.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!tryStart(new Intent(Settings.ACTION_HOME_SETTINGS))) {
                        safeStart(new Intent(Settings.ACTION_SETTINGS), "Settings unavailable.");
                    }
                }
            });

            btnBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (currentStep > 1) {
                        currentStep--;
                        renderStep();
                    }
                }
            });

            btnNext.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (currentStep < 3) {
                        currentStep++;
                        renderStep();
                    } else {
                        PluginPrefs.setSetupComplete(SetupWizardActivity.this, true);
                        Intent home = new Intent(SetupWizardActivity.this, PluginHomeActivity.class);
                        home.putExtra(PluginHomeActivity.EXTRA_STAY_IN_FALLBACK, true);
                        safeStart(home, "Could not return to Plugin Home.");
                        finish();
                    }
                }
            });

            renderStep();
        } catch (Throwable t) {
            Toast.makeText(this, "Setup error: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshInstallStatus();
    }

    private void renderStep() {
        txtStepBadge.setText("STEP " + currentStep + " OF 3");
        step1.setVisibility(currentStep == 1 ? View.VISIBLE : View.GONE);
        step2.setVisibility(currentStep == 2 ? View.VISIBLE : View.GONE);
        step3.setVisibility(currentStep == 3 ? View.VISIBLE : View.GONE);
        btnBack.setVisibility(currentStep > 1 ? View.VISIBLE : View.GONE);
        btnNext.setText(currentStep == 3 ? "Finish Setup" : "Next");
        if (currentStep == 2) {
            refreshInstallStatus();
        }
        btnNext.requestFocus();
    }

    private void refreshInstallStatus() {
        if (txtInstallStatus == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                boolean allowed = getPackageManager().canRequestPackageInstalls();
                txtInstallStatus.setText("Install Unknown Apps: " + (allowed ? "Allowed" : "Not Allowed"));
            } catch (Throwable t) {
                txtInstallStatus.setText("Install Unknown Apps: Unknown");
            }
        } else {
            txtInstallStatus.setText("Install Unknown Apps: System-managed (Android 7 or older)");
        }
    }

    private void openUnknownAppSourcesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
            intent.setData(Uri.parse("package:" + getPackageName()));
            if (!tryStart(intent)) {
                safeStart(new Intent(Settings.ACTION_SECURITY_SETTINGS), "Install settings unavailable.");
            }
        } else {
            safeStart(new Intent(Settings.ACTION_SECURITY_SETTINGS), "Security settings unavailable.");
        }
    }

    private boolean tryStart(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void safeStart(Intent intent, String fallbackMsg) {
        if (!tryStart(intent)) {
            Toast.makeText(this, fallbackMsg, Toast.LENGTH_SHORT).show();
        }
    }
}
