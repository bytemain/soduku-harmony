package io.oranix.sudoku;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Each of the three watch screens has only nine large interactive tiles. */
public final class WatchActivity extends Activity {
    private static final int PAPER = 0xff142723, PANEL = 0xff203b32, INK = 0xfff4f3e8;
    private static final int MUTED = 0xffb3c9bd, TINT = 0xffc4de85, ENTRY = 0xff99d5bb, ERROR = 0xffffafa3;
    private enum Page { HOME, OVERVIEW, BOX, DIGITS, TOOLS, PAUSED, COMPLETE, PRIVACY, CONFIRM }

    private FrameLayout root;
    private SharedPreferences prefs;
    private GameStore store;
    private Game game;
    private Typeface numbers;
    private boolean english, notes, round, foreground;
    private int difficulty, box, span;
    private long started;
    private Page page = Page.HOME, previous = Page.OVERVIEW, resumePage = Page.OVERVIEW;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("watch-paper", MODE_PRIVATE);
        english = prefs.getBoolean("english",
                !"zh".equals(getResources().getConfiguration().getLocales().get(0).getLanguage()));
        difficulty = prefs.getInt("difficulty", 0);
        round = getResources().getConfiguration().isScreenRound();
        numbers = Typeface.createFromAsset(getAssets(), "fonts/SourceSerif4-Regular.ttf");
        store = new GameStore(this);
        store.setOnError(() -> toast(t("请检查存储空间", "Check device storage")));
        long id = prefs.getLong("session", -1);
        if (id != -1) {
            for (Game saved : store.load()) {
                if (saved.startedAt == id && saved.size == 9 && saved.variant == 0) {
                    game = saved;
                    break;
                }
            }
        }
        root = new FrameLayout(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.setBackgroundColor(PAPER);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controls = getWindow().getInsetsController();
            controls.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controls.hide(WindowInsets.Type.systemBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
        }
        root.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, or, ob) -> {
            int side = Math.min(dp(280), Math.min(r - l, b - top));
            if (span != side && side > 0) {
                span = side;
                root.post(this::render);
            }
        });
    }

    private String t(String zh, String en) { return english ? en : zh; }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    private boolean playing() {
        return page == Page.OVERVIEW || page == Page.BOX || page == Page.DIGITS || page == Page.TOOLS;
    }

    private long elapsed() {
        return game.elapsedMillis + (started == 0 ? 0 : SystemClock.elapsedRealtime() - started);
    }

    private void persist() {
        if (game == null) return;
        if (started != 0) {
            long now = SystemClock.elapsedRealtime();
            game.elapsedMillis += now - started;
            started = now;
        }
        store.save(game);
    }

    private void show(Page next) {
        if (playing() && !game.complete()) resumePage = page;
        if (playing()) persist();
        page = next;
        if (!playing() || !foreground) started = 0;
        else if (started == 0) started = SystemClock.elapsedRealtime();
        render();
    }

    private void begin() {
        Game fresh = Game.create(difficulty);
        if (game != null && game.startedAt == fresh.startedAt) fresh.startedAt++;
        game = fresh;
        notes = false;
        box = 0;
        persist();
        prefs.edit().putLong("session", game.startedAt).apply();
        show(Page.OVERVIEW);
    }

    private void render() {
        if (span <= 0 || isDestroyed()) return;
        root.removeAllViews();
        if (page == Page.OVERVIEW || page == Page.BOX || page == Page.DIGITS) grid();
        else menu();
    }

    private void menu() {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOnGenericMotionListener((v, e) -> {
            if (e.getActionMasked() != MotionEvent.ACTION_SCROLL) return false;
            int distance = Math.round(-e.getAxisValue(MotionEvent.AXIS_SCROLL) * dp(36));
            scroll.smoothScrollBy(0, distance);
            return distance != 0;
        });
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        int edge = round ? span / 7 : dp(8);
        content.setPadding(0, edge, 0, edge);
        scroll.addView(content);
        switch (page) {
            case HOME:
                heading(content, t("不错的数独", "Not Bad Sudoku"));
                if (game != null) {
                    action(content, game.complete() ? t("查看成绩", "Result") : t("继续", "Continue"), true,
                            () -> show(game.complete() ? Page.COMPLETE : Page.OVERVIEW));
                }
                action(content, t("新游戏", "New puzzle"), game == null, () -> {
                    if (game != null && !game.complete()) show(Page.CONFIRM);
                    else begin();
                });
                String[] levels = english ? new String[]{"Easy", "Medium", "Hard"} : new String[]{"简单", "中等", "困难"};
                action(content, t("难度 · ", "Level · ") + levels[difficulty], false, () -> {
                    difficulty = (difficulty + 1) % levels.length;
                    prefs.edit().putInt("difficulty", difficulty).apply();
                    render();
                });
                info(content, t("点选一宫，再选空格填数。", "Tap a box, then an empty square to fill it."));
                action(content, t("隐私说明", "Privacy"), false, () -> show(Page.PRIVACY));
                action(content, t("English", "简体中文"), false, () -> {
                    english = !english;
                    prefs.edit().putBoolean("english", english).apply();
                    render();
                });
                break;
            case CONFIRM:
                heading(content, t("新游戏", "New puzzle"));
                info(content, t("新游戏会替换当前进度。", "This replaces your current puzzle."));
                action(content, t("返回", "Back"), true, () -> show(Page.HOME));
                action(content, t("新游戏", "New puzzle"), false, this::begin);
                break;
            case PRIVACY:
                heading(content, t("隐私说明", "Privacy"));
                info(content, t("对局和偏好仅保存在本机。无联网权限。卸载应用会清除记录。",
                        "Games and preferences stay on this device. No internet permission. Uninstalling clears them."));
                info(content, "support@oranix.cn");
                action(content, t("返回", "Back"), false, () -> show(Page.HOME));
                break;
            case TOOLS:
                heading(content, t("工具", "Tools"));
                action(content, notes ? t("关闭笔记", "Notes off") : t("开启笔记", "Notes on"), false, () -> {
                    notes = !notes;
                    show(previous);
                });
                if (game.canUndo()) action(content, t("撤销", "Undo"), false, () -> {
                    game.undo();
                    revealSelection();
                });
                if (game.canRedo()) action(content, t("重做", "Redo"), false, () -> {
                    game.redo();
                    revealSelection();
                });
                if (game.selected >= 0 && !game.given(game.selected)) {
                    action(content, t("擦除", "Erase"), false, () -> {
                        game.erase();
                        revealSelection();
                    });
                }
                action(content, t("提示", "Hint"), false, () -> {
                    game.hint();
                    revealSelection();
                });
                action(content, t("返回棋盘", "Overview"), false, () -> show(Page.OVERVIEW));
                action(content, t("暂停", "Pause"), false, () -> show(Page.PAUSED));
                break;
            case PAUSED:
                heading(content, t("已暂停", "Paused"));
                info(content, HomeView.time(elapsed()));
                action(content, t("继续", "Continue"), true, () -> show(resumePage));
                action(content, t("保存退出", "Save and exit"), false, () -> show(Page.HOME));
                break;
            case COMPLETE:
                heading(content, t("解出来了", "Puzzle solved"));
                info(content, HomeView.time(elapsed()));
                info(content, t("提示 ", "Hints ") + game.hints + t(" · 错误 ", " · Mistakes ") + game.errors);
                action(content, t("首页", "Home"), true, () -> show(Page.HOME));
                break;
            default: throw new IllegalStateException();
        }
        root.addView(scroll, new FrameLayout.LayoutParams(span, span, Gravity.CENTER));
        scroll.requestFocus();
    }

    private void revealSelection() {
        if (game.complete()) show(Page.COMPLETE);
        else if (game.selected < 0) show(Page.OVERVIEW);
        else {
            box = game.region(game.selected);
            show(Page.BOX);
        }
    }

    private void grid() {
        int key = Math.round(span * (round ? 0.224f : 0.232f));
        int cap = (span - 3 * key) / 2;
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        if (page == Page.OVERVIEW) {
            View clock = new Clock();
            clock.setContentDescription(t("暂停", "Pause"));
            clock.setOnClickListener(v -> show(Page.PAUSED));
            body.addView(clock, span / 2, cap);
        } else {
            String title = page == Page.BOX ? t("宫 ", "Box ") + (box + 1)
                    : "R" + (game.selected / 9 + 1) + " C" + (game.selected % 9 + 1);
            TextView back = label(title, 12, MUTED);
            back.setContentDescription(t("返回", "Back"));
            android.graphics.drawable.Drawable icon = getDrawable(R.drawable.ic_arrow_left).mutate();
            icon.setTint(MUTED);
            icon.setBounds(0, 0, dp(14), dp(14));
            back.setCompoundDrawables(icon, null, null, null);
            back.setPadding(0, round ? dp(6) : 0, 0, 0);
            back.setOnClickListener(v -> onBackPressed());
            body.addView(back, span * 38 / 100, cap);
        }
        for (int row = 0; row < 3; row++) {
            LinearLayout strip = new LinearLayout(this);
            for (int col = 0; col < 3; col++) strip.addView(new Tile(3 * row + col), key, key);
            body.addView(strip, 3 * key, key);
        }
        TextView tools = label(t("工具", "Tools"), 13, notes ? TINT : ENTRY);
        tools.setPadding(0, 0, 0, round ? dp(6) : 0);
        tools.setOnClickListener(v -> {
            previous = page;
            show(Page.TOOLS);
        });
        body.addView(tools, span / 2, cap);
        root.addView(body, new FrameLayout.LayoutParams(span, span, Gravity.CENTER));
    }

    private final class Clock extends View {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        Clock() {
            super(WatchActivity.this);
            pen.setTextSize(dp(12));
            pen.setTypeface(Typeface.DEFAULT_BOLD);
            pen.setColor(INK);
        }

        @Override protected void onDraw(Canvas canvas) {
            String time = HomeView.time(elapsed());
            float x = (getWidth() - pen.measureText(time)) / 2f;
            float y = getHeight() / 2f + (round ? dp(3) : 0);
            canvas.drawRect(x - dp(7), y - dp(4), x - dp(5), y + dp(4), pen);
            canvas.drawRect(x - dp(3), y - dp(4), x - dp(1), y + dp(4), pen);
            canvas.drawText(time, x + dp(4), y - (pen.descent() + pen.ascent()) / 2, pen);
            if (foreground && page == Page.OVERVIEW) postInvalidateDelayed(1000 - elapsed() % 1000);
        }
    }

    private int cell(int region, int offset) {
        return (region / 3 * 3 + offset / 3) * 9 + region % 3 * 3 + offset % 3;
    }

    private final class Tile extends View {
        private final int position;
        private final Page mode;
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

        Tile(int index) {
            super(WatchActivity.this);
            position = index;
            mode = page;
            pen.setTextAlign(Paint.Align.CENTER);
            pen.setTypeface(numbers);
            if (mode == Page.OVERVIEW) {
                setContentDescription(t("宫 ", "Box ") + (index + 1));
                setOnClickListener(v -> {
                    box = position;
                    show(Page.BOX);
                });
            } else if (mode == Page.BOX) {
                int i = cell(box, index);
                String value = game.value(i) == 0 ? t("空格", "blank") : Integer.toString(game.value(i));
                int row = i / 9 + 1, col = i % 9 + 1;
                setContentDescription(t("第" + row + "行第" + col + "列，", "Row " + row + ", column " + col + ", ")
                        + value + (game.given(i) ? t("，题目数字", ", clue") : ""));
                setOnClickListener(v -> {
                    if (game.given(i)) toast(t("题目数字不可修改", "Fixed clue"));
                    else {
                        game.selected = i;
                        show(Page.DIGITS);
                    }
                });
            } else {
                int digit = index + 1;
                setContentDescription(t("数字 ", "Digit ") + digit);
                setOnClickListener(v -> {
                    if (notes) game.note(digit);
                    else game.put(digit);
                    if (game.complete()) show(Page.COMPLETE);
                    else show(notes ? Page.DIGITS : Page.BOX);
                });
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            float side = getWidth(), half = side / 2f, edge = Math.max(1f, side * 0.024f);
            boolean selected = mode == Page.BOX && cell(box, position) == game.selected;
            if (mode == Page.DIGITS) selected = notes ? (game.notes(game.selected) & 1 << (position + 1)) != 0
                    : game.value(game.selected) == position + 1;
            pen.setColor(selected ? 0xff365645 : PANEL);
            canvas.drawRoundRect(edge, edge, side - edge, side - edge, side * 0.10f, side * 0.10f, pen);
            if (mode == Page.DIGITS) number(canvas, position + 1, half, half, side * 0.57f, notes ? TINT : INK);
            else if (mode == Page.BOX) drawCell(canvas, cell(box, position), half, half, side, true);
            else {
                float unit = (side - 4 * edge) / 3;
                for (int i = 0; i < 9; i++) {
                    drawCell(canvas, cell(position, i), 2 * edge + (i % 3 + 0.5f) * unit,
                            2 * edge + (i / 3 + 0.5f) * unit, unit, false);
                }
            }
        }

        private void drawCell(Canvas canvas, int i, float x, float y, float size, boolean expanded) {
            if (game.value(i) != 0) {
                number(canvas, game.value(i), x, y, size * (expanded ? 0.57f : 0.83f),
                        game.flagged(i) ? ERROR : game.given(i) ? INK : ENTRY);
            } else if (game.notes(i) != 0 && expanded) {
                for (int n = 0; n < 9; n++) if ((game.notes(i) & 1 << (n + 1)) != 0) {
                    number(canvas, n + 1, x + (n % 3 - 1) * size * 0.27f,
                            y + (n / 3 - 1) * size * 0.27f, size * 0.24f, TINT);
                }
            } else {
                pen.setColor(game.notes(i) == 0 ? 0xff577169 : TINT);
                canvas.drawCircle(x, y, size * 0.045f, pen);
            }
        }

        private void number(Canvas canvas, int value, float x, float y, float size, int color) {
            pen.setColor(color);
            pen.setTextSize(size);
            canvas.drawText(Integer.toString(value), x, y + size * 0.336f, pen);
        }
    }

    private TextView label(String value, int size, int color) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(color);
        return label;
    }

    private void heading(LinearLayout content, String value) {
        TextView title = label(value, 16, INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(title, span * 73 / 100, WRAP_CONTENT);
    }

    private void info(LinearLayout content, String value) {
        TextView text = label(value, 12, MUTED);
        text.setPadding(0, dp(6), 0, dp(6));
        content.addView(text, span * 72 / 100, WRAP_CONTENT);
    }

    private void action(LinearLayout content, String value, boolean primary, Runnable action) {
        TextView button = label(value, 14, primary ? PAPER : INK);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable background = new GradientDrawable();
        background.setColor(primary ? TINT : PANEL);
        background.setCornerRadius(dp(18));
        button.setBackground(background);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(span * 72 / 100, dp(42));
        params.topMargin = dp(6);
        content.addView(button, params);
    }

    @Override public void onBackPressed() {
        switch (page) {
            case HOME: super.onBackPressed(); break;
            case OVERVIEW: show(Page.PAUSED); break;
            case TOOLS: show(previous); break;
            case DIGITS: show(Page.BOX); break;
            case BOX: show(Page.OVERVIEW); break;
            default: show(Page.HOME);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
    }

    @Override protected void onPause() {
        foreground = false;
        if (playing()) show(Page.PAUSED);
        super.onPause();
    }

    @Override protected void onDestroy() {
        store.close();
        super.onDestroy();
    }
}
