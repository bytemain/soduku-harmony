package io.oranix.sudoku;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public final class MainActivity extends Activity implements HomeView.Listener {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayList<Game> history = new ArrayList<>();
    private FrameLayout root;
    private GameStore store;
    private SharedPreferences prefs;
    private Game game;
    private PlayView board;
    private ClockView timer;
    private TextView errors;
    private int tab;
    private boolean english, dark, leftHand, coordinates, active, finished;
    private int paper, ink;
    private long clockStart, baseMillis;
    private String overlay = "";
    private android.app.Dialog dialog;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("paper", MODE_PRIVATE);
        store = new GameStore(this);
        store.setOnError(() -> Toast.makeText(this, t("存档读写失败，请检查可用空间。", "Save unavailable. Check device storage."),
                Toast.LENGTH_LONG).show());
        root = new FrameLayout(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        setContentView(root);
        readPreferences();
        history.addAll(store.load());
        if (state != null) {
            tab = state.getInt("tab");
            for (Game g : history) if (g.startedAt == state.getLong("playing", -1)) game = g;
        }
        render();
        String pending = state == null ? "" : state.getString("overlay", "");
        if ("guide".equals(pending)) guide();
        else if ("settings".equals(pending)) settings();
        else if ("privacy".equals(pending)) privacy();
        else if (game != null) {
            if ("pause".equals(pending) || "restart".equals(pending)) pause();
            if ("checkpoints".equals(pending)) checkpoints();
            if ("finished".equals(pending)) congratulations();
        }
    }

    private String t(String zh, String en) { return english ? en : zh; }
    private int dp(int units) { return Math.round(units * getResources().getDisplayMetrics().density); }

    private void readPreferences() {
        Configuration config = getResources().getConfiguration();
        boolean night = (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = prefs.getBoolean("night", night);
        english = prefs.getBoolean("english", !"zh".equals(config.getLocales().get(0).getLanguage()));
        leftHand = prefs.getBoolean("left", false);
        coordinates = prefs.getBoolean("coordinates", false);
        paper = dark ? 0xff142723 : 0xfff8f7f1;
        ink = dark ? 0xfff4f3e8 : 0xff153e39;
        root.setBackgroundColor(paper);
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            window.getInsetsController().setSystemBarsAppearance(dark ? 0 : flags, flags);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
        } else {
            window.setStatusBarColor(paper);
            window.setNavigationBarColor(paper);
            window.getDecorView().setSystemUiVisibility(dark ? 0 :
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    private void render() {
        root.removeAllViews();
        board = null;
        if (game == null) {
            Game next = null;
            for (Game g : history) if (!g.complete()) { next = g; break; }
            root.addView(new HomeView(this, tab, next, history, dark, english, leftHand, coordinates, this));
            return;
        }
        finished = game.complete();
        LinearLayout bar = new LinearLayout(this);
        LinearLayout page = new LinearLayout(this) {
            @Override protected void onMeasure(int w, int h) {
                int height = MeasureSpec.getSize(h) - dp(50);
                PlayLayout layout = new PlayLayout(MeasureSpec.getSize(w), height,
                        getResources().getDisplayMetrics().density, leftHand, coordinates);
                // On tall phones, center the status row in the space left above the grid.
                int extra = layout.split ? 0 : Math.max(0, layout.boardY - layout.gutter - dp(2));
                bar.getLayoutParams().height = dp(50) + extra;
                super.onMeasure(w, h);
            }
        };
        page.setOrientation(LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), 0, dp(4), 0);
        bar.addView(icon(R.drawable.ic_arrow_left, t("返回", "Back"), this::leave), dp(44), dp(48));
        String[] levels = english ? new String[]{"Easy", "Medium", "Hard", "Expert"}
                : new String[]{"简单", "中等", "困难", "专家"};
        TextView level = text(levels[game.difficulty], 14);
        level.setTextColor(dark ? 0xff9ad7c3 : 0xff12685f);
        bar.addView(level, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        timer = new ClockView();
        if (!finished) timer.setOnClickListener(v -> pause());
        bar.addView(timer, dp(108), dp(48));
        errors = text("", 14);
        errors.setGravity(Gravity.CENTER);
        bar.addView(errors, new LinearLayout.LayoutParams(0, MATCH_PARENT, 1));
        bar.addView(icon(R.drawable.ic_checkpoint, t("检查点", "Checkpoints"), this::checkpoints), dp(48), dp(48));
        page.addView(bar, MATCH_PARENT, dp(50));
        board = new PlayView(this, game, dark, english, leftHand, coordinates, this::changed, this::settings);
        page.addView(board, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        root.addView(page);
        board.requestFocus();
        updateHeader();
        startClock();
    }

    private TextView text(String value, int sp) {
        TextView text = new TextView(this);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setText(value);
        text.setTextSize(sp);
        text.setTextColor(ink);
        text.setSingleLine(true);
        return text;
    }

    private ImageButton icon(int resource, String description, Runnable action) {
        ImageButton button = new ImageButton(this);
        button.setContentDescription(description);
        button.setImageResource(resource);
        button.setColorFilter(ink);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private String time() {
        return HomeView.time(game.elapsedMillis);
    }

    // A ticking clock should not issue accessibility announcements or remeasure the game.
    private final class ClockView extends View {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.drawable.Drawable pauseIcon;

        ClockView() {
            super(MainActivity.this);
            pen.setColor(ink);
            pen.setTypeface(Typeface.DEFAULT_BOLD);
            pauseIcon = getDrawable(R.drawable.ic_pause).mutate();
            pauseIcon.setTint(ink);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setContentDescription((finished ? t("已完成 ", "Solved ") : t("暂停 ", "Pause ")) + time());
        }

        @Override protected void onDraw(Canvas canvas) {
            String value = time();
            int end = finished ? 0 : dp(22);
            pen.setTextSize(dp(18));
            float width = pen.measureText(value);
            if (width + end > getWidth()) {
                pen.setTextSize(pen.getTextSize() * (getWidth() - end) / width);
                width = pen.measureText(value);
            }
            int x = Math.round((getWidth() - end - width) / 2f);
            int mid = getHeight() / 2;
            if (!finished) {
                pauseIcon.setBounds(x, mid - dp(9), x + dp(18), mid + dp(9));
                pauseIcon.draw(canvas);
            }
            canvas.drawText(value, x + end, mid - (pen.ascent() + pen.descent()) / 2, pen);
        }
    }

    private void updateHeader() {
        timer.invalidate();
        errors.setText("× " + game.errors);
        errors.setTextColor(game.errors == 0 ? ink : (dark ? 0xffffa698 : 0xffa0322b));
        errors.setContentDescription(t("错误 ", "Mistakes ") + game.errors);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (clockStart == 0 || game == null) return;
            game.elapsedMillis = baseMillis + (SystemClock.elapsedRealtime() - clockStart);
            timer.invalidate();
            ui.postDelayed(this, 1000 - game.elapsedMillis % 1000);
        }
    };

    private void startClock() {
        if (!active || game == null || game.complete() || !overlay.isEmpty() || clockStart != 0) return;
        clockStart = SystemClock.elapsedRealtime();
        baseMillis = game.elapsedMillis;
        tick.run();
    }

    private void stopClock() {
        if (clockStart == 0) return;
        game.elapsedMillis = baseMillis + (SystemClock.elapsedRealtime() - clockStart);
        clockStart = 0;
        ui.removeCallbacks(tick);
        store.save(game);
    }

    private void changed() {
        boolean solved = game.complete();
        if (solved && !finished) stopClock();
        store.save(game);
        updateHeader();
        if (solved && !finished) {
            finished = true;
            render();
            congratulations();
        }
    }

    @Override public void tab(int index) {
        tab = index;
        render();
    }

    @Override public void start(Game puzzle) {
        puzzle.startedAt = System.currentTimeMillis();
        resume(puzzle);
        if (!prefs.getBoolean("guided", false)) guide();
    }

    private boolean hasId(long id) {
        for (Game entry : history) if (entry.startedAt == id) return true;
        return false;
    }

    @Override public void resume(Game next) {
        stopClock();
        if (!history.contains(next)) {
            while (hasId(next.startedAt)) next.startedAt++;
        }
        game = next;
        history.remove(next);
        history.add(0, next);
        store.save(next);
        render();
    }

    private void leave() {
        stopClock();
        game = null;
        render();
    }

    private AlertDialog.Builder builder() {
        return new AlertDialog.Builder(this, dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    private void show(String name, AlertDialog.Builder builder) {
        stopClock();
        overlay = name;
        AlertDialog shown = builder.create();
        dialog = shown;
        shown.setOnDismissListener(d -> {
            if (dialog != shown || isDestroyed()) return;
            dialog = null;
            overlay = "";
            if (board != null) board.setVisibility(View.VISIBLE);
            startClock();
        });
        shown.show();
        shown.getWindow().setBackgroundDrawable(new ColorDrawable(paper));
        shown.getWindow().setLayout(Math.min(dp(440), getResources().getDisplayMetrics().widthPixels - dp(32)), WRAP_CONTENT);
        for (int id : new int[]{-1,-2,-3}) shown.getButton(id).setTextColor(dark ? 0xffc4de85 : 0xff12685f);
    }

    private void pause() {
        if (game == null || game.complete()) return;
        board.setVisibility(View.INVISIBLE);
        String[] actions = { t("继续游戏", "Continue"), t("重新开始", "Restart"),
                t("手势指南", "Gesture guide"), t("回到首页", "Home") };
        show("pause", builder().setTitle(t("已暂停", "Paused")).setItems(actions, (d, index) -> {
            if (index == 1) confirmRestart();
            if (index == 2) guide();
            if (index == 3) { tab = 0; leave(); }
        }));
    }

    private void confirmRestart() {
        show("restart", builder().setTitle(t("重做这道题？", "Restart this puzzle?"))
                .setMessage(t("同一道题将另开一局。原来的进度和检查点会保留在历史里。",
                        "Start a fresh attempt. Your previous game and its checkpoints will stay in History."))
                .setNegativeButton(t("取消", "Cancel"), null)
                .setPositiveButton(t("重新开始", "Restart"), (d, w) -> {
                    resume(game.newAttempt());
                }));
    }

    private void congratulations() {
        show("finished", builder().setTitle(t("解出来了", "Puzzle solved"))
                .setMessage(time() + "     " + t("错误 ", "Mistakes ") + game.errors + "     " + t("提示 ", "Hints ") + game.hints)
                .setPositiveButton(t("再来一局", "Play again"), (d, w) -> start(Game.create(game.difficulty)))
                .setNeutralButton(t("回看棋盘", "Review"), null)
                .setNegativeButton(t("首页", "Home"), (d, w) -> { tab = 0; leave(); }));
    }

    @Override public void settings() {
        boolean[] values = { english, dark, leftHand, coordinates };
        String[] names = { "使用英文  /  English", t("深色纸面", "Dark paper"),
                t("左手键盘", "Left-handed keypad"), t("行列坐标", "Row and column labels") };
        show("settings", builder().setTitle(t("游戏偏好", "Preferences"))
                .setMultiChoiceItems(names, values, (d, i, checked) -> values[i] = checked)
                .setNegativeButton(t("取消", "Cancel"), null)
                .setPositiveButton(t("完成", "Done"), (d, w) -> {
                    prefs.edit().putBoolean("english", values[0]).putBoolean("night", values[1])
                            .putBoolean("left", values[2]).putBoolean("coordinates", values[3]).apply();
                    readPreferences();
                    render();
                }));
    }

    @Override public void guide() {
        show("guide", builder().setTitle(t("试试数字键", "Try the keypad"))
                .setView(new GestureGuide(this, english, dark))
                .setPositiveButton(t("知道了", "Got it"), (d, w) -> prefs.edit().putBoolean("guided", true).apply()));
    }

    @Override public void privacy() {
        show("privacy", builder().setTitle(t("隐私说明", "Privacy"))
                .setMessage(t("不错的数独由杭州幻橙网络科技有限公司提供。对局、笔记、检查点、统计和偏好只保存在本机。应用没有网络权限，无需登录，不含广告或分析服务。清除应用数据或卸载会删除这些记录。\n\n联系邮箱  support@oranix.cn",
                        "Not Bad Sudoku stores games, notes, checkpoints, statistics and preferences on this device. It has no internet permission, accounts, advertising or analytics. Clearing app data or uninstalling removes your records.\n\nContact  support@oranix.cn"))
                .setPositiveButton(t("知道了", "Got it"), null));
    }

    private void checkpoints() {
        stopClock();
        overlay = "checkpoints";
        dialog = CheckpointDialog.show(this, game, english, dark, () -> {
            store.save(game);
            render();
        }, () -> {
            dialog = null;
            overlay = "";
            startClock();
        });
    }

    @Override public void onBackPressed() {
        if (game != null) leave();
        else if (tab != 0) tab(0);
        else super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("tab", tab);
        out.putLong("playing", game == null ? -1 : game.startedAt);
        out.putString("overlay", overlay);
        super.onSaveInstanceState(out);
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        startClock();
    }

    @Override protected void onPause() {
        active = false;
        stopClock();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        ui.removeCallbacks(tick);
        store.close();
        super.onDestroy();
    }
}
