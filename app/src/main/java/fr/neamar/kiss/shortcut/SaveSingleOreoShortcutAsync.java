package fr.neamar.kiss.shortcut;

import static fr.neamar.kiss.dataprovider.ProviderName.SHORTCUTS;

import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.AsyncTask;
import android.os.Build;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import java.lang.ref.WeakReference;

import fr.neamar.kiss.DataHandler;
import fr.neamar.kiss.KissApplication;
import fr.neamar.kiss.R;
import fr.neamar.kiss.loader.PackageNameFilter;
import fr.neamar.kiss.utils.Log;

@RequiresApi(Build.VERSION_CODES.O)
public class SaveSingleOreoShortcutAsync extends AsyncTask<Void, Integer, ShortcutInfo> {

    private static final String TAG = SaveSingleOreoShortcutAsync.class.getSimpleName();
    private final WeakReference<Context> context;
    private final Intent intent;

    public SaveSingleOreoShortcutAsync(@NonNull Context context, @NonNull Intent intent) {
        this.context = new WeakReference<>(context);
        this.intent = intent;
    }

    @Override
    protected ShortcutInfo doInBackground(Void... voids) {
        final LauncherApps.PinItemRequest pinItemRequest = intent.getParcelableExtra(LauncherApps.EXTRA_PIN_ITEM_REQUEST);
        // MainActivity is exported: some apps send CONFIRM_PIN_SHORTCUT without a pin request
        final ShortcutInfo shortcutInfo = pinItemRequest == null ? null : pinItemRequest.getShortcutInfo();

        if (shortcutInfo == null) {
            cancel(true);
            return null;
        }

        if (!pinItemRequest.isValid()) {
            return null;
        }
        if (!pinItemRequest.accept()) {
            return null;
        }

        Context context = this.context.get();
        if (context == null) {
            cancel(true);
            return null;
        }

        final DataHandler dataHandler = KissApplication.getApplication(context).getDataHandler();

        // Add shortcut to the DataHandler
        if (!dataHandler.updateShortcut(shortcutInfo)) {
            return null;
        }
        return shortcutInfo;
    }

    @Override
    protected void onProgressUpdate(Integer... progress) {
        if (progress[0] == -1) {
            Context context = this.context.get();
            if (context != null) {
                Toast.makeText(context, R.string.cant_pin_shortcut, Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onPostExecute(ShortcutInfo shortcutInfo) {
        if (shortcutInfo != null) {
            Log.i(TAG, "Shortcut added to KISS");

            Context context = this.context.get();
            if (context != null) {
                KissApplication.getApplication(context).getDataHandler().reload(new PackageNameFilter(shortcutInfo.getPackage()), SHORTCUTS);
            }
        }
    }

}
