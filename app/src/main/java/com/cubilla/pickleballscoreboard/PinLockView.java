package com.cubilla.pickleballscoreboard;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

/**
 * Full-screen 6-digit PIN gate shown on first launch until 120810 is verified.
 * Adapts automatically between Portrait (vertical stack) and Landscape (side-by-side).
 */
public class PinLockView extends FrameLayout {

    public interface OnPinVerifiedListener {
        void onPinVerified();
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final StringBuilder pinBuffer = new StringBuilder();
    private final View[] dotViews = new View[PickleballGame.PIN_LENGTH];

    private LinearLayout dotsRow;
    private TextView tvError;
    private OnPinVerifiedListener listener;
    private boolean inputLocked;
    private float density;

    public PinLockView(Context context) {
        super(context);
        init(context);
    }

    public PinLockView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public PinLockView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        setBackgroundColor(0xFF0D2238);
        setClickable(true);
        setFocusable(true);
        setFocusableInTouchMode(true);

        boolean landscape = context.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout headerBlock = buildHeaderBlock(context, landscape);
        GridLayout keypad = buildKeypad(context, landscape);

        if (landscape) {
            LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            headerLp.setMarginEnd(dp(24));
            root.addView(headerBlock, headerLp);

            LinearLayout.LayoutParams keyLp = new LinearLayout.LayoutParams(
                    dp(310), LinearLayout.LayoutParams.WRAP_CONTENT);
            root.addView(keypad, keyLp);
        } else {
            LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            headerLp.bottomMargin = dp(22);
            root.addView(headerBlock, headerLp);

            LinearLayout.LayoutParams keyLp = new LinearLayout.LayoutParams(
                    dp(300), LinearLayout.LayoutParams.WRAP_CONTENT);
            root.addView(keypad, keyLp);
        }

        LayoutParams rootLp = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        addView(root, rootLp);
        updateDots(false);
    }

