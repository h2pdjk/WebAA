package it.cpeb.teslaa.services;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

public class AAHeadUnitAutoStarter extends AccessibilityService {

    private static final String TAG = "AAHeadUnitAutoStarter";
    public static volatile boolean isAutoStartRequested = false;
    private static long requestTimestamp = 0L;
    private boolean menuClicked = false;

    public static void requestAutoStart(Context context) {
        isAutoStartRequested = true;
        requestTimestamp = System.currentTimeMillis();

        Intent intent = new Intent();
        intent.setComponent(new ComponentName(
                "com.google.android.projection.gearhead",
                "com.google.android.gearhead.companion.settings.DefaultSettingsActivity"
        ));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            try {
                Intent fallback = new Intent("com.google.android.apps.auto.components.settings.ACTION_SETTINGS");
                fallback.setPackage("com.google.android.projection.gearhead");
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(fallback);
            } catch (Exception ex) {
                Log.e(TAG, "Failed to open Android Auto settings", ex);
            }
        }
    }

    public static boolean isAccessibilityEnabled(Context context) {
        String expected = new ComponentName(context, AAHeadUnitAutoStarter.class).flattenToString();
        String enabledServices = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        );
        if (TextUtils.isEmpty(enabledServices)) return false;
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabledServices);
        while (splitter.hasNext()) {
            if (expected.equalsIgnoreCase(splitter.next())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!isAutoStartRequested) return;

        if (System.currentTimeMillis() - requestTimestamp > 15000) {
            resetState();
            return;
        }

        CharSequence pkg = event.getPackageName();
        if (pkg == null || !"com.google.android.projection.gearhead".equals(pkg.toString())) {
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        try {
            if (clickNodeByText(root, "헤드 유닛 서버 시작") || clickNodeByText(root, "Start head unit server")) {
                resetState();
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    performGlobalAction(GLOBAL_ACTION_BACK);
                }, 400);
                return;
            }

            if (hasNodeByText(root, "헤드 유닛 서버 중지") || hasNodeByText(root, "Stop head unit server")) {
                resetState();
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    performGlobalAction(GLOBAL_ACTION_BACK);
                    new Handler(Looper.getMainLooper()).postDelayed(() -> performGlobalAction(GLOBAL_ACTION_BACK), 250);
                }, 300);
                return;
            }

            if (!menuClicked) {
                if (clickMoreOptions(root)) {
                    menuClicked = true;
                }
            }
        } finally {
            root.recycle();
        }
    }

    private void resetState() {
        isAutoStartRequested = false;
        menuClicked = false;
    }

    private boolean clickMoreOptions(AccessibilityNodeInfo root) {
        String[] descriptions = {"옵션 더보기", "More options", "추가 옵션"};
        for (String desc : descriptions) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(desc);
            if (nodes != null) {
                for (AccessibilityNodeInfo node : nodes) {
                    if (performClickRecursive(node)) return true;
                }
            }
        }
        return findAndClickOverflowByContentDesc(root);
    }

    private boolean findAndClickOverflowByContentDesc(AccessibilityNodeInfo node) {
        if (node == null) return false;
        CharSequence desc = node.getContentDescription();
        if (desc != null) {
            String d = desc.toString();
            if (d.contains("옵션") || d.contains("More options") || d.contains("메뉴")) {
                if (performClickRecursive(node)) return true;
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            if (findAndClickOverflowByContentDesc(node.getChild(i))) return true;
        }
        return false;
    }

    private boolean hasNodeByText(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(text);
        return list != null && !list.isEmpty();
    }

    private boolean clickNodeByText(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(text);
        if (list == null) return false;
        for (AccessibilityNodeInfo node : list) {
            if (performClickRecursive(node)) return true;
        }
        return false;
    }

    private boolean performClickRecursive(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo curr = node;
        while (curr != null) {
            if (curr.isClickable()) {
                return curr.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
            curr = curr.getParent();
        }
        return false;
    }

    @Override
    public void onInterrupt() {
        resetState();
    }
}
