package io.oranix.sudoku;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Isolated practice key. No move or elapsed time is recorded in the live puzzle. */
final class GestureGuide extends ScrollView {
    private final boolean english;
    private final int ink, accent;
    private final TextView result;
    private float originX, originY;

    GestureGuide(Context context, boolean english, boolean dark) {
        super(context);
        this.english = english;
        ink = dark ? 0xfff4f3e8 : 0xff153e39;
        accent = dark ? 0xffc4de85 : 0xff12685f;
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(20), dp(10), dp(20), dp(4));
        addView(content);
        TextView key = label("5", 33);
        key.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/SourceSerif4-Regular.ttf"));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(dark ? 0xff203b32 : 0xfffffef8);
        shape.setStroke(dp(1), dark ? 0xff739889 : 0xffadbfac);
        shape.setCornerRadius(dp(5));
        key.setBackground(shape);
        key.setContentDescription(t("练习键 5", "Practice key 5"));
        content.addView(key, dp(80), dp(80));
        result = label(t("在 5 上向上滑试试", "Swipe up on 5 to try a note"), 15);
        result.setTextColor(accent);
        content.addView(result, LayoutParams.MATCH_PARENT, dp(48));
        key.setOnClickListener(v -> result.setText(t("已填入 5", "Entered 5")));
        key.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    originX = e.getX();
                    originY = e.getY();
                    v.setAlpha(0.7f);
                    return true;
                case MotionEvent.ACTION_UP:
                    float dx = e.getX() - originX, dy = e.getY() - originY;
                    if (Math.hypot(dx, dy) < dp(16)) v.performClick();
                    else if (Math.abs(dy) > Math.abs(dx)) {
                        result.setText(dy < 0 ? t("已记下候选 5", "Pencilled in 5") : t("已取消", "Cancelled"));
                    } else result.setText(dx > 0 ? t("已划掉候选 5", "Crossed out 5") : t("已擦除候选 5", "Cleared note 5"));
                    break;
                case MotionEvent.ACTION_CANCEL: break;
                default: return true;
            }
            v.setAlpha(1);
            v.getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        });
        TextView details = label(t("先选空格，再轻点数字填入。上滑记候选，右滑划掉，左滑擦去。\n\n轻点「候选」可自动补齐候选数。每次填数，同行、同列和同宫里相同的候选会自动消除。\n\n填错会标红，可以一直试。点右上角的书签，随时回到之前的任一步。",
                "Select an empty cell, then tap a number. Swipe up to add a note, right to cross it out, or left to erase it.\n\nAuto fills in candidates. Entering a digit removes it from notes in the same row, column and box.\n\nMistakes appear in red. Try as often as you like. Use the bookmark to revisit any step."), 14);
        details.setGravity(Gravity.START);
        details.setLineSpacing(dp(3), 1);
        content.addView(details);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private String t(String zh, String en) { return english ? en : zh; }
    private TextView label(String text, int size) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextColor(ink);
        view.setTextSize(size);
        view.setGravity(Gravity.CENTER);
        return view;
    }
}
