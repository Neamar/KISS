package fr.neamar.kiss;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Lets an icon pack offer a one-tap "Apply" button. The intent isn't tied to KISS: icon packs find
 * every launcher that supports it with {@link android.content.pm.PackageManager#queryIntentActivities}:
 * <pre>
 * new Intent("iconpack.intent.action.APPLY_ICON_PACK").putExtra("packageName", "com.example.iconpack")
 * </pre>
 * Any app can send it, so nothing changes without the user's confirmation, and only an icon pack
 * that KISS already lists in its settings can be applied.
 */
public class ApplyIconPackActivity extends AppCompatActivity {

    public static final String EXTRA_PACKAGE_NAME = "packageName";

    @Nullable
    private AlertDialog dialog;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String packageName = getIntent().getStringExtra(EXTRA_PACKAGE_NAME);
        String name = packageName == null ? null
                : KissApplication.getApplication(this).getIconsHandler().getIconsPacks().get(packageName);
        if (name == null) {
            // Not an installed icon pack: nothing to apply.
            finish();
            return;
        }
        dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.apply_icon_pack_title)
                .setMessage(getString(R.string.apply_icon_pack_message, name))
                .setPositiveButton(R.string.apply_icon_pack_confirm, (d, which) -> apply(packageName))
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener(d -> finish())
                .show();
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) {
            // On rotation the dialog is shown again by the new instance: don't finish it.
            dialog.setOnDismissListener(null);
            dialog.dismiss();
        }
        super.onDestroy();
    }

    private void apply(String packageName) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        prefs.edit().putString("icons-pack", packageName).apply();
        // Same as a change from the settings screen.
        KissApplication.getApplication(this).getIconsHandler().onPrefChanged(prefs, "icons-pack");
        Toast.makeText(this, R.string.apply_icon_pack_done, Toast.LENGTH_SHORT).show();
    }
}
