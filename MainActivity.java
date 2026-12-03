package com.sharp.adbhelper;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import java.net.NetworkInterface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * TV ADB Helper v2.4
 * - Android 4.4+ (API 19+)
 * - ListView based navigation: D-pad UP/DOWN moves one item at a time (no page jumping)
 * - Scans and prioritizes SETTING / SET / SYS system activities
 * - Brand neutral: works on Sharp / Hisense / TCL / Sony / Xiaomi / generic Android TV
 * - Fixed signing key -> supports in-place upgrade / overwrite install
 * - Built-in uninstall option (system uninstall confirmation dialog)
 */
public class MainActivity extends Activity {

    private static final int BG_NORMAL = Color.rgb(58, 90, 138);
    private static final int BG_FOCUS = Color.rgb(255, 145, 0);
    private static final int TEXT_NORMAL = Color.rgb(225, 232, 240);
    private static final int TEXT_FOCUS = Color.WHITE;
    private static final int BG_INFO = Color.rgb(28, 72, 140);

    private static final String GUIDE =
            "【使用步骤】\n"
            + "1. 选【★ 打开系统设置】，进入安卓原生设置。\n"
            + "2. 翻到最底部，找【开发者选项】并进入。\n"
            + "3. 打开【USB调试 / ADB调试】开关。\n"
            + "4. 返回本工具，选【刷新状态】确认已开启。\n"
            + "\n"
            + "【没有“开发者选项”？】\n"
            + "进入【关于本机/本机信息】，找到“版本号/软件版本”，"
            + "用遥控器连续按 OK 7 次即可开启。\n"
            + "\n"
            + "【备用】\n"
            + "选【逐个尝试系统设置页】，列表按 SETTING/SET/SYS 优先排序，"
            + "用上下键逐条移动，OK 逐个尝试。\n"
            + "\n"
            + "【遥控器】上下键逐条移动，OK 确认，返回键退出。\n"
            + "【卸载】选最下面【卸载本工具】，在弹出确认框里点确定即可。\n"
            + "本工具免费开源，仅供自有电视开启调试使用。";

    // Row types for the ListView
    private static final int T_STATUS = 0;   // non-clickable info panel
    private static final int T_ACTION = 1;   // clickable action
    private static final int T_HEADER = 2;   // section label (non-clickable)
    private static final int T_RESULT = 3;   // clickable scan result

    private static class Row {
        int type;
        String text;
        int action;                 // for T_ACTION
        String pkg;
        String cls;                 // for T_RESULT
        boolean clickable;
        Row(int type, String text, boolean clickable) {
            this.type = type; this.text = text; this.clickable = clickable;
        }
    }

    private static final int ACT_SETTINGS = 0;
    private static final int ACT_SCAN = 1;
    private static final int ACT_FACTORY = 2;
    private static final int ACT_REFRESH = 3;
    private static final int ACT_GUIDE = 4;
    private static final int ACT_UNINSTALL = 5;

