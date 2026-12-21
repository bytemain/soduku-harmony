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

/** Native, offline board. Every cell and key is a distinct accessibility and keyboard target. */
public final class PlayView extends ScrollView {
    private final Game game;
    private final boolean dark, english, leftHand, coordinates;
    private final Runnable onChanged;
    private final Typeface digits;
    private final float density;
    private final int ink, muted, given, entered, selected, error, peers, same, wrong, accent;
    private final int[] icons = {R.drawable.ic_undo, R.drawable.ic_redo, R.drawable.ic_erase,
            R.drawable.ic_help, R.drawable.ic_settings, R.drawable.ic_pencil};
    private final Cell[] cells = new Cell[81];
    private final NumberKey[] keys = new NumberKey[9];
    private final TextView[] tools = new TextView[6];
    private final TextView gestureHint;
    private final Surface surface;
    private int viewportHeight;
    private int highlight;
    private enum Gesture { TAP, NOTE, CROSS, CLEAR, CANCEL }

    public PlayView(Context context, Game game, boolean dark, boolean english, boolean leftHand,
                    boolean coordinates, Runnable onChanged, Runnable openSettings) {
        super(context);
        this.game = game;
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
        Runnable[] actions = {game::undo, game::redo, game::erase, game::hint, openSettings, game::autoNotes};
        for (int i = 0; i < tools.length; i++) {
            TextView button = tools[i] = new TextView(context);
            int tint = dark ? 0xffbad0c0 : 0xff45675b;
            Drawable icon = context.getDrawable(icons[i]).mutate();
            icon.setTint(tint);
            icon.setBounds(0, 0, dp(21), dp(21));
            button.setCompoundDrawables(null, icon, null, null);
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
                if (index == 4) {
                    openSettings.run();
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

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        viewportHeight = MeasureSpec.getSize(heightSpec);
        super.onMeasure(widthSpec, heightSpec);
    }

    public void refresh() {
        int s = game.selected;
        boolean active = !game.complete();
        boolean editable = s >= 0 && !game.given(s);
        boolean content = editable && (game.value(s) | game.notes(s) | game.crossed(s)) != 0;
        boolean[] enabled = {active && game.canUndo(), active && game.canRedo(), active && content,
                active, true, active};
        for (int i = 0; i < tools.length; i++) {
            tools[i].setEnabled(enabled[i]);
            tools[i].setAlpha(enabled[i] ? 1 : 0.4f);
        }
        for (Cell cell : cells) cell.update(active);
        for (NumberKey key : keys) key.update(active);
        surface.invalidate();
    }

    private void afterInput() {
        highlight = 0;
        refresh();
        onChanged.run();
    }

    private void select(int index) {
        if (game.complete()) return;
        if (isInTouchMode()) requestFocus();
        game.selected = index;
        afterInput();
    }

    private void input(int digit, Gesture gesture) {
        if (game.complete() || gesture == Gesture.CANCEL) return;
        if (game.selected < 0 || game.given(game.selected)) {
            if (gesture == Gesture.TAP) {
                highlight = highlight == digit ? 0 : digit;
                refresh();
            }
            return;
        }
        switch (gesture) {
            case TAP: game.put(digit); break;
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
        boolean arrow = code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_RIGHT;
        int digit = code >= KeyEvent.KEYCODE_1 && code <= KeyEvent.KEYCODE_9
                ? code - KeyEvent.KEYCODE_1 + 1
                : code >= KeyEvent.KEYCODE_NUMPAD_1 && code <= KeyEvent.KEYCODE_NUMPAD_9
                        ? code - KeyEvent.KEYCODE_NUMPAD_1 + 1 : 0;
        boolean erase = code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_FORWARD_DEL
                || code == KeyEvent.KEYCODE_0 || code == KeyEvent.KEYCODE_NUMPAD_0;
        if (!arrow && !erase && digit == 0 && code != KeyEvent.KEYCODE_Z && code != KeyEvent.KEYCODE_Y) {
            return super.dispatchKeyEvent(event);
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN || (!arrow && event.getRepeatCount() != 0)) return true;
        if (arrow) {
            int i = game.selected;
            if (i < 0) i = 40;
            else {
                int row = i / 9, col = i % 9;
                if (code == KeyEvent.KEYCODE_DPAD_UP) row = Math.max(0, row - 1);
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) row = Math.min(8, row + 1);
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) col = Math.max(0, col - 1);
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) col = Math.min(8, col + 1);
                i = row * 9 + col;
            }
            cells[i].requestFocus();
            select(i);
        } else if (digit != 0) {
            input(digit, event.isShiftPressed() ? Gesture.NOTE : Gesture.TAP);
        } else {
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
        }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            layout = new PlayLayout(width, viewportHeight, density, leftHand, coordinates);
            setMeasuredDimension(width, layout.height);
            position(false);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { position(true); }

        private void position(boolean placing) {
            PlayLayout p = layout;
            for (int i = 0; i < cells.length; i++) {
                int col = i % 9, row = i / 9;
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
                int step = p.keySize + p.keyGap;
                fit(keys[i], p.padX + i % 3 * step, p.padY + i / 3 * step, p.keySize, p.keySize, placing);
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
            for (int i = 0; i <= 9; i++) {
                boolean strong = i % 3 == 0;
                lines.setColor(strong ? (dark ? 0xffa2b9aa : 0xff58776d) : (dark ? 0xff426052 : 0xffc3cfc5));
                lines.setStrokeWidth(Math.max(1, density * (strong ? (i == 0 || i == 9 ? 1.5f : 1.15f) : 0.5f)));
                int offset = p.cellEdge(i);
                canvas.drawLine(left + offset, top, left + offset, top + n, lines);
                canvas.drawLine(left, top + offset, left + n, top + offset, lines);
            }
            if (coordinates) {
                lines.setColor(muted);
                lines.setTextSize(Math.min(dp(11), n / 13f));
                float baseline = -(lines.ascent() + lines.descent()) / 2;
                for (int i = 0; i < 9; i++) {
                    float center = (p.cellEdge(i) + p.cellEdge(i + 1)) / 2f;
                    String label = Integer.toString(i + 1);
                    canvas.drawText(label, left + center, top - p.gutter / 2f + baseline, lines);
                    canvas.drawText(label, left - p.gutter / 2f, top + center + baseline, lines);
                }
            }
        }
    }

    private static final String[] LABELS = {"", "1", "2", "3", "4", "5", "6", "7", "8", "9"};

    private final class Cell extends View {
        private final int index;
        private final Paint numbers = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint notes = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastValue = -1, selectedDigit;

        Cell(Context context, int index) {
            super(context);
            this.index = index;
            numbers.setTypeface(digits);
            numbers.setFontFeatureSettings("'lnum' 1, 'tnum' 1");
            numbers.setTextAlign(Paint.Align.CENTER);
            notes.setTextAlign(Paint.Align.CENTER);
            setFocusable(true);
            setOnClickListener(v -> select(index));
        }

        void update(boolean active) {
            int s = game.selected;
            int value = game.value(index);
            selectedDigit = highlight != 0 ? highlight : (s < 0 ? 0 : game.value(s));
            boolean peer = s >= 0 && (index / 9 == s / 9 || index % 9 == s % 9 ||
                    (index / 27 == s / 27 && index % 9 / 3 == s % 9 / 3));
            setSelected(s == index);
            setEnabled(active);
            int color = isSelected() ? selected : game.wrong(index) ? wrong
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
            int row = index / 9 + 1, column = index % 9 + 1;
            StringBuilder label = new StringBuilder(english ? "Row " + row + ", column " + column + ", "
                    : "第" + row + "行第" + column + "列，");
            int value = game.value(index);
            if (value != 0) {
                label.append(value);
                if (game.given(index)) label.append(english ? ", clue" : "，题目数字");
                if (game.wrong(index)) label.append(english ? ", incorrect" : "，错误");
            } else {
                label.append(english ? "blank" : "空格");
                describeNotes(label, game.notes(index), english ? ", candidates" : "，候选");
                describeNotes(label, game.crossed(index), english ? ", crossed out" : "，划除");
            }
            info.setContentDescription(label);
        }

        private void describeNotes(StringBuilder text, int mask, String label) {
            if (mask == 0) return;
            text.append(label);
            for (int d = 1; d <= 9; d++) if ((mask & (1 << d)) != 0) text.append(' ').append(d);
        }

        @Override protected void onDraw(Canvas canvas) {
            int width = getWidth(), height = getHeight();
            int value = game.value(index);
            if (value != 0) {
                numbers.setColor(game.wrong(index) ? error : game.given(index) ? ink : entered);
                numbers.setTextSize(Math.min(dp(33), Math.min(width, height) * 0.585f));
                canvas.drawText(LABELS[value], width / 2f, height / 2f + numbers.getTextSize() * 0.336f, numbers);
            } else {
                int marks = game.notes(index), crossed = game.crossed(index);
                notes.setTextSize(Math.min(dp(14), Math.min(width, height) * 0.25f));
                float baseline = -(notes.ascent() + notes.descent()) * 0.5f;
                for (int d = 1; d <= 9; d++) {
                    if (((marks | crossed) & (1 << d)) == 0) continue;
                    float x = ((d - 1) % 3 + 0.5f) * width / 3f;
                    float y = ((d - 1) / 3 + 0.5f) * height / 3f;
                    boolean eliminated = (crossed & (1 << d)) != 0;
                    if (d == selectedDigit && !eliminated) {
                        notes.setColor(dark ? 0xff3c5742 : 0xffd5e8de);
                        canvas.drawCircle(x, y, Math.min(width, height) / 6f, notes);
                    }
                    notes.setColor(d == selectedDigit && !eliminated ? accent : muted);
                    notes.setStrikeThruText(eliminated);
                    canvas.drawText(LABELS[d], x, y + baseline, notes);
                }
            }
            if (isFocused() && !isInTouchMode()) {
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
            float edge = Math.max(1f, density * 0.65f);
            float radius = dp(3);
            boolean pressed = isPressed() || (isFocused() && !isInTouchMode());
            int paper = dark ? 0xff203b32 : 0xfffffef8;
            int faded = dark ? 0xff202f2a : 0xffe4e8de;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(pressed ? gestureColor(gesture) : remaining == 0 ? faded : paper);
            canvas.drawRoundRect(edge, edge, width - edge, height - edge, radius, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(pressed ? accent : dark ? 0xff486357 : 0xffd4ddd2);
            paint.setStrokeWidth(pressed ? density * 1.25f : edge);
            canvas.drawRoundRect(edge, edge, width - edge, height - edge, radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(digits);
            paint.setFontFeatureSettings("'lnum' 1, 'tnum' 1");
            paint.setTextSize(Math.min(dp(34), Math.max(dp(20), width * 0.4f)));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(remaining == 0 ? muted : ink);
            canvas.drawText(LABELS[digit], width * 0.5f, height * 0.5f + paint.getTextSize() * 0.336f, paint);
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setTextSize(dp(10));
            paint.setColor(muted);
            canvas.drawText(Integer.toString(remaining), width - dp(4), height - dp(5), paint);
        }
    }
}
