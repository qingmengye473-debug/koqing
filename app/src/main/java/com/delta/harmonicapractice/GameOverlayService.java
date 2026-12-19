package com.delta.harmonicapractice;

import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public class GameOverlayService extends Service {
    public static final String ACTION_UPDATE = "com.delta.harmonicapractice.OVERLAY_UPDATE";
    public static final String ACTION_CONTROL = "com.delta.harmonicapractice.OVERLAY_CONTROL";
    public static final String EXTRA_CURRENT = "current";
    public static final String EXTRA_NEXT = "next";
    public static final String EXTRA_PROGRESS = "progress";
    public static final String EXTRA_PAUSED = "paused";

    private WindowManager wm;
    private View panel;
    private WindowManager.LayoutParams params;
    private TextView currentText, nextText, pauseButton, collapsedText;
    private ProgressBar progressBar;
    private boolean collapsed = false;
    private String latestCurrent = "等待练习开始", latestNext = "—";
    private int latestProgress = 0;
    private boolean latestPaused = false;
    private int startX, startY;
    private float touchX, touchY;

    @Override public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (panel == null) createPanel();
        if (intent != null) updateContent(intent);
        return START_NOT_STICKY;
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }

    private GradientDrawable background(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(16));
        d.setStroke(dp(1), 0x88f5b5cf);
        return d;
    }

    private TextView label(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextColor(0xffffeaf1); t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value); b.setTextSize(11); b.setAllCaps(false);
        b.setTextColor(0xffffeaf1);
        b.setBackground(background(0xff493044));
        b.setPadding(dp(4), 0, dp(4), 0);
        return b;
    }

    private void createPanel() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(7), dp(10), dp(8));
        root.setBackground(background(0xee261a32));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("⛩ 白狐 · 游戏辅助", 12);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(34), 1));
        Button collapse = button("收起");
        Button close = button("×");
        header.addView(collapse, new LinearLayout.LayoutParams(dp(54), dp(34)));
        header.addView(close, new LinearLayout.LayoutParams(dp(38), dp(34)));
        root.addView(header);

        currentText = label("当前：等待练习开始", 15);
        root.addView(currentText, new LinearLayout.LayoutParams(-1, dp(32)));
        nextText = label("接下来：—", 11);
        root.addView(nextText, new LinearLayout.LayoutParams(-1, dp(26)));
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(1000);
        root.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(8)));

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        Button back = button("−5 秒"), forward = button("+5 秒");
        pauseButton = label("暂停", 11);
        pauseButton.setGravity(Gravity.CENTER);
        pauseButton.setBackground(background(0xff8a4968));
        controls.addView(back, new LinearLayout.LayoutParams(0, dp(38), 1));
        controls.addView(pauseButton, new LinearLayout.LayoutParams(0, dp(38), 1));
        controls.addView(forward, new LinearLayout.LayoutParams(0, dp(38), 1));
        root.addView(controls);
        currentText.setText("当前：" + latestCurrent);
        nextText.setText("接下来：" + latestNext);
        progressBar.setProgress(latestProgress);
        pauseButton.setText(latestPaused ? "继续" : "暂停");

        collapsedText = label("狐", 18);
        collapsedText.setGravity(Gravity.CENTER);
        collapsedText.setBackground(background(0xee6f3b5a));

        params = new WindowManager.LayoutParams(
            dp(300), WindowManager.LayoutParams.WRAP_CONTENT,
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = dp(12); params.y = dp(90);
        panel = root;
        wm.addView(panel, params);

        View.OnTouchListener drag = (v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                startX = params.x; startY = params.y; touchX = e.getRawX(); touchY = e.getRawY(); return true;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                params.x = startX + (int)(e.getRawX() - touchX);
                params.y = startY + (int)(e.getRawY() - touchY);
                try { wm.updateViewLayout(panel, params); } catch (Exception ignored) {}
                return true;
            }
            return e.getAction() == MotionEvent.ACTION_UP;
        };
        title.setOnTouchListener(drag);
        collapse.setOnClickListener(v -> setCollapsed(true));
        collapsedText.setOnClickListener(v -> setCollapsed(false));
        close.setOnClickListener(v -> stopSelf());
        back.setOnClickListener(v -> sendControl("back"));
        forward.setOnClickListener(v -> sendControl("forward"));
        pauseButton.setOnClickListener(v -> sendControl("pause"));
    }

    private void setCollapsed(boolean value) {
        if (panel == null || collapsed == value) return;
        collapsed = value;
        if (value) {
            collapsedText.setOnTouchListener((v,e) -> {
                if(e.getAction()==MotionEvent.ACTION_DOWN){startX=params.x;startY=params.y;touchX=e.getRawX();touchY=e.getRawY();return true;}
                if(e.getAction()==MotionEvent.ACTION_MOVE){params.x=startX+(int)(e.getRawX()-touchX);params.y=startY+(int)(e.getRawY()-touchY);try{wm.updateViewLayout(panel,params);}catch(Exception ignored){}return true;}
                return false;
            });
            wm.removeView(panel); panel=collapsedText; params.width=dp(48); params.height=dp(48); wm.addView(panel,params);
        } else {
            wm.removeView(panel); createPanel();
        }
    }

    private void updateContent(Intent i) {
        if (i.getStringExtra(EXTRA_CURRENT) != null) latestCurrent = i.getStringExtra(EXTRA_CURRENT);
        if (i.getStringExtra(EXTRA_NEXT) != null) latestNext = i.getStringExtra(EXTRA_NEXT);
        latestProgress = i.getIntExtra(EXTRA_PROGRESS, latestProgress);
        latestPaused = i.getBooleanExtra(EXTRA_PAUSED, latestPaused);
        if (panel == null || collapsed) return;
        if (currentText != null) currentText.setText("当前：" + latestCurrent);
        if (nextText != null) nextText.setText("接下来：" + latestNext);
        if (progressBar != null) progressBar.setProgress(latestProgress);
        if (pauseButton != null) pauseButton.setText(latestPaused ? "继续" : "暂停");
    }

    private void sendControl(String command) {
        Intent i = new Intent(ACTION_CONTROL).setPackage(getPackageName());
        i.putExtra("command", command);
        sendBroadcast(i);
    }

    @Override public void onDestroy() {
        if (panel != null) { try { wm.removeView(panel); } catch (Exception ignored) {} panel = null; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
