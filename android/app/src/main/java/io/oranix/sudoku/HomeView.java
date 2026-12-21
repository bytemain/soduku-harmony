package io.oranix.sudoku;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Four top-level pages. Game and its history are owned by the activity. */
public final class HomeView extends LinearLayout {
    public interface Listener {
        void tab(int index);
        void start(Game puzzle);
        void resume(Game game);
        void settings();
        void guide();
        void privacy();
    }

    private final boolean english;
    private final Listener listener;
    private final int paper, boardPaper, ink, muted, line, accent, primary, onPrimary, tint, tabUnderline;
    private final Typeface digits;
    private final String[] levels, tabs;
    private int difficulty;
    private final Game[] samples = new Game[4];

    public HomeView(Context context, int tab, Game game, List<Game> history, boolean dark,
                    boolean english, boolean leftHand, boolean coordinates, Listener listener) {
        super(context);
        this.english = english;
        this.listener = listener;
        paper = dark ? 0xff142723 : 0xfff8f7f1;
        boardPaper = dark ? 0xff1a302a : 0xfffffef8;
        ink = dark ? 0xfff4f3e8 : 0xff153e39;
        muted = dark ? 0xffaac0b4 : 0xff5e716b;
        line = dark ? 0xff486357 : 0xffd4ddd2;
        accent = dark ? 0xffc4de85 : 0xff12685f;
        primary = dark ? 0xffc4de85 : 0xff153e39;
        onPrimary = dark ? 0xff153e39 : 0xfffffef8;
        tint = dark ? 0xff365645 : 0xffd9e8b7;
        tabUnderline = dark ? 0xffc4de85 : 0xff708449;
        digits = Typeface.createFromAsset(context.getAssets(), "fonts/SourceSerif4-Regular.ttf");
        levels = english ? new String[]{"Easy", "Medium", "Hard", "Expert"}
                         : new String[]{"简单", "中等", "困难", "专家"};
        tabs = english ? new String[]{"Home", "History", "Stats", "Settings"}
                       : new String[]{"首页", "历史", "统计", "设置"};
        difficulty = game == null ? 0 : game.difficulty;
        setBackgroundColor(paper);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        // Keep the text column readable in landscape and on tablets.
        LinearLayout pane = new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = Math.min(MeasureSpec.getSize(widthSpec), dp(568));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightSpec);
            }
        };
        pane.setOrientation(VERTICAL);
        addView(pane, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        LinearLayout content = column();
        content.setPadding(dp(22), dp(24), dp(22), dp(24));
        View body;
        if (tab == 1 && !history.isEmpty()) {
            body = historyList(content, history);
        } else {
            ScrollView scroll = new ScrollView(context);
            scroll.addView(content);
            body = scroll;
            switch (tab) {
                case 1:
                    add(content, heading(tabs[1]), 0);
                    add(content, text(t("还没有记录。开一局，随时回来接着填。",
                            "Your puzzles will appear here as you play."), 15, muted), 20);
                    add(content, action(t("去首页", "Go home"), false, () -> listener.tab(0)), 24);
                    break;
                case 2: stats(content, history); break;
                case 3: settings(content, dark, leftHand, coordinates); break;
                default: home(content, game);
            }
        }
        pane.addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        divider(pane, 0);
        add(pane, navigation(tab), 0);
    }

    private void home(LinearLayout page, Game game) {
        LinearLayout brand = row();
        ImageView logo = new ImageView(getContext());
        logo.setImageResource(R.drawable.ic_logo);
        brand.addView(logo, dp(64), dp(64));
        LinearLayout name = column();
        name.setPadding(dp(12), 0, 0, 0);
        add(name, bold(t("不错的数独", "Not Bad Sudoku"), 22), 0);
        add(name, text(t("给日常片刻，一道数独。", "A little puzzle. A moment of focus."), 13, muted), 3);
        stretch(brand, name);
        add(page, brand, 0);

        boolean active = game != null && !game.complete();
        LinearLayout sample = row();
        if (active) {
            LinearLayout summary = row();
            LinearLayout caption = column();
            add(caption, text(t("正在进行", "Current puzzle"), 14, muted), 0);
            add(caption, bold(levels[game.difficulty], 26), 6);
            add(caption, text(t("进度 ", "") + game.progress() + t("%", "% solved") + "  ·  " + time(game.elapsedMillis), 14, muted), 5);
            stretch(summary, caption);
            summary.addView(preview(game), dp(92), dp(92));
            add(page, summary, 30);
            add(page, action(t("继续这一局", "Continue this puzzle"), true, () -> listener.resume(game)), 18);
            divider(page, 28);
        } else if (getResources().getConfiguration().screenHeightDp >= 770
                && getResources().getConfiguration().screenWidthDp >= 290) {
            sample.setGravity(Gravity.CENTER);
            // Leave room inside the row for the tilted paper corners and shadow.
            sample.setPadding(0, dp(8), 0, dp(8));
            showSample(sample);
            add(page, sample, 24);
        }
        add(page, bold(t("新游戏", "New puzzle"), active ? 18 : 25), active ? 22 : 28);
        add(page, text(t("选择难度", "Choose difficulty"), 14, muted), 14);
        LinearLayout choices = row();
        for (int i = 0; i < levels.length; i++) {
            int level = i;
            Button b = action(levels[i], false, () -> {
                difficulty = level;
                selectLevel(choices);
                if (sample.getChildCount() > 0) showSample(sample);
            });
            b.setPadding(dp(2), dp(6), dp(2), dp(6));
            b.setMinHeight(dp(48));
            b.setMaxLines(1);
            b.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, TypedValue.COMPLEX_UNIT_SP);
            stretch(choices, b);
        }
        selectLevel(choices);
        add(page, choices, 8);
        add(page, action(t("开始新游戏", "Start new puzzle"), !active, () -> listener.start(nextPuzzle())), 16);
        if (!active) {
            divider(page, 28);
            add(page, menu(R.drawable.ic_help, t("手势指南", "Gesture guide"),
                    t("轻点填数，上滑记候选", "Tap to fill, swipe up to pencil in a note"), listener::guide), 0);
        }
    }

    private Game nextPuzzle() {
        if (samples[difficulty] == null) samples[difficulty] = Game.create(difficulty);
        return samples[difficulty];
    }

    private void showSample(LinearLayout sample) {
        sample.removeAllViews();
        int size = dp(Math.min(212, getResources().getConfiguration().screenHeightDp / 4));
        View grid = preview(nextPuzzle());
        grid.setBackgroundColor(boardPaper);
        grid.setRotation(-2f);
        grid.setElevation(dp(3));
        grid.setContentDescription(t("新游戏题面预览", "Preview of the next puzzle"));
        sample.addView(grid, size, size);
        sample.setClipChildren(false);
    }

    private void selectLevel(LinearLayout choices) {
        for (int i = 0; i < levels.length; i++) {
            Button button = (Button) choices.getChildAt(i);
            boolean selected = i == difficulty;
            button.setSelected(selected);
            button.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
            button.setTextColor(selected ? ink : muted);
            button.setBackground(surface(selected ? tint : Color.TRANSPARENT, false));
        }
    }

    // Draw a read-only thumbnail of the actual save rather than a second interactive board.
    private View preview(Game game) {
        return new View(getContext()) {
            private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                float cell = getWidth() / 9f;
                pen.setTypeface(digits);
                pen.setTextAlign(Paint.Align.CENTER);
                pen.setTextSize(cell * 0.76f);
                for (int n = 0; n <= 9; n++) {
                    pen.setColor(n % 3 == 0 ? muted : line);
                    pen.setStrokeWidth(n % 3 == 0 ? dp(1) : 1);
                    float at = Math.max(0.5f, Math.min(getWidth() - 0.5f, n * cell));
                    canvas.drawLine(0, at, getWidth(), at, pen);
                    canvas.drawLine(at, 0, at, getWidth(), pen);
                }
                float offset = (pen.ascent() + pen.descent()) / 2;
                for (int i = 0; i < 81; i++) {
                    if (game.value(i) == 0) continue;
                    pen.setColor(game.given(i) ? ink : accent);
                    canvas.drawText(Integer.toString(game.value(i)), (i % 9 + 0.5f) * cell,
                            (i / 9 + 0.5f) * cell - offset, pen);
                }
            }
        };
    }

    private ListView historyList(LinearLayout header, List<Game> history) {
        ListView list = new ListView(getContext());
        add(header, heading(tabs[1]), 0);
        add(header, text(t("点开一局，接着填或回看解题过程。",
                "Open a puzzle to continue or review it."), 14, muted), 10);
        list.addHeaderView(header, null, false);
        list.setDivider(new ColorDrawable(line));
        list.setDividerHeight(1);
        SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.ROOT);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return history.size(); }
            @Override public Game getItem(int position) { return history.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                HistoryRow item = recycled == null ? new HistoryRow() : (HistoryRow) recycled;
                Game g = getItem(position);
                item.title.setText(levels[g.difficulty]);
                item.progress.setText(g.complete() ? t("已完成", "Solved") : t("进度 ", "") + g.progress() + t("%", "% solved"));
                item.details.setText(time(g.elapsedMillis) + "  ·  " + t("检查点 ", "Checkpoints ") + g.steps().size()
                        + "  ·  " + t("提示 ", "Hints ") + g.hints);
                item.date.setText(date.format(new Date(g.startedAt)));
                return item;
            }
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            Game selected = (Game) parent.getItemAtPosition(position);
            if (selected != null) listener.resume(selected);
        });
        return list;
    }

    private final class HistoryRow extends LinearLayout {
        final TextView title = bold("", 17);
        final TextView progress = text("", 14, accent);
        final TextView details = text("", 13, muted);
        final TextView date = text("", 12, muted);
        HistoryRow() {
            super(HomeView.this.getContext());
            setOrientation(VERTICAL);
            setPadding(dp(22), dp(18), dp(22), dp(18));
            LinearLayout top = row();
            stretch(top, title);
            top.addView(progress);
            add(this, top, 0);
            add(this, details, 7);
            add(this, date, 4);
        }
    }

    private void stats(LinearLayout page, List<Game> history) {
        add(page, heading(t("游戏统计", "Statistics")), 0);
        int[] played = new int[levels.length], solved = new int[levels.length];
        long[] times = new long[levels.length], best = new long[levels.length];
        int complete = 0;
        for (Game game : history) {
            int level = game.difficulty;
            played[level]++;
            if (!game.complete()) continue;
            complete++;
            if (solved[level] == 0 || game.elapsedMillis < best[level]) best[level] = game.elapsedMillis;
            solved[level]++;
            times[level] += game.elapsedMillis;
        }
        LinearLayout totals = row();
        metric(totals, String.valueOf(history.size()), t("总局数", "Played"));
        metric(totals, String.valueOf(complete), t("已完成", "Solved"));
        metric(totals, history.isEmpty() ? "—" : Math.round(100d * complete / history.size()) + "%",
                t("完成率", "Solve rate"));
        add(page, totals, 24);
        for (int i = 0; i < levels.length; i++) {
            divider(page, 21);
            LinearLayout line = row();
            stretch(line, bold(levels[i], 17));
            line.addView(text(solved[i] + " / " + played[i] + t(" 局完成", " solved"), 14, muted));
            add(page, line, 17);
            if (solved[i] > 0) {
                add(page, text(t("最快 ", "Best ") + time(best[i]) + t("    平均 ", "    Average ")
                        + time(times[i] / solved[i]), 14, muted), 8);
            }
        }
    }

    private void metric(LinearLayout parent, String value, String label) {
        LinearLayout metric = column();
        TextView number = text(value, 27, ink);
        number.setTypeface(digits);
        number.setGravity(Gravity.CENTER);
        number.setMaxLines(1);
        number.setAutoSizeTextTypeUniformWithConfiguration(14, 27, 1, TypedValue.COMPLEX_UNIT_SP);
        add(metric, number, 0);
        TextView caption = text(label, 13, muted);
        caption.setGravity(Gravity.CENTER);
        add(metric, caption, 3);
        stretch(parent, metric);
    }

    private void settings(LinearLayout page, boolean dark, boolean leftHand, boolean coordinates) {
        add(page, heading(tabs[3]), 0);
        String summary = (english ? "English" : "简体中文") + " · " + (dark ? t("深色", "Dark") : t("浅色", "Light"))
                + " · " + (leftHand ? t("左手", "Left-handed") : t("右手", "Right-handed"))
                + " · " + (coordinates ? t("显示坐标", "Coordinates on") : t("隐藏坐标", "Coordinates off"));
        add(page, menu(R.drawable.ic_settings, t("游戏偏好", "Preferences"), summary, listener::settings), 18);
        divider(page, 0);
        add(page, menu(R.drawable.ic_help, t("手势指南", "Gesture guide"),
                t("填数、候选与擦除", "Numbers, notes and erasing"), listener::guide), 0);
        divider(page, 0);
        add(page, menu(R.drawable.ic_checkpoint, t("隐私说明", "Privacy"),
                t("查看本机保存的数据", "How your data is stored"), listener::privacy), 0);
    }

    private View menu(int icon, String title, String subtitle, Runnable run) {
        LinearLayout item = row();
        item.setPadding(0, dp(17), 0, dp(17));
        item.addView(icon(icon, accent), dp(22), dp(22));
        LinearLayout caption = column();
        caption.setPadding(dp(14), 0, dp(10), 0);
        add(caption, bold(title, 16), 0);
        add(caption, text(subtitle, 13, muted), 4);
        stretch(item, caption);
        item.addView(icon(R.drawable.ic_arrow_right, muted), dp(18), dp(18));
        item.setContentDescription(title + ", " + subtitle);
        item.setFocusable(true);
        item.setBackground(surface(Color.TRANSPARENT, false));
        item.setOnClickListener(v -> run.run());
        return item;
    }

    private LinearLayout navigation(int tab) {
        LinearLayout bar = row();
        int[] icons = {R.drawable.ic_home, R.drawable.ic_clock, R.drawable.ic_stats, R.drawable.ic_settings};
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            boolean selected = tab == i;
            LinearLayout target = column();
            target.setMinimumHeight(dp(56));
            target.setGravity(Gravity.CENTER);
            target.setFocusable(true);
            target.setBackground(surface(Color.TRANSPARENT, false));
            target.setContentDescription(tabs[i]);
            target.setSelected(selected);
            target.setOnClickListener(v -> listener.tab(index));
            LinearLayout label = row();
            int color = selected ? ink : muted;
            label.addView(icon(icons[i], color), dp(16), dp(16));
            TextView title = text(tabs[i], 14, color);
            title.setPadding(dp(4), 0, 0, 0);
            title.setMaxLines(1);
            title.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP);
            if (selected) title.setTypeface(Typeface.DEFAULT_BOLD);
            label.addView(title);
            target.addView(label, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            View underline = new View(getContext());
            underline.setBackgroundColor(selected ? tabUnderline : Color.TRANSPARENT);
            LayoutParams marker = new LayoutParams(dp(22), dp(2));
            marker.topMargin = dp(5);
            target.addView(underline, marker);
            stretch(bar, target);
        }
        return bar;
    }

    private ImageView icon(int id, int color) {
        ImageView image = new ImageView(getContext());
        image.setImageResource(id);
        image.setColorFilter(color);
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private Button action(String label, boolean filled, Runnable run) {
        Button button = new Button(getContext());
        button.setStateListAnimator(null);
        button.setBackgroundTintList(null);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(17);
        button.setTextColor(filled ? onPrimary : ink);
        button.setMinWidth(0);
        button.setMinHeight(dp(52));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setBackground(surface(filled ? primary : paper, !filled));
        button.setOnClickListener(v -> run.run());
        return button;
    }

    private RippleDrawable surface(int background, boolean border) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(6));
        shape.setColor(background);
        if (border) shape.setStroke(dp(1), muted);
        return new RippleDrawable(ColorStateList.valueOf(0x4487ac70), shape, new ColorDrawable(Color.WHITE));
    }

    private void divider(LinearLayout parent, int gap) {
        View rule = new View(getContext());
        rule.setBackgroundColor(line);
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, 1);
        params.topMargin = dp(gap);
        parent.addView(rule, params);
    }

    private TextView heading(String label) { return bold(label, 24); }

    private TextView bold(String value, int size) {
        TextView title = text(value, size, ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        return title;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(VERTICAL);
        return box;
    }

    private LinearLayout row() {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private void add(LinearLayout parent, View view, int gap) {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(gap);
        parent.addView(view, params);
    }

    private static void stretch(LinearLayout parent, View child) {
        parent.addView(child, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private String t(String zh, String en) { return english ? en : zh; }

    static String time(long millis) {
        long seconds = millis / 1000;
        if (seconds < 3600) return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
        return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }
}
