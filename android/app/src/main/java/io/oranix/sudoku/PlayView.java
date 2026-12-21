package io.oranix.sudoku;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;

/** Native, offline board. Every cell and key is a distinct accessibility and keyboard target. */
public final class PlayView extends ScrollView {
    private final Game game;
    private final boolean dark, english, leftHand, coordinates, autoButton, topTools;
    private final Runnable onChanged, onHint;
    private boolean noteMode;
    private final Typeface digits;
    private final float density;
    private final int ink, muted, given, entered, selected, error, peers, same, wrong, accent;
    private final int[] icons = {R.drawable.ic_undo, R.drawable.ic_redo, R.drawable.ic_erase,
            R.drawable.ic_help, R.drawable.ic_settings, R.drawable.ic_pencil};
    private final Cell[] cells;
    private final boolean[] selectedCells;
    private int selectionCount;
    private final NumberKey[] keys;
    private final TextView[] tools = new TextView[6];
    private final TextView gestureHint;
    private final Surface surface;
    private int viewportHeight;
    private int highlight;
    private enum Gesture { TAP, NOTE, CROSS, CLEAR, CANCEL }

    public PlayView(Context context, Game game, boolean dark, boolean english, boolean leftHand,
                    boolean coordinates, Runnable onChanged, Runnable openSettings, Runnable onHint) {
        super(context);
        this.game = game;
        cells = new Cell[game.size * game.size];
        selectedCells = new boolean[cells.length];
        keys = new NumberKey[game.size];
        autoButton = context.getSharedPreferences("paper", Context.MODE_PRIVATE).getBoolean("autoButton", true);
        topTools = context.getSharedPreferences("paper", Context.MODE_PRIVATE).getBoolean("topTools", false);
        this.onHint = onHint;
        this.dark = dark;
        this.english = english;
        this.leftHand = leftHand;
        this.coordinates = coordinates;
        this.onChanged = onChanged;
        density = getResources().getDisplayMetrics().density;
        digits = Typeface.createFromAsset(context.getAssets(), "fonts/SourceSerif4-Regular.ttf");
        ink = dark ? 0xfff4f3e8 : 0xff153e39;
        muted = dark ? 0xffaac0b4 : 0xff5e716b;
        given = dark ? 0xff1a302a : 0xfffffef8;
        entered = dark ? 0xff99d5bb : 0xff12685f;
        selected = dark ? 0xff2f503e : 0xffd9e8b7;
        peers = dark ? 0xff243e33 : 0xffeaf1e5;
        same = dark ? 0xff314b3d : 0xffd5e8de;
        error = dark ? 0xffffafa3 : 0xffa3322d;
        wrong = dark ? 0xff5b302c : 0xfff8deda;
        accent = dark ? 0xffc4de85 : 0xff16796f;
        setBackgroundColor(dark ? 0xff142723 : 0xfff8f7f1);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setFocusableInTouchMode(true);
        setFocusedByDefault(true);
        surface = new Surface(context);
        addView(surface, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < cells.length; i++) surface.addView(cells[i] = new Cell(context, i));
        String[] names = english ? new String[]{"Undo", "Redo", "Erase", "Hint", "Settings", "Auto"}
                : new String[]{"撤销", "重做", "擦除", "提示", "设置", "候选"};
        if (!autoButton) names[5] = english ? "Notes" : "笔记";
        Runnable[] actions = {game::undo, game::redo, game::erase, onHint, openSettings, game::autoNotes};
        for (int i = 0; i < tools.length; i++) {
            TextView button = tools[i] = new TextView(context);
            int tint = dark ? 0xffbad0c0 : 0xff45675b;
            button.setCompoundDrawables(null, toolIcon(icons[i], tint), null, null);
            button.setCompoundDrawablePadding(dp(3));
            button.setGravity(Gravity.CENTER);
            button.setText(names[i]);
            button.setTextColor(tint);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            button.setAutoSizeTextTypeUniformWithConfiguration(8, 11, 1, TypedValue.COMPLEX_UNIT_SP);
            button.setMaxLines(1);
            button.setFocusable(true);
            button.setBackground(new RippleDrawable(ColorStateList.valueOf(same), null, new ColorDrawable(-1)));
            int index = i;
            button.setOnClickListener(v -> {
                if (index == 2 && exitMultiSelect()) return;
                if (index == 4) {
                    openSettings.run();
                } else if (index == 3) {
                    exitMultiSelect();
                    onHint.run();
                } else if (index == 5 && (!autoButton || noteMode)) {
                    toggleNotes();
                } else if (!game.complete()) {
                    actions[index].run();
                    afterInput();
                }
            });
            surface.addView(button);
        }
        for (int i = 0; i < keys.length; i++) surface.addView(keys[i] = new NumberKey(context, i + 1));
        gestureHint = new TextView(context);
        gestureHint.setTextColor(ink);
        gestureHint.setGravity(Gravity.CENTER);
        gestureHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        gestureHint.setVisibility(INVISIBLE);
        gestureHint.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        surface.addView(gestureHint);
        refresh();
    }

