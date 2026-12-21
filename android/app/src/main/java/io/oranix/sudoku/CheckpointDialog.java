package io.oranix.sudoku;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Selection previews immutable snapshots. Only an explicit restore moves the live cursor. */
final class CheckpointDialog extends Dialog {
    private final Game game;
    private final List<Game.Step> steps;
    private final Runnable onChange;
    private final boolean english, completed;
    private final int paper, ink, muted, accent, selectedBg;
    private final List<Track> tracks = new ArrayList<>();
    private final int[] children;
    private final ListView list;
    private final TextView title, detail;
    private final Button apply;
    private final Preview board;
    private AlertDialog editor;
    private int selected, currentPosition;

    static Dialog show(Activity activity, Game game, boolean english, boolean dark,
                       Runnable onChange, Runnable onDismiss) {
        CheckpointDialog dialog = new CheckpointDialog(activity, game, english, dark, onChange);
        dialog.setOnDismissListener(ignored -> {
            if (dialog.editor != null) dialog.editor.dismiss();
            onDismiss.run();
        });
        dialog.show();
        dialog.list.setSelectionFromTop(dialog.currentPosition, dialog.dp(56));
        return dialog;
    }

    private CheckpointDialog(Activity activity, Game game, boolean english, boolean dark, Runnable change) {
        super(activity, dark ? android.R.style.Theme_Material_Dialog_Alert
                             : android.R.style.Theme_Material_Light_Dialog_Alert);
        this.game = game;
        this.steps = game.steps();
        this.english = english;
        this.onChange = change;
        completed = game.complete();
        paper = dark ? 0xff142723 : 0xfff8f7f1;
        ink = dark ? 0xfff4f3e8 : 0xff153e39;
        muted = dark ? 0xffaac0b4 : 0xff5e716b;
        accent = dark ? 0xffc4de85 : 0xff12685f;
        selectedBg = dark ? 0xff2f503e : 0xffe5efd4;
        children = new int[steps.size()];
        buildTracks();
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Configuration config = activity.getResources().getConfiguration();
        int width = Math.max(1, Math.min(680, config.screenWidthDp - 28));
        int height = Math.max(1, Math.min(660, config.screenHeightDp - 56));
        boolean wide = width >= 470 && width > height;

        LinearLayout sheet = box(false);
        sheet.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        sheet.setPadding(dp(12), dp(6), dp(12), dp(4));
        LinearLayout header = box(true);
        TextView heading = label(20, ink);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setText(t("检查点", "Checkpoints"));
        header.addView(heading, weight(true));
        list = new ListView(getContext());
        Button current = button(t("定位当前", "Current"));
        current.setOnClickListener(v -> {
            select(game.currentId());
            list.setSelectionFromTop(currentPosition, dp(56));
        });
        header.addView(current);
        sheet.addView(header, MATCH_PARENT, WRAP_CONTENT);

        LinearLayout middle = box(wide);
        LinearLayout preview = box(!wide);
        int side = Math.max(66, Math.min(wide ? 162 : 142,
                wide ? height - 160 : Math.min(width / 2 - 20, height / 4)));
        board = new Preview();
        preview.addView(board, dp(side), dp(side));
        LinearLayout info = box(false);
        info.setPadding(wide ? 0 : dp(12), dp(4), 0, dp(4));
        title = label(16, ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        detail = label(13, muted);
        detail.setMaxLines(wide ? 1 : 3);
        info.addView(title);
        info.addView(detail);
        if (wide) preview.addView(info, MATCH_PARENT, WRAP_CONTENT);
        else preview.addView(info, weight(true));
        preview.setPadding(0, dp(5), wide ? dp(10) : 0, dp(8));
        if (height < (wide ? 234 : 316) || width < 240) preview.setVisibility(View.GONE);
        middle.addView(preview, wide ? dp(188) : MATCH_PARENT, wide ? MATCH_PARENT : WRAP_CONTENT);

        list.setDivider(null);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return tracks.size(); }
            @Override public Track getItem(int position) { return tracks.get(position); }
            @Override public long getItemId(int position) { return getItem(position).id; }
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                StepRow row = recycled == null ? new StepRow() : (StepRow) recycled;
                row.bind(getItem(position));
                return row;
            }
        });
        list.setOnItemClickListener((parent, row, position, id) -> select(tracks.get(position).id));
        middle.addView(list, new LinearLayout.LayoutParams(wide ? 0 : MATCH_PARENT, wide ? MATCH_PARENT : 0, 1));
        sheet.addView(middle, weight(false));

        LinearLayout actions = box(true);
        Button close = button(t("关闭", "Close"));
        close.setOnClickListener(v -> dismiss());
        actions.addView(close, weight(true));
        apply = button("");
        apply.setOnClickListener(v -> {
            if (selected == game.currentId()) editName();
            else if (!completed && !game.complete()) {
                game.restore(selected);
                onChange.run();
                dismiss();
            }
        });
        actions.addView(apply, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.5f));
        sheet.addView(actions, MATCH_PARENT, WRAP_CONTENT);
        setContentView(sheet);
        getWindow().setBackgroundDrawable(new ColorDrawable(paper));
        getWindow().setLayout(dp(width), dp(height));
        setCanceledOnTouchOutside(true);
        select(game.currentId());
    }

    private void editName() {
        EditText input = new EditText(getContext());
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        input.setHint(t("例如，第二宫排除后", "For example, after the second box"));
        input.setText(steps.get(game.currentId()).label);
        input.setSelectAllOnFocus(true);
        editor = new AlertDialog.Builder(getContext())
                .setTitle(t("命名当前检查点", "Name current checkpoint"))
                .setView(input)
                .setNegativeButton(t("取消", "Cancel"), null)
                .setPositiveButton(t("保存", "Save"), (dialog, which) -> {
                    game.rename(input.getText().toString());
                    onChange.run();
                    select(game.currentId());
                }).show();
        editor.getWindow().setBackgroundDrawable(new ColorDrawable(paper));
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(accent);
        editor.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(accent);
    }

    private void select(int id) {
        selected = id;
        Game.Step step = steps.get(id);
        title.setText(step.label.isEmpty() ? stepName(id) : step.label);
        detail.setText(description(step));
        board.invalidate();
        list.invalidateViews();
        boolean here = id == game.currentId();
        apply.setVisibility(completed && !here ? View.GONE : View.VISIBLE);
        apply.setText(here ? t("命名当前步", "Name this step") : t("从这里继续", "Restore step"));
    }

    private String stepName(int id) {
        return id == 0 ? t("开局", "Start") : t("第 " + id + " 步", "Step " + id);
    }

    private String description(Game.Step step) {
        if (step.parent < 0) return t("初始盘面", "Original puzzle");
        Game.Step previous = steps.get(step.parent);
        int count = 0, cell = 0;
        for (int i = 0; i < game.size * game.size; i++) {
            if (step.value(i) != previous.value(i)) {
                int digit = step.value(i);
                return cellName(i) + (digit == 0 ? t("  擦除", "  Erased") : t("  填入 ", "  Entered ") + digit);
            }
            if (step.notes(i) != previous.notes(i) || step.crossed(i) != previous.crossed(i)) {
                count++;
                cell = i;
            }
        }
        return count == 1 ? cellName(cell) + t("  修改候选", "  Notes")
                          : t("修改 " + count + " 格候选", "Notes in " + count + " cells");
    }

    private String cellName(int cell) {
        int row = cell / game.size + 1, column = cell % game.size + 1;
        return t("第 " + row + " 行 " + column + " 列", "R" + row + " C" + column);
    }

    // A straight chain uses one rail. At forks, a child takes the next rail.
    // Bound the drawn width on deep trees and always show the exact fork source.
    private static final class Track {
        final int id, lane, parentLane, rails;
        final boolean fork, last;
        Track(int id, int lane, int parentLane, int rails, boolean fork, boolean last) {
            this.id = id;
            this.lane = lane;
            this.parentLane = parentLane;
            this.rails = rails;
            this.fork = fork;
            this.last = last;
        }
    }

    private void buildTracks() {
        int[] first = new int[steps.size()], next = new int[steps.size()];
        for (int id = steps.size() - 1; id > 0; id--) {
            int parent = steps.get(id).parent;
            children[parent]++;
            next[id] = first[parent];
            first[parent] = id;
        }
        ArrayDeque<Track> pending = new ArrayDeque<>();
        pending.push(new Track(0, 0, 0, 0, false, true));
        while (!pending.isEmpty()) {
            Track track = pending.pop();
            if (track.id == game.currentId()) currentPosition = tracks.size();
            tracks.add(track);
            int sibling = next[track.id];
            if (sibling > 0) pending.push(new Track(sibling, track.lane, track.parentLane, track.rails, true, next[sibling] == 0));
            int child = first[track.id];
            if (child == 0) continue;
            boolean fork = children[track.id] > 1;
            int rails = track.rails;
            if (!track.last) rails |= 1 << track.parentLane;
            int lane = Math.min(3, track.lane + (fork ? 1 : 0));
            pending.push(new Track(child, lane, track.lane, rails, fork, next[child] == 0));
        }
    }

    private final class StepRow extends LinearLayout {
        final TextView name = label(15, ink);
        final TextView summary = label(12, muted);
        final Rail rail = new Rail();
        StepRow() {
            super(CheckpointDialog.this.getContext());
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(56));
            addView(rail, dp(66), MATCH_PARENT);
            LinearLayout captions = box(false);
            captions.setPadding(0, dp(6), dp(6), dp(6));
            captions.addView(name);
            captions.addView(summary);
            addView(captions, weight(true));
        }

        void bind(Track track) {
            Game.Step step = steps.get(track.id);
            String caption = step.label.isEmpty() ? stepName(step.id) : "#" + step.id + "  " + step.label;
            boolean here = step.id == game.currentId();
            name.setText(here ? t("当前  ·  ", "Current  ·  ") + caption : caption);
            name.setTypeface(here ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            String fork = track.fork ? t("从 #", "From #") + step.parent + "  ·  " : "";
            summary.setText(fork + description(step));
            setBackgroundColor(selected == step.id ? selectedBg : Color.TRANSPARENT);
            setSelected(selected == step.id);
            rail.track = track;
            rail.invalidate();
        }
    }

    private final class Rail extends View {
        final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        Track track;
        Rail() { super(CheckpointDialog.this.getContext()); }
        private float x(int lane) { return dp(10 + 15 * lane); }
        @Override protected void onDraw(Canvas canvas) {
            float x = x(track.lane), y = getHeight() / 2f;
            pen.setStrokeWidth(dp(1));
            pen.setColor(muted);
            for (int i = 0; i <= 3; i++) {
                if ((track.rails & (1 << i)) != 0) canvas.drawLine(x(i), 0, x(i), getHeight(), pen);
            }
            if (track.fork) {
                float from = x(track.parentLane);
                canvas.drawLine(from, 0, from, track.last ? y : getHeight(), pen);
                canvas.drawLine(from, y, x, y, pen);
            } else if (track.id > 0) {
                canvas.drawLine(x, 0, x, y, pen);
            }
            if (children[track.id] > 0) canvas.drawLine(x, y, x, getHeight(), pen);
            pen.setColor(accent);
            canvas.drawCircle(x, y, dp(track.id == game.currentId() ? 6 : 4), pen);
            if (track.id != game.currentId() && steps.get(track.id).label.isEmpty()) {
                pen.setColor(track.id == selected ? selectedBg : paper);
                canvas.drawCircle(x, y, dp(2), pen);
            }
        }
    }

    private final class Preview extends View {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        Preview() {
            super(CheckpointDialog.this.getContext());
            pen.setTypeface(Typeface.createFromAsset(getContext().getAssets(), "fonts/SourceSerif4-Regular.ttf"));
            pen.setTextAlign(Paint.Align.CENTER);
        }
        @Override protected void onDraw(Canvas canvas) {
            Game.Step step = steps.get(selected);
            Game.Step prev = steps.get(Math.max(0, step.parent));
            int size = game.size;
            float unit = getWidth() / (float) size;
            int columns = size == 4 ? 2 : 3, rows = size / columns;
            pen.setStrokeWidth(1);
            for (int i = 0; i < size * size; i++) {
                float x = (i % size) * unit, y = (i / size) * unit;
                float header = game.variant == 3 && game.cageStart(i) ? unit * 0.21f : 0;
                if (step.value(i) != prev.value(i) || step.notes(i) != prev.notes(i)
                        || step.crossed(i) != prev.crossed(i)) {
                    pen.setColor(selectedBg);
                    canvas.drawRect(x, y, x + unit, y + unit, pen);
                }
                pen.setColor(game.given(i) ? ink : accent);
                if (step.value(i) != 0) {
                    pen.setTextSize(unit * (game.variant == 3 ? 0.52f : 0.76f));
                    canvas.drawText(String.valueOf(step.value(i)), x + unit / 2,
                            y + (unit + header) / 2 + pen.getTextSize() * 0.336f, pen);
                } else {
                    for (int n = 1; n <= size; n++) {
                        int bit = 1 << n;
                        if (((step.notes(i) | step.crossed(i)) & bit) == 0) continue;
                        float cx = x + ((n - 1) % columns + 0.5f) * unit / columns;
                        float cy = y + header + ((n - 1) / columns + 0.5f) * (unit - header) / rows;
                        if ((step.notes(i) & bit) != 0) canvas.drawCircle(cx, cy, unit / 13, pen);
                        else canvas.drawLine(cx - unit / 10, cy, cx + unit / 10, cy, pen);
                    }
                }
            }
            PlayView.drawGrid(canvas, pen, game, 0, 0, getWidth(), muted, muted, 1f, dp(1));
        }
    }

    private String t(String zh, String en) { return english ? en : zh; }
    private int dp(int n) { return Math.round(n * getContext().getResources().getDisplayMetrics().density); }
    private LinearLayout box(boolean horizontal) {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }
    private LinearLayout.LayoutParams weight(boolean horizontal) {
        return new LinearLayout.LayoutParams(horizontal ? 0 : MATCH_PARENT, horizontal ? WRAP_CONTENT : 0, 1);
    }
    private TextView label(int size, int color) {
        TextView label = new TextView(getContext());
        label.setTextSize(size);
        label.setTextColor(color);
        label.setMaxLines(1);
        label.setEllipsize(TextUtils.TruncateAt.END);
        return label;
    }
    private Button button(String text) {
        Button button = new Button(getContext(), null, android.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setTextColor(accent);
        button.setMinHeight(dp(48));
        button.setAllCaps(false);
        button.setMaxLines(1);
        button.setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, TypedValue.COMPLEX_UNIT_SP);
        return button;
    }
}
