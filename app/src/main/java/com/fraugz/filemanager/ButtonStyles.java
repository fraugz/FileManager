package com.fraugz.filemanager;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.TextView;

/**
 * The look of every button with text, by how much its action matters (Material's levels):
 * filled for the main action of a screen, outlined for the others, text only for the minor ones.
 * All are 40 dp tall inside a 48 dp touch target.
 */
final class ButtonStyles {

    private static final float ICON_BUTTON_DP = 48f;
    private static final float TOUCH_HEIGHT_DP = 48f;
    private static final float VISIBLE_HEIGHT_DP = 40f;
    private static final float CORNER_DP = 12f;
    private static final float TEXT_SP = 14f;
    private static final int PRESSED = 0x33808080;

    private ButtonStyles() {
    }

    /** The main action of a screen: at most one in view. */
    static void filled(TextView button, boolean dark, float uiScale) {
        apply(button, primary(dark), 0, dark ? 0xFF000000 : 0xFFFFFFFF, 16f, uiScale);
    }

    /** An action that matters but is not the main one. */
    static void outlined(TextView button, boolean dark, float uiScale) {
        apply(button, 0, primary(dark), primary(dark), 16f, uiScale);
    }

    /** An action that destroys something: never the loudest button on the screen. */
    static void outlinedDanger(TextView button, boolean dark, float uiScale) {
        apply(button, 0, danger(dark), danger(dark), 16f, uiScale);
    }

    /** A minor action, such as cancelling. */
    static void text(TextView button, boolean dark, float uiScale) {
        apply(button, 0, 0, accent(dark), 12f, uiScale);
        button.setGravity(Gravity.CENTER);
    }

    /**
     * Side in pixels of every icon-only button: 48 dp, the smallest comfortable touch target.
     * It grows with the interface size and never shrinks.
     */
    static int iconButtonSize(Context context, float uiScale) {
        return Math.round(ICON_BUTTON_DP * Math.max(1f, uiScale)
                * context.getResources().getDisplayMetrics().density);
    }

    private static int primary(boolean dark) {
        return dark ? 0xFFFFFFFF : 0xFF1C1C1E;
    }

    private static int accent(boolean dark) {
        return dark ? 0xFF1E88E5 : 0xFF1565C0;
    }

    private static int danger(boolean dark) {
        return dark ? 0xFFFF453A : 0xFFD32F2F;
    }

    private static void apply(TextView button, int fill, int stroke, int content, float sidePaddingDp, float uiScale) {
        int inset = px(button, (TOUCH_HEIGHT_DP - VISIBLE_HEIGHT_DP) / 2f);
        int side = px(button, sidePaddingDp);
        int vertical = inset + px(button, 6f);

        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(px(button, CORNER_DP));
        shape.setColor(fill);
        if (stroke != 0) shape.setStroke(Math.max(1, px(button, 1f)), stroke);
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(px(button, CORNER_DP));
        mask.setColor(0xFFFFFFFF);
        // The inset keeps the drawn button at 40 dp while the whole 48 dp react to the finger.
        Drawable drawn = new InsetDrawable(shape, 0, inset, 0, inset);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(PRESSED), drawn,
                new InsetDrawable(mask, 0, inset, 0, inset)));

        button.setPadding(side, vertical, side, vertical);
        button.setMinHeight(px(button, TOUCH_HEIGHT_DP));
        button.setMinimumHeight(px(button, TOUCH_HEIGHT_DP));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setTextColor(content);
        button.setCompoundDrawableTintList(ColorStateList.valueOf(content));
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP * uiScale);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setAllCaps(false);
        button.setStateListAnimator(null);
        button.setClickable(true);
        button.setFocusable(true);
        // Drawn on a plain text view (the theme would tint a real button), but announced as a button.
        button.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
    }

    private static int px(View view, float dp) {
        return Math.round(dp * view.getResources().getDisplayMetrics().density);
    }
}