    private int dp(int value) { return Math.round(value * density); }

    private Drawable toolIcon(int resource, int tint) {
        Drawable icon = getContext().getDrawable(resource).mutate();
        icon.setTint(tint);
        icon.setBounds(0, 0, dp(21), dp(21));
        return icon;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        viewportHeight = MeasureSpec.getSize(heightSpec);
        super.onMeasure(widthSpec, heightSpec);
    }

    public void refresh() {
        int s = game.selected;
        boolean active = !game.complete();
        boolean editable = s >= 0 && !game.given(s);
        boolean content = editable && (game.value(s) | game.notes(s) | game.crossed(s)) != 0;
        boolean[] enabled = {active && game.canUndo(), active && game.canRedo(), active && (selectionCount > 0 || content),
                active, true, active};
        for (int i = 0; i < tools.length; i++) {
            tools[i].setEnabled(enabled[i]);
            tools[i].setAlpha(enabled[i] ? 1 : 0.4f);
        }
        updateSelectionTool();
        for (Cell cell : cells) cell.update(active);
        for (NumberKey key : keys) key.update(active);
        surface.invalidate();
    }

    private void toggleNotes() {
        noteMode = !noteMode;
        tools[5].setSelected(noteMode);
        tools[5].setText(noteMode ? (english ? "Notes on" : "笔记开")
                : autoButton ? (english ? "Auto" : "候选") : (english ? "Notes" : "笔记"));
        tools[5].setTextColor(noteMode ? accent : dark ? 0xffbad0c0 : 0xff45675b);
        Toast.makeText(getContext(), noteMode ? (english ? "Notes on" : "笔记模式已开启")
                : (english ? "Notes off" : "笔记模式已关闭"), Toast.LENGTH_SHORT).show();
    }

    private void afterInput() {
        highlight = 0;
        refresh();
        onChanged.run();
    }

    // Reuse the erase slot so that long-pressing never shifts the board under the finger.
    private void updateSelectionTool() {
        TextView button = tools[2];
        boolean multi = selectionCount > 0;
        if (button.isSelected() != multi) {
            button.setSelected(multi);
            int color = multi ? accent : dark ? 0xffbad0c0 : 0xff45675b;
            button.setTextColor(color);
            button.setCompoundDrawables(null, toolIcon(multi ? R.drawable.ic_close : icons[2], color), null, null);
            if (!multi) {
                button.setText(english ? "Erase" : "擦除");
                button.setContentDescription(null);
            }
        }
        if (multi) {
            button.setText((english ? "Exit (" : "退出(") + selectionCount + ")");
            button.setContentDescription(english ? selectionCount + " selected, exit multi-select"
                    : "已选 " + selectionCount + " 格，退出多选");
        }
    }

