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
    private static AAHeadUnitAutoStarter instance = null;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        Log.i(TAG, "Accessibility service connected");
    }

    public static void requestAutoStart(Context context) {
        isAutoStartRequested = true;
        requestTimestamp = System.currentTimeMillis();

        // 접근성 서비스 인스턴스가 살아있으면 해당 컨텍스트(BAL 예외 적용)를 우선 사용
        Context launcherCtx = (instance != null) ? instance : context;

        Intent[] intents = new Intent[] {
            new Intent("com.google.android.apps.auto.components.settings.ACTION_SETTINGS")
                .setPackage("com.google.android.projection.gearhead"),
            new Intent("android.settings.ANDROID_AUTO_SETTINGS"),
            new Intent().setComponent(new ComponentName(
                "com.google.android.projection.gearhead",
                "com.google.android.gearhead.companion.settings.DefaultSettingsActivity"
            )),
            new Intent().setComponent(new ComponentName(
                "com.google.android.projection.gearhead",
                "com.google.android.apps.auto.components.settings.SettingsActivity"
            )),
            launcherCtx.getPackageManager().getLaunchIntentForPackage("com.google.android.projection.gearhead")
        };

        for (Intent intent : intents) {
            if (intent == null) continue;
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            try {
                launcherCtx.startActivity(intent);
                Log.i(TAG, "Launched AA settings with: " + intent);
                return;
            } catch (Exception e) {
                Log.w(TAG, "Failed intent: " + intent + " -> " + e.getMessage());
            }
        }
        Log.e(TAG, "All attempts to open Android Auto settings failed");
    }

    public static boolean isAccessibilityEnabled(Context context) {
        if (instance != null) return true;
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

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }
}