    private final List<Row> rows = new ArrayList<Row>();
    private RowAdapter adapter;
    private ListView listView;
    private boolean guideExpanded = true;
    private int scanCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        buildRows();

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setCacheColorHint(Color.TRANSPARENT);
        listView.setBackgroundColor(Color.rgb(18, 24, 38));
        // Critical: let each row receive focus so D-pad moves one item at a time
        // and our orange highlight (OnFocusChangeListener) actually fires.
        listView.setItemsCanFocus(true);
        adapter = new RowAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View v, int pos, long id) {
                Row r = rows.get(pos);
                if (!r.clickable) return;
                if (r.type == T_ACTION) onAction(r.action);
                else if (r.type == T_RESULT) launch(r.pkg, r.cls);
            }
        });
        setContentView(listView);
    }

    private void buildRows() {
        rows.clear();
        rows.add(new Row(T_STATUS, buildStatus(), false));
        rows.add(action("★ 1. 打开系统设置（进去找开发者选项 / USB调试）", ACT_SETTINGS));
        rows.add(action("2. 逐个尝试系统设置页（SETTING/SET/SYS 优先）", ACT_SCAN));
        rows.add(action("3. 打开工厂菜单 Factory Menu", ACT_FACTORY));
        rows.add(action("4. 刷新 USB 调试状态", ACT_REFRESH));
        rows.add(action("5. 显示 / 隐藏操作说明", ACT_GUIDE));
        rows.add(action("6. 卸载本工具（打开应用详情页）", ACT_UNINSTALL));
        if (guideExpanded) {
            rows.add(new Row(T_HEADER, "── 操作说明 ──", false));
            rows.add(new Row(T_STATUS, GUIDE, false));
        }
        rows.add(new Row(T_HEADER,
                scanCount > 0
                        ? "── 候选设置页（" + scanCount + " 个，设置主页已排最前）──"
                        : "── 候选设置页（点上面第 2 项扫描）──",
                false));
    }

    private Row action(String text, int a) {
        Row r = new Row(T_ACTION, text, true);
        r.action = a;
        return r;
    }

    private void refreshAll() {
        // preserve scroll position
        int top = listView.getFirstVisiblePosition();
        View v = listView.getChildAt(0);
        int off = (v == null) ? 0 : v.getTop();
        buildRows();
        adapter.notifyDataSetChanged();
        listView.setSelectionFromTop(top, off);
    }

    private class RowAdapter extends BaseAdapter {
        public int getCount() { return rows.size(); }
        public Object getItem(int p) { return rows.get(p); }
        public long getItemId(int p) { return p; }

        public View getView(final int pos, View convertView, ViewGroup parent) {
            Row r = rows.get(pos);
            TextView tv = (convertView instanceof TextView) ? (TextView) convertView : new TextView(MainActivity.this);
            tv.setText(r.text);
            tv.setTextColor(r.type == T_STATUS ? Color.rgb(30, 30, 30) : TEXT_NORMAL);
            tv.setPadding(20, 16, 20, 16);

            if (r.type == T_STATUS) {
                tv.setBackgroundColor(Color.rgb(226, 236, 248));
                tv.setTextSize(15);
                tv.setFocusable(false);
                return tv;
            }
            if (r.type == T_HEADER) {
                tv.setBackgroundColor(Color.rgb(18, 24, 38));
                tv.setTextColor(Color.rgb(255, 210, 60));
                tv.setTextSize(17);
                tv.setFocusable(false);
                return tv;
            }

            // clickable rows (T_ACTION / T_RESULT): D-pad navigates one by one
            tv.setFocusable(true);
            tv.setClickable(true);
            tv.setBackgroundColor(BG_NORMAL);
            tv.setTextColor(TEXT_NORMAL);
            tv.setTextSize(r.type == T_ACTION ? 18 : 16);
            final TextView target = tv;
            final Row row = r;
            // IMPORTANT: with setItemsCanFocus(true) the child view consumes the
            // click, so ListView.onItemClick never fires. Attach the listener to
            // the child directly — this makes both D-pad OK and touch work.
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (row.type == T_ACTION) onAction(row.action);
                    else if (row.type == T_RESULT) launch(row.pkg, row.cls);
                }
            });
            tv.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                public void onFocusChange(View v, boolean hasFocus) {
                    if (hasFocus) {
                        target.setBackgroundColor(BG_FOCUS);
                        target.setTextColor(TEXT_FOCUS);
                    } else {
                        target.setBackgroundColor(BG_NORMAL);
                        target.setTextColor(TEXT_NORMAL);
                    }
                }
            });
            return tv;
        }
    }

    private void onAction(int a) {
        switch (a) {
            case ACT_SETTINGS: openSystemSettings(); break;
            case ACT_SCAN: scanDevPages(); break;
            case ACT_FACTORY: openFactoryMenu(); break;
            case ACT_REFRESH:
                // update the status row (first row)
                rows.get(0).text = buildStatus();
                adapter.notifyDataSetChanged();
                toast("状态已刷新");
                break;
            case ACT_GUIDE:
                guideExpanded = !guideExpanded;
                refreshAll();
                break;
            case ACT_UNINSTALL:
                uninstallSelf();
                break;
        }
    }

    /**
     * Open this app's details page in system Settings where the user can tap Uninstall.
     * ACTION_UNINSTALL_PACKAGE is silently ignored by many TV firmwares for third-party
     * callers, so we go straight to the reliable app-details screen.
     */
    private void uninstallSelf() {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(android.net.Uri.parse("package:" + getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            toast("已打开应用详情，请按卸载");
        } catch (Throwable e) {
            // last resort: general application settings
            try {
                Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                toast("请在应用管理里找到本工具卸载");
            } catch (Throwable e2) {
                toast("无法启动卸载，请用系统设置里的应用管理卸载");
            }
        }
    }

    private String buildStatus() {
        StringBuilder s = new StringBuilder();
        s.append("品牌：").append(Build.MANUFACTURER).append("\n");
        s.append("型号：").append(Build.MODEL).append("\n");
        s.append("系统：Android ").append(Build.VERSION.RELEASE)
         .append("（API ").append(Build.VERSION.SDK_INT).append("）\n");
        int adb = 0;
        try {
            adb = Settings.Secure.getInt(getContentResolver(), "adb_enabled", 0);
        } catch (Throwable ignored) {
        }
        s.append("USB调试：").append(adb == 1 ? "已开启" : "未开启").append("\n");
        String addr = ip();
        s.append("网络地址：").append(addr);
        if ("未连接".equals(addr)) s.append("（开 USB 调试不需要联网）");
        return s.toString();
    }

    private String ip() {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                Enumeration<InetAddress> es = ni.getInetAddresses();
                while (es.hasMoreElements()) {
                    InetAddress a = es.nextElement();
                    String h = a.getHostAddress();
                    if (!a.isLoopbackAddress() && h.indexOf(':') < 0) return h;
                }
            }
        } catch (Throwable ignored) {
        }
        return "未连接";
    }

    /** Open Android system Settings (verified on LCD-60SU475A: SETTINGS / com.android.settings). */
    private void openSystemSettings() {
        String[][] comps = {
                // Xiaomi TV (verified: MainActivity in com.xiaomi.mitv.settings)
                {"com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.entry.MainActivity"},
                {"com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.MainActivity"},
                // Sharp / stock Android (verified: Settings in com.android.settings)
                {"com.android.settings", "com.android.settings.Settings"},
                {"com.android.settings", "com.android.settings.SettingsActivity"},
                {"com.android.settings", "com.android.settings.Settings$SettingsActivity"}
        };
        for (String[] c : comps) {
            if (launchIfExists(c[0], c[1])) {
                toast("已打开系统设置，翻到最底部找开发者选项");
                return;
            }
        }
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            toast("已打开系统设置，翻到最底部找开发者选项");
            return;
        } catch (Throwable ignored) {
        }
        toast("无法打开系统设置，请用第 2 项逐个尝试");
    }

    /** Scan activities, prioritizing SETTING / SET / SYS. */
    private void scanDevPages() {
        final List<String> pkgs = new ArrayList<String>();
        final List<String> clss = new ArrayList<String>();
        List<Integer> scores = new ArrayList<Integer>();

        PackageManager pm = getPackageManager();
        for (PackageInfo pi : pm.getInstalledPackages(PackageManager.GET_ACTIVITIES)) {
            ActivityInfo[] acts = pi.activities;
            if (acts == null) continue;
            for (ActivityInfo ai : acts) {
                String cls = ai.name;
                if (cls == null) continue;
                if (cls.startsWith(".")) cls = pi.packageName + cls;
                String lower = cls.toLowerCase(Locale.US);
                int score = scoreOf(lower, pi.packageName.toLowerCase(Locale.US));
                if (score > 0) {
                    pkgs.add(pi.packageName);
                    clss.add(cls);
                    scores.add(score);
                }
            }
        }

        // sort by score desc (simple insertion sort, small lists)
        for (int a = 0; a < scores.size(); a++) {
            for (int b = a + 1; b < scores.size(); b++) {
                if (scores.get(b) > scores.get(a)) {
                    int si = scores.get(a); scores.set(a, scores.get(b)); scores.set(b, si);
                    String sp = pkgs.get(a); pkgs.set(a, pkgs.get(b)); pkgs.set(b, sp);
                    String sc = clss.get(a); clss.set(a, clss.get(b)); clss.set(b, sc);
                }
            }
        }

        // append results after the fixed rows
        buildRows();
        for (int i = 0; i < clss.size(); i++) {
            final String p = pkgs.get(i);
            final String c = clss.get(i);
            String name = simpleName(c);
            String shortPkg = p.startsWith("com.android.") ? "sys" : p;
            Row r = new Row(T_RESULT, (i + 1) + ". " + name + "  [" + shortPkg + "]", true);
            r.pkg = p;
            r.cls = c;
            rows.add(r);
        }
        scanCount = clss.size();
        // refresh header text
        rows.get(rows.size() - 1 - scanCount).text =
                "── 候选设置页（" + scanCount + " 个，上下键逐条移动，OK 尝试）──";
        adapter.notifyDataSetChanged();
        toast("扫描完成：" + scanCount + " 个，设置主页已排最前");
    }

    /**
     * Higher score = more likely to be the real system Settings HOME page.
     * Strategy: a MAIN activity inside a settings package is the real menu;
     * sub-pages (Upgrade/Dialog/Debug/Bluetooth/Wifi/About...) are demoted.
     */
    private int scoreOf(String lower, String pkgLower) {
        String simple = lower.substring(lower.lastIndexOf('.') + 1);
        boolean settingsPkg = pkgLower.contains("settings") || pkgLower.endsWith(".setting");

        // Strongest signal: the main/home activity of a settings package.
        // Verified: com.xiaomi.mitv.settings.entry.MainActivity and
        //           com.android.settings.Settings
        boolean mainEntry = simple.equals("mainactivity")
                || simple.equals("settings")
                || simple.equals("settingsactivity")
                || simple.equals("main");
        if (settingsPkg && mainEntry) {
            return 10000; // always top
        }

        int s = 0;
        if (lower.contains("settings")) s += 300;
        else if (lower.contains("setting")) s += 200;
        if (lower.contains("sys")) s += 120;
        if (lower.contains("set")) s += 60;
        if (lower.contains("development")) s += 90;
        if (lower.contains("adb")) s += 85;
        if (lower.contains("debug")) s += 40;

        // Demote obvious sub-pages that are NOT the settings home menu.
        String[] sub = {"upgrade", "dialog", "debug", "log", "test", "bluetooth",
                "wifi", "about", "display", "sound", "security", "pairing",
                "brightness", "input", "remote", "voice", "networkinfo",
                "sdinfo", "diskinfo", "contact", "law"};
        for (String k : sub) {
            if (lower.contains(k)) { s -= 200; break; }
        }
        // Demote deep sub-packages (e.g. .entry. vs .bluetooth. vs .about.)
        // but keep the class itself if it is a main entry (handled above).
        if (settingsPkg && !mainEntry) s -= 40;

        if (s <= 0) return 0;
        boolean target = lower.contains("set") || lower.contains("sys")
                || lower.contains("adb") || lower.contains("development") || lower.contains("debug");
        return target ? s : 0;
    }

    private void openFactoryMenu() {
        PackageManager pm = getPackageManager();
        String bestPkg = null;
        String bestCls = null;
        int best = -1;
        for (PackageInfo pi : pm.getInstalledPackages(PackageManager.GET_ACTIVITIES)) {
            ActivityInfo[] acts = pi.activities;
            if (acts == null) continue;
            for (ActivityInfo ai : acts) {
                String cls = ai.name;
                if (cls == null) continue;
                if (cls.startsWith(".")) cls = pi.packageName + cls;
                String lower = cls.toLowerCase(Locale.US);
                int rank = -1;
                if (lower.endsWith(".factorymenuactivity")) rank = 100;
                else if (lower.contains("facmenu_activity_root")) rank = 95;
                else if (lower.contains("factorymenu")) rank = 85;
                else if (lower.contains("factory")) rank = 60;
                if (rank > best) {
                    best = rank;
                    bestPkg = pi.packageName;
                    bestCls = cls;
                }
            }
        }
        if (bestPkg != null) {
            launch(bestPkg, bestCls);
            toast("已打开工厂菜单");
        } else {
            toast("没找到工厂菜单组件");
        }
    }

    private String simpleName(String cls) {
        int i = cls.lastIndexOf('.');
        return i < 0 ? cls : cls.substring(i + 1);
    }

    private boolean componentExists(String pkg, String cls) {
        try {
            return getPackageManager().getActivityInfo(new ComponentName(pkg, cls), 0) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean launchIfExists(String pkg, String cls) {
        if (!componentExists(pkg, cls)) return false;
        launch(pkg, cls);
        return true;
    }

    private void launch(String pkg, String cls) {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(pkg, cls));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            toast("已启动：" + simpleName(cls));
        } catch (Throwable e) {
            String m = e.getMessage();
            toast("启动失败" + (m == null ? "" : ":" + m));
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }
}