    public boolean exitMultiSelect() {
        if (selectionCount == 0) return false;
        Arrays.fill(selectedCells, false);
        selectionCount = 0;
        refresh();
        return true;
    }

    private void beginSelection(int index) {
        Arrays.fill(selectedCells, false);
        selectedCells[index] = true;
        selectionCount = 1;
        game.selected = index;
        highlight = 0;
        refresh();
    }

    private void select(int index) {
        if (game.complete()) return;
        if (isInTouchMode()) requestFocus();
        if (selectionCount > 0) {
            if (game.given(index)) return;
            if (selectedCells[index] && selectionCount == 1) {
                exitMultiSelect();
                return;
            }
            selectedCells[index] = !selectedCells[index];
            selectionCount += selectedCells[index] ? 1 : -1;
        }
        game.selected = index;
        afterInput();
    }

    private void input(int digit, Gesture gesture) {
        if (game.complete() || digit < 1 || digit > game.size || gesture == Gesture.CANCEL) return;
        if (selectionCount > 0) {
            // Tapping is a pencil gesture in multi-select, never a bulk fill.
            game.markMany(selectedCells, digit, gesture == Gesture.CLEAR ? 0 : gesture == Gesture.CROSS ? 2 : 1);
            afterInput();
            return;
        }
        if (game.selected < 0 || game.given(game.selected)) {
            if (gesture == Gesture.TAP) {
                highlight = highlight == digit ? 0 : digit;
                refresh();
            }
            return;
        }
        switch (gesture) {
            case TAP:
                if (noteMode) game.note(digit);
                else game.put(digit);
                break;
            case NOTE: game.note(digit); break;
            case CROSS: game.cross(digit); break;
            case CLEAR: game.clearNote(digit); break;
            default: return;
        }
        afterInput();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (game.complete() || event.isAltPressed() || event.isMetaPressed()) {
            return super.dispatchKeyEvent(event);
        }
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_ESCAPE && event.getAction() == KeyEvent.ACTION_DOWN && exitMultiSelect()) return true;
        boolean arrow = code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_RIGHT;
        int digit = code >= KeyEvent.KEYCODE_1 && code <= KeyEvent.KEYCODE_9
                ? code - KeyEvent.KEYCODE_1 + 1
                : code >= KeyEvent.KEYCODE_NUMPAD_1 && code <= KeyEvent.KEYCODE_NUMPAD_9
                        ? code - KeyEvent.KEYCODE_NUMPAD_1 + 1 : 0;
        boolean erase = code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_FORWARD_DEL
                || code == KeyEvent.KEYCODE_0 || code == KeyEvent.KEYCODE_NUMPAD_0;
        boolean notes = code == KeyEvent.KEYCODE_N || code == KeyEvent.KEYCODE_TAB;
        boolean hint = code == KeyEvent.KEYCODE_H;
        if (!arrow && !erase && !notes && !hint && digit == 0 && code != KeyEvent.KEYCODE_Z && code != KeyEvent.KEYCODE_Y) {
            return super.dispatchKeyEvent(event);
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN || (!arrow && event.getRepeatCount() != 0)) return true;
        if (arrow) {
            exitMultiSelect();
            int i = game.selected;
            int size = game.size;
            if (i < 0) i = (size / 2) * (size + 1);
            else {
                int row = i / size, col = i % size;
                if (code == KeyEvent.KEYCODE_DPAD_UP) row = Math.max(0, row - 1);
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) row = Math.min(size - 1, row + 1);
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) col = Math.max(0, col - 1);
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) col = Math.min(size - 1, col + 1);
                i = row * size + col;
            }
            cells[i].requestFocus();
            select(i);
        } else if (notes) {
            toggleNotes();
        } else if (hint) {
            exitMultiSelect();
            onHint.run();
        } else if (digit != 0) {
            input(digit, event.isShiftPressed() ? Gesture.NOTE : Gesture.TAP);
        } else {
            if (erase && exitMultiSelect()) return true;
            if (erase) game.erase();
            else if (code == KeyEvent.KEYCODE_Y || event.isShiftPressed()) game.redo();
            else game.undo();
            afterInput();
        }
        return true;
    }

    private final class Surface extends ViewGroup {
        private final Paint lines = new Paint(Paint.ANTI_ALIAS_FLAG);
        private PlayLayout layout;

        Surface(Context context) {
            super(context);
            lines.setTextAlign(Paint.Align.CENTER);
            setMotionEventSplittingEnabled(false);
            setOnClickListener(v -> exitMultiSelect());
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            layout = new PlayLayout(width, viewportHeight, density, leftHand, coordinates, game.size, topTools);
            setMeasuredDimension(width, layout.height);
            position(false);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { position(true); }

        private void position(boolean placing) {
            PlayLayout p = layout;
            for (int i = 0; i < cells.length; i++) {
                int col = i % game.size, row = i / game.size;
                fit(cells[i], p.boardX + p.cellEdge(col), p.boardY + p.cellEdge(row),
                        p.cellEdge(col + 1) - p.cellEdge(col), p.cellEdge(row + 1) - p.cellEdge(row), placing);
            }
            for (int i = 0; i < tools.length; i++) {
                int col = i % p.toolColumns, row = i / p.toolColumns;
                int toolHeight = p.toolRowEdge(row + 1) - p.toolRowEdge(row);
                if (!placing) {
                    int inset = Math.max(0, (toolHeight - dp(42)) / 2);
                    tools[i].setPadding(0, inset, 0, inset);
                }
                fit(tools[i], p.toolsX + p.toolEdge(col), p.toolsY + p.toolRowEdge(row),
                        p.toolEdge(col + 1) - p.toolEdge(col), toolHeight, placing);
            }
            for (int i = 0; i < keys.length; i++) {
                fit(keys[i], p.padX + i % p.keyColumns * (p.keySize + p.keyGap),
                        p.padY + i / p.keyColumns * (p.keyHeight + p.keyGap), p.keySize, p.keyHeight, placing);
            }
            fit(gestureHint, p.toolsX, p.toolsY + (p.toolsHeight - dp(48)) / 2,
                    p.toolsWidth, dp(48), placing);
        }

        private void fit(View view, int x, int y, int width, int height, boolean placing) {
            if (placing) view.layout(x, y, x + width, y + height);
            else view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            PlayLayout p = layout;
            int left = p.boardX, top = p.boardY, n = p.boardSize;
            drawGrid(canvas, lines, game, left, top, n, dark ? 0xff426052 : 0xffc3cfc5,
                    dark ? 0xffa2b9aa : 0xff58776d, Math.max(1, density * 0.5f), density * 1.15f);
            if (coordinates) {
                lines.setColor(muted);
                lines.setTextSize(Math.min(dp(11), n / 13f));
                float baseline = -(lines.ascent() + lines.descent()) / 2;
                for (int i = 0; i < game.size; i++) {
                    float center = (p.cellEdge(i) + p.cellEdge(i + 1)) / 2f;
                    String label = Integer.toString(i + 1);
                    canvas.drawText(label, left + center, top - p.gutter / 2f + baseline, lines);
                    canvas.drawText(label, left - p.gutter / 2f, top + center + baseline, lines);
                }
            }
        }
    }

    /** Shared by the live board, home preview and timeline. Only real region boundaries are bold. */
    static void drawGrid(Canvas canvas, Paint pen, Game game, int x, int y, int side,
                         int minorColor, int majorColor, float minorWidth, float majorWidth) {
        int n = game.size;
        float unit = side / (float) n;
        pen.setStrokeWidth(minorWidth);
        pen.setColor(minorColor);
        for (int i = 1; i < n; i++) {
            int offset = Math.round(i * unit);
            canvas.drawLine(x + offset, y, x + offset, y + side, pen);
            canvas.drawLine(x, y + offset, x + side, y + offset, pen);
        }
        Paint.Align align = pen.getTextAlign();
        float savedSize = pen.getTextSize();
        for (int i = 0; i < n * n; i++) {
            int row = i / n, col = i % n;
            int l = x + Math.round(col * unit), r = x + Math.round((col + 1) * unit);
            int t = y + Math.round(row * unit), b = y + Math.round((row + 1) * unit);
            pen.setColor(majorColor);
            pen.setStrokeWidth(majorWidth);
            if (col > 0 && game.region(i) != game.region(i - 1)) canvas.drawLine(l, t, l, b, pen);
            if (row > 0 && game.region(i) != game.region(i - n)) canvas.drawLine(l, t, r, t, pen);
            if (game.variant == 1 && (row == col || row + col == n - 1)) {
                pen.setAlpha(38);
                canvas.drawRect(l, t, r, b, pen);
            }
            if (game.variant == 3) {
                int id = game.cage(i);
                boolean left = col == 0 || game.cage(i - 1) != id;
                boolean right = col == n - 1 || game.cage(i + 1) != id;
                boolean top = row == 0 || game.cage(i - n) != id;
                boolean bottom = row == n - 1 || game.cage(i + n) != id;
                float inset = unit * 0.065f;
                float x1 = left ? l + inset : l, x2 = right ? r - inset : r;
                float y1 = top ? t + inset : t, y2 = bottom ? b - inset : b;
                pen.setStrokeWidth(Math.max(1f, unit * 0.016f));
                pen.setAlpha(205);
                if (top) dashed(canvas, pen, x1, y1, x2, y1);
                if (bottom) dashed(canvas, pen, x1, y2, x2, y2);
                if (left) dashed(canvas, pen, x1, y1, x1, y2);
                if (right) dashed(canvas, pen, x2, y1, x2, y2);
                if (game.cageStart(i)) {
                    pen.setColor(majorColor);
                    pen.setTextAlign(Paint.Align.LEFT);
                    pen.setTextSize(unit * 0.235f);
                    canvas.drawText(Integer.toString(game.cageSum(i)), l + unit * 0.10f, t + unit * 0.265f, pen);
                }
            }
        }
        pen.setColor(majorColor);
        pen.setTextSize(savedSize);
        pen.setTextAlign(align);
        pen.setStrokeWidth(majorWidth * 1.3f);
        pen.setStyle(Paint.Style.STROKE);
        canvas.drawRect(x, y, x + side, y + side, pen);
        pen.setStyle(Paint.Style.FILL);
    }

    private static void dashed(Canvas canvas, Paint pen, float x1, float y1, float x2, float y2) {
        float dx = (x2 - x1) / 9f, dy = (y2 - y1) / 9f;
        for (int part = 0; part < 9; part += 2) {
            canvas.drawLine(x1 + part * dx, y1 + part * dy, x1 + (part + 1) * dx, y1 + (part + 1) * dy, pen);
        }
    }

    private static final String[] LABELS = {"", "1", "2", "3", "4", "5", "6", "7", "8", "9"};

    private final class Cell extends View {
        private final int index;
        private final Paint numbers = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint notes = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastValue = -1, selectedDigit;
        private boolean touching, dragging;
        private float lastX, lastY;

        Cell(Context context, int index) {
            super(context);
            this.index = index;
            numbers.setTypeface(digits);
            numbers.setFontFeatureSettings("'lnum' 1, 'tnum' 1");
            numbers.setTextAlign(Paint.Align.CENTER);
            notes.setTextAlign(Paint.Align.CENTER);
            setFocusable(true);
            setOnClickListener(v -> select(index));
            if (!game.given(index)) setOnLongClickListener(v -> {
                if (game.complete()) return false;
                // TalkBack can start a selection without a pointer, then toggle cells by tapping.
                if (touching) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                beginSelection(index);
                return true;
            });
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                touching = true;
                lastX = event.getX();
                lastY = event.getY();
            } else if (action == MotionEvent.ACTION_MOVE && !dragging && touching
                    && !pointInside(event.getX(), event.getY())) {
                cancelLongPress();
                if (event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE && isLongClickable()) {
                    setPressed(false);
                    performLongClick();
                }
            }
            if (dragging && selectionCount > 0 && (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)) {
                for (int i = 0; i < event.getHistorySize(); i++) {
                    extendSelection(event.getHistoricalX(i), event.getHistoricalY(i));
                }
                extendSelection(event.getX(), event.getY());
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                touching = false;
                if (dragging) {
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    if (selectionCount == 1) exitMultiSelect();
                    setPressed(false);
                }
            }
            // Leave ordinary clicks, system long-press timing and scroll cancellation to View.
            return super.onTouchEvent(event);
        }

        private boolean pointInside(float x, float y) {
            return x >= 0 && y >= 0 && x < getWidth() && y < getHeight();
        }

        private void extendSelection(float x, float y) {
            PlayLayout p = surface.layout;
            float dx = x - lastX, dy = y - lastY;
            // Sample at half-cell intervals so fast movements do not skip cells between events.
            int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) * 2 * game.size / p.boardSize));
            int before = selectionCount;
            for (int i = 1; i <= steps; i++) {
                float bx = getLeft() - p.boardX + lastX + dx * i / steps;
                float by = getTop() - p.boardY + lastY + dy * i / steps;
                if (bx < 0 || by < 0 || bx >= p.boardSize || by >= p.boardSize) continue;
                int col = (int) (((int) bx + 0.5f) * game.size / p.boardSize);
                int row = (int) (((int) by + 0.5f) * game.size / p.boardSize);
                int target = row * game.size + col;
                if (selectedCells[target] || game.given(target)) continue;
                selectedCells[target] = true;
                selectionCount++;
                cells[target].update(true);
            }
            lastX = x;
            lastY = y;
            if (before != selectionCount) updateSelectionTool();
        }

        void update(boolean active) {
            int s = selectionCount > 0 ? -1 : game.selected;
            int value = game.value(index);
            selectedDigit = highlight != 0 ? highlight : (s < 0 ? 0 : game.value(s));
            boolean peer = s >= 0 && game.peers(index, s);
            setSelected(selectedCells[index] || s == index);
            setEnabled(active);
            int color = isSelected() ? selected : game.flagged(index) ? wrong
                    : value != 0 && value == selectedDigit ? same : peer ? peers : given;
            setBackgroundColor(color);
            if (lastValue >= 0 && value != lastValue && value != 0 && !game.given(index)) {
                animate().cancel();
                setAlpha(0.84f);
                animate().alpha(1f).setDuration(90).start();
            }
            lastValue = value;
            invalidate();
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            int row = index / game.size + 1, column = index % game.size + 1;
            StringBuilder label = new StringBuilder(english ? "Row " + row + ", column " + column + ", "
                    : "第" + row + "行第" + column + "列，");
            int value = game.value(index);
            if (value != 0) {
                label.append(value);
                if (game.given(index)) label.append(english ? ", clue" : "，题目数字");
                if (game.flagged(index)) label.append(english ? ", incorrect" : "，错误");
            } else {
                label.append(english ? "blank" : "空格");
                describeNotes(label, game.notes(index), english ? ", candidates" : "，候选");
                describeNotes(label, game.crossed(index), english ? ", crossed out" : "，划除");
            }
            if (game.variant == 1 && (row == column || row + column == game.size + 1)) {
                label.append(english ? ", diagonal" : "，对角线");
            } else if (game.variant == 2) {
                label.append(english ? ", region " : "，宫 ").append(game.region(index) + 1);
            } else if (game.variant == 3) {
                label.append(english ? ", cage " : "，笼 ").append(game.cage(index) + 1);
                label.append(english ? ", sum " : "，和 ").append(game.cageSum(index));
            }
            info.setContentDescription(label);
        }

        private void describeNotes(StringBuilder text, int mask, String label) {
            if (mask == 0) return;
            text.append(label);
            for (int d = 1; d <= game.size; d++) if ((mask & (1 << d)) != 0) text.append(' ').append(d);
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            int value = game.value(index);
            boolean killer = game.variant == 3;
            float header = killer && game.cageStart(index) ? height * 0.21f : 0;
            if (value != 0) {
                numbers.setColor(game.flagged(index) ? error : game.given(index) ? ink : entered);
                numbers.setTextSize(Math.min(dp(game.size == 9 ? 33 : 42),
                        Math.min(width, height) * (killer ? 0.515f : 0.585f)));
                canvas.drawText(LABELS[value], width / 2f, (height + header) / 2 + numbers.getTextSize() * 0.336f, numbers);
            } else {
                int marks = game.notes(index), crossed = game.crossed(index);
                int columns = game.size == 4 ? 2 : 3, rows = game.size / columns;
                float inset = killer ? width * 0.075f : 0;
                float slotX = (width - 2 * inset) / columns;
                float slotY = (height - 2 * inset - header) / rows;
                float slot = Math.min(slotX, slotY);
                notes.setTextSize(Math.min(dp(game.size == 9 ? 14 : 18), slot * 0.78f));
                float baseline = -(notes.ascent() + notes.descent()) * 0.5f;
                for (int d = 1; d <= game.size; d++) {
                    if (((marks | crossed) & (1 << d)) == 0) continue;
                    float x = inset + ((d - 1) % columns + 0.5f) * slotX;
                    float y = inset + header + ((d - 1) / columns + 0.5f) * slotY;
                    boolean eliminated = (crossed & (1 << d)) != 0;
                    if (d == selectedDigit && !eliminated) {
                        notes.setColor(dark ? 0xff3c5742 : 0xffd5e8de);
                        canvas.drawCircle(x, y, slot * 0.49f, notes);
                    }
                    notes.setColor(d == selectedDigit && !eliminated ? accent : muted);
                    notes.setStrikeThruText(eliminated);
                    canvas.drawText(LABELS[d], x, y + baseline, notes);
                }
            }
            if (selectedCells[index] || (isFocused() && !isInTouchMode())) {
                notes.setStyle(Paint.Style.STROKE);
                notes.setStrokeWidth(dp(2));
                notes.setColor(accent);
                canvas.drawRect(dp(2), dp(2), width - dp(2), height - dp(2), notes);
                notes.setStyle(Paint.Style.FILL);
            }
        }
    }

    private String gestureText(Gesture gesture) {
        switch (gesture) {
            case NOTE: return english ? "Note" : "添加笔记";
            case CROSS: return english ? "Cross out" : "划除候选";
            case CLEAR: return english ? "Clear note" : "擦除笔记";
            case CANCEL: return english ? "Cancel" : "取消";
            default: return "";
        }
    }

    private int gestureColor(Gesture gesture) {
        switch (gesture) {
            case NOTE: return dark ? 0xff294c40 : 0xffdfeddf;
            case CROSS: return dark ? 0xff493e2b : 0xffefe5d5;
            case CLEAR: case CANCEL: return dark ? 0xff2c3c33 : 0xffeeede5;
            default: return peers;
        }
    }

    private void showGesture(Gesture gesture) {
        boolean showing = gesture != Gesture.TAP;
        for (TextView button : tools) button.setVisibility(showing ? INVISIBLE : VISIBLE);
        gestureHint.setVisibility(showing ? VISIBLE : INVISIBLE);
        if (showing) {
            GradientDrawable paper = new GradientDrawable();
            paper.setColor(gestureColor(gesture));
            paper.setCornerRadius(dp(4));
            gestureHint.setBackground(paper);
            gestureHint.setText(gestureText(gesture));
        }
    }

    private final class NumberKey extends View {
        private final int NOTE_ACTION = R.drawable.ic_arrow_up;
        private final int CROSS_ACTION = R.drawable.ic_arrow_right;
        private final int CLEAR_ACTION = R.drawable.ic_arrow_left;
        private final int digit;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX, downY;
        private Gesture gesture = Gesture.TAP;
        private int remaining;

        NumberKey(Context context, int digit) {
            super(context);
            this.digit = digit;
            setFocusable(true);
            setOnClickListener(v -> input(digit, Gesture.TAP));
        }

        void update(boolean active) {
            remaining = game.remaining(digit);
            setEnabled(active);
            setContentDescription(english ? digit + ", " + remaining + " remaining"
                    : digit + "，还剩" + remaining + "个");
            invalidate();
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(NOTE_ACTION, gestureText(Gesture.NOTE)));
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(CROSS_ACTION, gestureText(Gesture.CROSS)));
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(CLEAR_ACTION, gestureText(Gesture.CLEAR)));
        }

        @Override public boolean performAccessibilityAction(int action, Bundle args) {
            if (action == NOTE_ACTION) input(digit, Gesture.NOTE);
            else if (action == CROSS_ACTION) input(digit, Gesture.CROSS);
            else if (action == CLEAR_ACTION) input(digit, Gesture.CLEAR);
            else return super.performAccessibilityAction(action, args);
            return true;
        }

        private Gesture direction(MotionEvent event) {
            float dx = event.getX() - downX;
            float dy = event.getY() - downY;
            if (Math.hypot(dx, dy) < dp(16)) return Gesture.TAP;
            if (Math.abs(dy) > Math.abs(dx)) return dy < 0 ? Gesture.NOTE : Gesture.CANCEL;
            return dx > 0 ? Gesture.CROSS : Gesture.CLEAR;
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (!isEnabled()) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    downX = event.getX();
                    downY = event.getY();
                    setPressed(true);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    Gesture next = direction(event);
                    if (gesture != next) {
                        gesture = next;
                        showGesture(gesture);
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    Gesture action = direction(event);
                    release();
                    if (action == Gesture.TAP) performClick();
                    else input(digit, action);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    release();
                    return true;
                default: return true;
            }
        }

        private void release() {
            getParent().requestDisallowInterceptTouchEvent(false);
            setPressed(false);
            gesture = Gesture.TAP;
            showGesture(gesture);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float width = getWidth(), height = getHeight();
            boolean smallPortrait = game.size != 9 && !surface.layout.split;
            float stroke = Math.max(1f, density * 0.65f);
            float edge = stroke + (smallPortrait ? dp(2) : 0);
            float radius = dp(3);
            boolean pressed = isPressed() || (isFocused() && !isInTouchMode());
            int paper = dark ? 0xff203b32 : 0xfffffef8;
            int faded = dark ? 0xff202f2a : 0xffe4e8de;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(pressed ? gestureColor(gesture) : remaining == 0 ? faded : paper);
            canvas.drawRoundRect(edge, edge, width - edge, height - edge, radius, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(pressed ? accent : dark ? 0xff486357 : 0xffd4ddd2);
            paint.setStrokeWidth(pressed ? density * 1.25f : stroke);
            canvas.drawRoundRect(edge, edge, width - edge, height - edge, radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(digits);
            paint.setFontFeatureSettings("'lnum' 1, 'tnum' 1");
            paint.setTextSize(smallPortrait ? dp(22) : Math.min(dp(34), Math.max(dp(20), width * 0.4f)));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(remaining == 0 ? muted : ink);
            canvas.drawText(LABELS[digit], width * 0.5f, height * 0.5f + paint.getTextSize() * 0.336f, paint);
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setTextSize(dp(10));
            paint.setColor(muted);
            canvas.drawText(Integer.toString(remaining), width - dp(smallPortrait ? 6 : 4),
                    height - dp(smallPortrait ? 7 : 5), paint);
        }
    }
}