    private LinearLayout buildHeaderBlock(Context context, boolean landscape) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER);

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_pickleball);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        header.addView(icon, iconLp);

        TextView title = new TextView(context);
        title.setText(R.string.pin_title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(landscape ? 20f : 22f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(12);
        header.addView(title, titleLp);

        TextView subtitle = new TextView(context);
        subtitle.setText(R.string.pin_subtitle);
        subtitle.setTextColor(0xFFC7D8EA);
        subtitle.setTextSize(13f);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        header.addView(subtitle, subLp);

        dotsRow = new LinearLayout(context);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dotsLp.topMargin = dp(20);
        for (int i = 0; i < dotViews.length; i++) {
            View dot = new View(context);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(16), dp(16));
            int side = dp(6);
            dlp.setMargins(side, 0, side, 0);
            dotViews[i] = dot;
            dotsRow.addView(dot, dlp);
        }
        header.addView(dotsRow, dotsLp);

        tvError = new TextView(context);
        tvError.setTextColor(0xFFFF5E42);
        tvError.setTextSize(13f);
        tvError.setTypeface(null, android.graphics.Typeface.BOLD);
        tvError.setGravity(Gravity.CENTER);
        tvError.setMinHeight(dp(20));
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        errLp.topMargin = dp(12);
        header.addView(tvError, errLp);

        return header;
    }

    private GridLayout buildKeypad(Context context, boolean landscape) {
        GridLayout grid = new GridLayout(context);
        grid.setColumnCount(3);
        grid.setRowCount(4);

        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "CLR", "0", "⌫"};
        int btnHeight = dp(landscape ? 48 : 58);
        int margin = dp(6);

        for (int i = 0; i < keys.length; i++) {
            final String label = keys[i];
            TextView keyBtn = new TextView(context);
            keyBtn.setText(label);
            keyBtn.setGravity(Gravity.CENTER);
            keyBtn.setClickable(true);
            keyBtn.setFocusable(true);
            keyBtn.setTypeface(null, android.graphics.Typeface.BOLD);

            if ("CLR".equals(label)) {
                keyBtn.setTextSize(13f);
                keyBtn.setTextColor(0xFFC7D8EA);
                keyBtn.setContentDescription("Clear PIN");
            } else if ("⌫".equals(label)) {
                keyBtn.setTextSize(19f);
                keyBtn.setTextColor(0xFFC7D8EA);
                keyBtn.setContentDescription("Delete last digit");
            } else {
                keyBtn.setTextSize(21f);
                keyBtn.setTextColor(Color.WHITE);
                keyBtn.setFontFeatureSettings("tnum");
                keyBtn.setContentDescription("Digit " + label);
            }

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(0xFF173A5E);
            bg.setStroke(dp(1), 0x2EFFFFFF);
            RippleDrawable ripple = new RippleDrawable(
                    ColorStateList.valueOf(0x44E6FF2B), bg, null);
            keyBtn.setBackground(ripple);

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / 3, 1f),
                    GridLayout.spec(i % 3, 1f)
            );
            glp.width = 0;
            glp.height = btnHeight;
            glp.setMargins(margin, margin, margin, margin);

            keyBtn.setOnClickListener(v -> onKeyPressed(label, v));
            grid.addView(keyBtn, glp);
        }
        return grid;
    }

    private void onKeyPressed(String key, @Nullable View source) {
        if (inputLocked) {
            return;
        }
        if (source != null) {
            source.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            source.animate().cancel();
            source.setScaleX(0.93f);
            source.setScaleY(0.93f);
            source.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .setInterpolator(new OvershootInterpolator(1.4f))
                    .start();
        }

        if ("CLR".equals(key)) {
            pinBuffer.setLength(0);
            tvError.setText("");
            updateDots(false);
            return;
        }

        if ("⌫".equals(key)) {
            if (pinBuffer.length() > 0) {
                pinBuffer.deleteCharAt(pinBuffer.length() - 1);
                tvError.setText("");
                updateDots(false);
            }
            return;
        }

        if (pinBuffer.length() < PickleballGame.PIN_LENGTH) {
            pinBuffer.append(key);
            tvError.setText("");
            updateDots(false);

            if (pinBuffer.length() == PickleballGame.PIN_LENGTH) {
                evaluatePin();
            }
        }
    }

    private void evaluatePin() {
        if (PickleballGame.isValidPin(pinBuffer.toString())) {
            inputLocked = true;
            if (listener != null) {
                listener.onPinVerified();
            }
            return;
        }

        inputLocked = true;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        tvError.setText(R.string.pin_error);
        updateDots(true);

        ObjectAnimator shake = ObjectAnimator.ofFloat(
                dotsRow, View.TRANSLATION_X,
                0f, -dp(14), dp(14), -dp(10), dp(10), -dp(5), dp(5), 0f);
        shake.setDuration(320L);
        shake.start();

        mainHandler.postDelayed(() -> {
            pinBuffer.setLength(0);
            inputLocked = false;
            updateDots(false);
        }, 340L);
    }

    private void updateDots(boolean errorFlash) {
        for (int i = 0; i < dotViews.length; i++) {
            boolean filled = i < pinBuffer.length();
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            if (errorFlash) {
                d.setColor(0xFFFF5E42);
                d.setStroke(dp(1), 0xFFFF5E42);
            } else if (filled) {
                d.setColor(0xFFE6FF2B);
                d.setStroke(dp(1), 0xFFE6FF2B);
            } else {
                d.setColor(0xFF13314F);
                d.setStroke(dp(1.5f), 0x66FFFFFF);
            }
            dotViews[i].setBackground(d);
        }
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (getVisibility() == VISIBLE && !inputLocked) {
            if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
                onKeyPressed(String.valueOf(keyCode - KeyEvent.KEYCODE_0), null);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DEL) {
                onKeyPressed("⌫", null);
                return true;
            }
        }
        return super.onKeyUp(keyCode, event);
    }

    public void setOnPinVerifiedListener(@Nullable OnPinVerifiedListener listener) {
        this.listener = listener;
    }

    public String getEnteredPin() {
        return pinBuffer.toString();
    }

    public void setEnteredPin(@Nullable String pin) {
        pinBuffer.setLength(0);
        if (pin != null) {
            int max = Math.min(pin.length(), PickleballGame.PIN_LENGTH);
            for (int i = 0; i < max; i++) {
                char c = pin.charAt(i);
                if (Character.isDigit(c)) {
                    pinBuffer.append(c);
                }
            }
        }
        updateDots(false);
    }

    private int dp(float value) {
        return Math.round(value * density);
    }
}
