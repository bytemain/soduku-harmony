package io.oranix.sudoku;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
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
import android.view.Window;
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
        void importPuzzle(int difficulty);
        void resume(Game game);
        void settings();
        void guide();
        void privacy();
    }

    private static final int LIBRARY_LEVELS = 4;
    private static final int[] SIZES = {4, 6, 9};
    private final boolean english, dark;
    private final SharedPreferences preferences;
    private final Listener listener;
    private final int paper, boardPaper, ink, muted, line, accent, primary, onPrimary, tint, tabUnderline;
    private final Typeface digits;
    private final String[] levels, tabs, variants;
    private int difficulty, size, variant;
    private final Game[] samples;
    private Dialog chooser;

    public HomeView(Context context, int tab, Game game, List<Game> history, boolean dark,
                    boolean english, boolean leftHand, boolean coordinates, Listener listener) {
        super(context);
        this.dark = dark;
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
        levels = english ? new String[]{"Easy", "Medium", "Hard", "Expert", "Evil"}
                         : new String[]{"简单", "中等", "困难", "专家", "地狱"};
        variants = english ? new String[]{"Classic", "Diagonal", "Jigsaw", "Killer"}
                           : new String[]{"经典", "对角线", "锯齿", "杀手"};
        tabs = english ? new String[]{"Home", "History", "Stats", "Settings"}
                       : new String[]{"首页", "历史", "统计", "设置"};
        preferences = context.getSharedPreferences("paper", Context.MODE_PRIVATE);
        difficulty = preferences.getInt("newDifficulty", game == null ? 0 : game.difficulty);
        size = preferences.getInt("newSize", game == null ? 9 : game.size);
        variant = preferences.getInt("newVariant", game == null ? 0 : game.variant);
        samples = new Game[levels.length];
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
                default: home(content, game, history);
            }
        }
        pane.addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        divider(pane, 0);
        add(pane, navigation(tab), 0);
    }

    private void home(LinearLayout page, Game game, List<Game> history) {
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
            String status = game.isPractice() ? t("试验分支", "Practice") : t("正在进行", "Current puzzle");
            add(caption, text(status + " · " + boardName(game.size, game.variant), 14, muted), 0);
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
            sample.setClipToPadding(false);
            sample.setClipChildren(false);
            showSample(sample);
            add(page, sample, 24);
        }
        LinearLayout header = row();
        stretch(header, bold(t("新游戏", "New puzzle"), active ? 18 : 22));
        Button mode = disclosure("");
        updateMode(mode);
        mode.setOnClickListener(v -> boardOptions(mode, sample));
        header.addView(mode, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        add(page, header, active ? 16 : 20);
        add(page, text(t("选择难度", "Choose difficulty"), 14, muted), 6);
        LinearLayout choices = segments(levels, difficulty, level -> {
            difficulty = level;
            preferences.edit().putInt("newDifficulty", level).apply();
            if (sample.getChildCount() > 0) showSample(sample);
        });
        add(page, choices, 8);
        add(page, action(t("开始新游戏", "Start new puzzle"), !active, () -> listener.start(nextPuzzle())), 16);
        LinearLayout sources = row();
        Button library = disclosure(t("题库", "Puzzle library"));
        library.setOnClickListener(v -> openLibrary(history));
        Button importPuzzle = disclosure(t("导入题目", "Import puzzle"));
        importPuzzle.setOnClickListener(v -> listener.importPuzzle(difficulty));
        stretch(sources, library);
        stretch(sources, importPuzzle);
        add(page, sources, 6);
        if (!active) {
            divider(page, 8);
            add(page, menu(R.drawable.ic_help, t("手势指南", "Gesture guide"),
                    t("轻点填数，上滑记候选", "Tap to fill, swipe up to pencil in a note"), listener::guide), 0);
        }
    }

    private Game nextPuzzle() {
        Game previous = samples[difficulty];
        if (previous == null || previous.size != size || previous.variant != variant) {
            samples[difficulty] = Game.create(difficulty, size, variant);
        }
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
    }

    private LinearLayout segments(String[] labels, int selected, java.util.function.IntConsumer onSelect) {
        LinearLayout choices = row();
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            Button b = action(labels[i], false, () -> {
                selectSegment(choices, index);
                onSelect.accept(index);
            });
            b.setPadding(dp(2), dp(5), dp(2), dp(5));
            b.setMinHeight(dp(48));
            b.setMaxLines(1);
            b.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, TypedValue.COMPLEX_UNIT_SP);
            stretch(choices, b);
        }
        selectSegment(choices, selected);
        return choices;
    }

    private void selectSegment(LinearLayout choices, int index) {
        for (int i = 0; i < choices.getChildCount(); i++) {
            Button button = (Button) choices.getChildAt(i);
            boolean selected = i == index;
            button.setSelected(selected);
            button.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
            button.setTextColor(selected ? ink : muted);
            button.setBackground(surface(selected ? tint : Color.TRANSPARENT, false));
        }
    }

    private String boardName(int side, int rule) {
        return variants[rule] + " " + side + "×" + side;
    }

    private Button disclosure(String label) {
        Button button = action(label, false, () -> {});
        button.setMinHeight(dp(48));
        button.setTextSize(15);
        button.setPadding(dp(6), dp(5), dp(6), dp(5));
        button.setTextColor(accent);
        button.setBackground(surface(Color.TRANSPARENT, false));
        android.graphics.drawable.Drawable arrow = getContext().getDrawable(R.drawable.ic_arrow_right).mutate();
        arrow.setTint(accent);
        arrow.setBounds(0, 0, dp(16), dp(16));
        button.setCompoundDrawablePadding(dp(4));
        button.setCompoundDrawables(null, null, arrow, null);
        return button;
    }

    private void updateMode(Button button) {
        button.setText(boardName(size, variant));
        button.setContentDescription(t("棋盘, ", "Board, ") + button.getText());
    }

    private void chooseBoard(int side, int rule, Button mode, LinearLayout sample) {
        chooser.dismiss();
        size = side;
        variant = rule;
        preferences.edit().putInt("newSize", size).putInt("newVariant", variant).apply();
        updateMode(mode);
        if (sample.getChildCount() > 0) showSample(sample);
    }

    private void boardOptions(Button mode, LinearLayout sample) {
        LinearLayout body = column();
        add(body, text(t("经典数独", "Classic Sudoku"), 14, muted), 4);
        String[] sizes = new String[SIZES.length];
        int selected = -1;
        for (int i = 0; i < SIZES.length; i++) {
            sizes[i] = SIZES[i] + "×" + SIZES[i];
            if (variant == 0 && size == SIZES[i]) selected = i;
        }
        add(body, segments(sizes, selected, i -> chooseBoard(SIZES[i], 0, mode, sample)), 6);
        add(body, text(t("变体数独 · 9×9", "Variants · 9×9"), 14, muted), 20);
        String[] tips = { "",
                t("两条对角线上也要分别填满 1 至 9。", "Both diagonals must also contain 1 to 9."),
                t("粗线划分出不规则宫格，每个宫都要填满 1 至 9。", "Fill each outlined region with 1 to 9."),
                t("每个虚线框内的数字不能重复，和等于左上角的数。",
                        "Each cage adds up to its marked total, with no repeated digits.") };
        for (int i = 1; i < variants.length; i++) {
            int rule = i;
            divider(body, 8);
            LinearLayout choice = column();
            choice.setPadding(dp(10), dp(10), dp(10), dp(10));
            choice.setBackground(surface(variant == rule ? tint : Color.TRANSPARENT, false));
            choice.setSelected(variant == rule);
            choice.setFocusable(true);
            choice.setContentDescription(variants[rule]);
            add(choice, bold(variants[i], 16), 0);
            add(choice, text(tips[i], 13, muted), 4);
            choice.setOnClickListener(v -> chooseBoard(9, rule, mode, sample));
            add(body, choice, 8);
        }
        showChooser(t("选择棋盘", "Choose a board"), body);
    }

    private void showChooser(String title, LinearLayout body) {
        Dialog sheet = new Dialog(getContext(), dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
        chooser = sheet;
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = column();
        panel.setPadding(dp(16), dp(10), dp(16), dp(10));
        panel.setBackgroundColor(paper);
        LinearLayout header = row();
        stretch(header, bold(title, 20));
        Button close = action(t("关闭", "Close"), false, sheet::dismiss);
        close.setTextSize(15);
        close.setMinHeight(dp(48));
        close.setTextColor(accent);
        close.setBackground(surface(Color.TRANSPARENT, false));
        header.addView(close);
        add(panel, header, 0);
        ScrollView scroll = new ScrollView(getContext());
        scroll.addView(body);
        panel.addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        sheet.setContentView(panel);
        sheet.setOnDismissListener(ignored -> { if (chooser == sheet) chooser = null; });
        sheet.getWindow().setBackgroundDrawable(new ColorDrawable(paper));
        sheet.setCanceledOnTouchOutside(true);
        sheet.show();
        sheet.getWindow().setLayout(Math.min(dp(448), getWidth() - dp(28)), LayoutParams.WRAP_CONTENT);
    }

    @Override protected void onDetachedFromWindow() {
        if (chooser != null) chooser.dismiss();
        super.onDetachedFromWindow();
    }

    private void openLibrary(List<Game> history) {
        LinearLayout body = column();
        int initial = difficulty < LIBRARY_LEVELS ? difficulty : 0;
        String[] labels = java.util.Arrays.copyOf(levels, LIBRARY_LEVELS);
        LinearLayout catalog = column();
        add(body, segments(labels, initial, i -> libraryLevel(catalog, i, history)), 4);
        add(body, catalog, 12);
        libraryLevel(catalog, initial, history);
        showChooser(t("题库", "Puzzle library"), body);
    }

    private void libraryLevel(LinearLayout catalog, int level, List<Game> history) {
        catalog.removeAllViews();
        int count = Puzzles.count(level);
        Game[] recent = new Game[count];
        boolean[] complete = new boolean[count];
        int solved = 0;
        for (Game game : history) {
            int i = game.libraryIndex;
            if (game.isPractice() || game.difficulty != level || i < 0 || i >= count) continue;
            if (recent[i] == null) recent[i] = game;
            if (!complete[i] && game.complete()) {
                solved++;
                complete[i] = true;
            }
        }
        String[] collections = english
                ? new String[]{"First steps", "Next steps", "Advanced", "Expert puzzles"}
                : new String[]{"入门精选", "进阶挑战", "高手之路", "专家难题"};
        LinearLayout title = row();
        stretch(title, bold(collections[level], 16));
        title.addView(text(solved + " / " + count + t(" 已完成", " solved"), 14, muted));
        add(catalog, title, 2);
        add(catalog, text(t("经典 9×9 · 选择题号开始或继续", "Classic 9×9 · Pick a puzzle to start or resume"), 13, muted), 6);
        int columns = getWidth() >= dp(352) ? 4 : 3;
        for (int base = 0; base < count; base += columns) {
            LinearLayout strip = row();
            for (int col = 0; col < columns; col++) {
                int index = base + col;
                if (index >= count) {
                    stretch(strip, new View(getContext()));
                    continue;
                }
                Game game = recent[index];
                String status = game == null ? t("未开始", "New") : game.complete() ? t("已完成", "Solved")
                        : game.progress() + "%";
                LinearLayout tile = column();
                tile.setMinimumHeight(dp(64));
                tile.setGravity(Gravity.CENTER);
                tile.setPadding(dp(1), dp(6), dp(1), dp(6));
                tile.setBackground(surface(game != null && game.complete() ? tint : boardPaper, false));
                TextView number = bold(String.valueOf(index + 1), 18);
                number.setTypeface(digits);
                tile.addView(number, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                tile.addView(text(status, 12, game == null ? muted : accent),
                        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                tile.setContentDescription(t("第 " + (index + 1) + " 题", "Puzzle " + (index + 1)) + ", " + status);
                tile.setFocusable(true);
                tile.setOnClickListener(v -> {
                    chooser.dismiss();
                    if (game == null) listener.start(Game.library(level, index));
                    else listener.resume(game);
                });
                LayoutParams params = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
                params.setMargins(dp(2), 0, dp(2), 0);
                strip.addView(tile, params);
            }
            add(catalog, strip, 6);
        }
    }

    // Draw a read-only thumbnail of the actual save rather than a second interactive board.
    private View preview(Game game) {
        return new View(getContext()) {
            private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                int side = game.size;
                float cell = getWidth() / (float) side;
                boolean killer = game.variant == 3;
                pen.setStyle(Paint.Style.FILL);
                pen.setTypeface(digits);
                pen.setTextAlign(Paint.Align.CENTER);
                pen.setTextSize(cell * (killer ? 0.58f : 0.76f));
                float offset = (pen.ascent() + pen.descent()) / 2;
                for (int i = 0; i < side * side; i++) {
                    if (game.value(i) == 0) continue;
                    pen.setColor(game.given(i) ? ink : accent);
                    canvas.drawText(Integer.toString(game.value(i)), (i % side + 0.5f) * cell,
                            (i / side + (killer ? 0.57f : 0.5f)) * cell - offset, pen);
                }
                PlayView.drawGrid(canvas, pen, game, 0, 0, getWidth(), line, muted, 1f, dp(1));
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
                item.title.setText((g.isPractice() ? t("试验分支", "Practice") : levels[g.difficulty])
                        + " · " + boardName(g.size, g.variant));
                item.progress.setText(g.complete() ? t("已完成", "Solved") : t("进度 ", "") + g.progress() + t("%", "% solved"));
                item.details.setText(time(g.elapsedMillis) + "  ·  " + t("检查点 ", "Checkpoints ") + g.steps().size()
                        + "  ·  " + t("提示 ", "Hints ") + g.hints);
                String source = g.libraryIndex == -1 ? "" : t("题库 第 " + (g.libraryIndex + 1) + " 题",
                        "Library #" + (g.libraryIndex + 1)) + "  ·  ";
                item.date.setText(source + date.format(new Date(g.startedAt)));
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
        // Tiny boards and variant puzzles have distinct records even at the same difficulty.
        int[] sides = {9, 6, 4, 9, 9, 9};
        int[] rules = {0, 0, 0, 1, 2, 3};
        int entries = sides.length * levels.length;
        int[] played = new int[entries], solved = new int[entries];
        long[] times = new long[entries], best = new long[entries];
        int complete = 0, total = 0;
        for (Game game : history) {
            if (game.isPractice()) continue;
            total++;
            int type = game.variant > 0 ? game.variant + 2 : game.size == 9 ? 0 : game.size == 6 ? 1 : 2;
            int level = type * levels.length + game.difficulty;
            played[level]++;
            if (!game.complete()) continue;
            complete++;
            if (solved[level] == 0 || game.elapsedMillis < best[level]) best[level] = game.elapsedMillis;
            solved[level]++;
            times[level] += game.elapsedMillis;
        }
        LinearLayout totals = row();
        metric(totals, String.valueOf(total), t("总局数", "Played"));
        metric(totals, String.valueOf(complete), t("已完成", "Solved"));
        metric(totals, total == 0 ? "—" : Math.round(100d * complete / total) + "%",
                t("完成率", "Solve rate"));
        add(page, totals, 24);
        if (total == 0) {
            add(page, text(t("完成一局，就能在这里看到用时和成绩。",
                    "Finish a puzzle to see your records here."), 15, muted), 28);
        }
        for (int type = 0; type < sides.length; type++) {
            boolean first = true;
            for (int level = 0; level < levels.length; level++) {
                int i = type * levels.length + level;
                if (played[i] == 0) continue;
                if (first) {
                    divider(page, 21);
                    add(page, bold(boardName(sides[type], rules[type]), 17), 17);
                    first = false;
                }
                LinearLayout line = row();
                stretch(line, text(levels[level], 15, ink));
                line.addView(text(solved[i] + " / " + played[i] + t(" 局完成", " solved"), 14, muted));
                add(page, line, 13);
                if (solved[i] > 0) {
                    add(page, text(t("最快 ", "Best ") + time(best[i]) + t("    平均 ", "    Average ")
                            + time(times[i] / solved[i]), 14, muted), 8);
                }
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
