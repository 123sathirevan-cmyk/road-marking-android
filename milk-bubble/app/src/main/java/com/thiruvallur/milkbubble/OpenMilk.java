package com.thiruvallur.milkbubble;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import java.util.*;
public class OpenMilk {
    // Try to open the Muse app; fall back to browser.
    public static boolean open(Context c) {
        String[] known = {
            "com.meta.muse", "com.facebook.muse", "ai.muse.app",
            "com.meta.ai", "com.facebook.metaai"
        };
        PackageManager pm = c.getPackageManager();
        for (String p : known) {
            Intent i = pm.getLaunchIntentForPackage(p);
            if (i != null) { launch(c, i); return true; }
        }
        // Search launcher apps whose label contains muse / meta ai
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        for (ResolveInfo r : apps) {
            String label = String.valueOf(r.loadLabel(pm)).toLowerCase(Locale.US);
            String pkg = r.activityInfo.packageName.toLowerCase(Locale.US);
            if (label.equals("muse") || pkg.contains("muse")) {
                Intent i = pm.getLaunchIntentForPackage(r.activityInfo.packageName);
                if (i != null) { launch(c, i); return true; }
            }
        }
        // Fallback: browser
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://muse.ai"));
            launch(c, web); return true;
        } catch (Exception e) { return false; }
    }
    private static void launch(Context c, Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        c.startActivity(i);
    }
}
