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

    GestureGuide(Context context, boolean english, boolean dark, int size, boolean auto, boolean validate) {
        super(context);
        this.english = english;
        ink = dark ? 0xfff4f3e8 : 0xff153e39;
        accent = dark ? 0xffc4de85 : 0xff12685f;
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(20), dp(10), dp(20), dp(4));
        addView(content);
        String digit = size == 4 ? "3" : "5";
        TextView key = label(digit, 33);
        key.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/SourceSerif4-Regular.ttf"));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(dark ? 0xff203b32 : 0xfffffef8);
        shape.setStroke(dp(1), dark ? 0xff739889 : 0xffadbfac);
        shape.setCornerRadius(dp(5));
        key.setBackground(shape);
        key.setContentDescription(t("练习键 ", "Practice key ") + digit);
        content.addView(key, dp(80), dp(80));
        result = label(t("在 " + digit + " 上向上滑试试", "Swipe up on " + digit + " to try a note"), 15);
        result.setTextColor(accent);
        content.addView(result, LayoutParams.MATCH_PARENT, dp(48));
        key.setOnClickListener(v -> result.setText(t("已填入 ", "Entered ") + digit));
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
                        result.setText(dy < 0 ? t("已记下候选 ", "Pencilled in ") + digit : t("已取消", "Cancelled"));
                    } else result.setText((dx > 0 ? t("已划掉候选 ", "Crossed out ") : t("已擦除候选 ", "Cleared note ")) + digit);
                    break;
                case MotionEvent.ACTION_CANCEL: break;
                default: return true;
            }
            v.setAlpha(1);
            v.getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        });
        String notes = auto ? t("轻点「候选」自动补齐候选数。", "Auto fills in candidates. ")
                : t("轻点「笔记」可连续记候选。", "Use Notes to keep pencilling in candidates. ");
        String feedback = validate ? t("填错会标红。", "Mistakes appear in red. ")
                : t("冲突会标红。", "Conflicts appear in red. ");
        TextView details = label(t("先选空格，再轻点数字填入。上滑记候选，右滑划掉，左滑擦去。",
                "Select an empty cell, then tap a number. Swipe up to add a note, right to cross it out, or left to erase it.")
                + "\n\n" + notes + t("填数后，同行、同列和同宫里相同的候选会自动消除。",
                "Filling a cell clears that digit from notes in its row, column and box.")
                + "\n\n" + t("长按空格并拖过其他格，轻点数字就能批量记候选。一次撤销可还原整组。",
                "Hold an empty cell and drag across others. Tap a digit to mark the group. Undo reverts the whole group.")
                + "\n\n" + feedback + t("可以一直试。点右上角的书签，随时回到之前的任一步。",
                "Try as often as you like. Use the bookmark to revisit any step."), 14);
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
