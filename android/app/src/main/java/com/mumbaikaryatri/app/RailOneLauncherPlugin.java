package com.mumbaikaryatri.app;

import android.content.Intent;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

// Module 5: launches the real RailONE app directly if it is already
// installed, instead of always falling through to the Play Store link.
// Android has no generic "launch another app by package name" web API, so
// this one method needs real native code - there is no way to do it from
// pure JS/Capacitor-core. The <queries> entry for org.cris.aikyam in
// AndroidManifest.xml is required for getLaunchIntentForPackage() to see
// the app at all on Android 11+ (API 30+); without it this always
// resolves to null even when RailONE is installed.
@CapacitorPlugin(name = "RailOneLauncher")
public class RailOneLauncherPlugin extends Plugin {

    private static final String RAILONE_PACKAGE = "org.cris.aikyam";

    @PluginMethod
    public void launch(PluginCall call) {
        Intent intent = getContext().getPackageManager().getLaunchIntentForPackage(RAILONE_PACKAGE);
        JSObject ret = new JSObject();
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            ret.put("launched", true);
        } else {
            ret.put("launched", false);
        }
        call.resolve(ret);
    }
}
