package com.cubilla.pickleballscoreboard;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.cubilla.pickleballscoreboard.PickleballGame.RallyEvent;
import com.cubilla.pickleballscoreboard.PickleballGame.Team;
import com.cubilla.pickleballscoreboard.databinding.ActivityMainBinding;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;

/**
 * Single-screen Split-Court Pickleball Voice Scoreboard.
 * Supports two-button rally input, separate team score indicators, selectable
 * first-serving team, customizable team colors & names, referee TTS + SFX, and animations.
 */
public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "pickleball_prefs";
    private static final String PREF_TEAM_A_NAME = "team_a_name";
    private static final String PREF_TEAM_B_NAME = "team_b_name";
    private static final String PREF_TEAM_A_COLOR = "team_a_color";
    private static final String PREF_TEAM_B_COLOR = "team_b_color";
    private static final String PREF_PIN_VERIFIED = "pin_verified";
    private static final String PREF_SAVED_PIN = "saved_pin";

    private static final String KEY_GAME_STATE = "game_state";
    private static final String KEY_PIN_BUFFER = "pin_buffer";
    private static final String KEY_TEAM_A_NAME = "team_a_name";
    private static final String KEY_TEAM_B_NAME = "team_b_name";
    private static final String KEY_TEAM_A_COLOR = "team_a_color";
    private static final String KEY_TEAM_B_COLOR = "team_b_color";
    private static final String KEY_STARTING_SERVER = "starting_server";
    private static final String KEY_MUTED = "muted";
    private static final String KEY_LAST_EVENT_LABEL = "last_event_label";
    private static final String KEY_INITIAL_SPOKEN = "initial_spoken";

    private static final int DEFAULT_TEAM_A_COLOR = 0xFF0B72E7;
    private static final int DEFAULT_TEAM_B_COLOR = 0xFFF25C3B;

    private static final int[] PRESET_COLORS = {
            0xFF0B72E7, // Court Blue
            0xFFF25C3B, // Kitchen Coral
            0xFF109E6B, // Turf Emerald
            0xFF7B42F6, // Royal Violet
            0xFFE03568, // Crimson Rose
            0xFF0D949E, // Pacific Teal
            0xFFE66B19, // Blaze Orange
            0xFFD6339C, // Electric Pink
            0xFF3949AB, // Cobalt Indigo
            0xFF475B73  // Stadium Slate
    };

    private ActivityMainBinding binding;
    private PickleballGame game;
    private ScoreAudioManager audioManager;

    private String teamAName;
    private String teamBName;
    private int teamAColor = DEFAULT_TEAM_A_COLOR;
    private int teamBColor = DEFAULT_TEAM_B_COLOR;
    private boolean muted;
    private boolean initialSpoken;
    private boolean pinVerified;
    private String lastEventLabel = "START";
    private ObjectAnimator gamePointPulseAnimator;
    private OnBackPressedCallback pinBackCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        applyWindowInsets();

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        teamAName = prefs.getString(PREF_TEAM_A_NAME, getString(R.string.default_team_a));
        teamBName = prefs.getString(PREF_TEAM_B_NAME, getString(R.string.default_team_b));
        teamAColor = prefs.getInt(PREF_TEAM_A_COLOR, DEFAULT_TEAM_A_COLOR);
        teamBColor = prefs.getInt(PREF_TEAM_B_COLOR, DEFAULT_TEAM_B_COLOR);
        pinVerified = prefs.getBoolean(PREF_PIN_VERIFIED, false);

        game = new PickleballGame();

        if (savedInstanceState != null) {
            int startOrdinal = savedInstanceState.getInt(KEY_STARTING_SERVER, 0);
            Team startTeam = (startOrdinal == Team.TEAM_B.ordinal()) ? Team.TEAM_B : Team.TEAM_A;
            game.reset(startTeam);
            game.restoreFromSavedStateArray(savedInstanceState.getIntArray(KEY_GAME_STATE));
            teamAName = savedInstanceState.getString(KEY_TEAM_A_NAME, teamAName);
            teamBName = savedInstanceState.getString(KEY_TEAM_B_NAME, teamBName);
            teamAColor = savedInstanceState.getInt(KEY_TEAM_A_COLOR, teamAColor);
            teamBColor = savedInstanceState.getInt(KEY_TEAM_B_COLOR, teamBColor);
            muted = savedInstanceState.getBoolean(KEY_MUTED, false);
            lastEventLabel = savedInstanceState.getString(KEY_LAST_EVENT_LABEL, "START");
            initialSpoken = savedInstanceState.getBoolean(KEY_INITIAL_SPOKEN, pinVerified);
        }

        binding.effectsOverlay.setTeamColors(teamAColor, teamBColor);

        String initialSpeech = null;
        if (pinVerified && !initialSpoken && !muted) {
            initialSpeech = game.buildRefereeSpeech(RallyEvent.NEW_GAME, teamAName, teamBName);
            initialSpoken = true;
        }
        audioManager = new ScoreAudioManager(this, muted, initialSpeech);

        setupPinGate(savedInstanceState);
        setupAccessibilityRoles();
        setupListeners();
        renderState(false, null, null);
    }

    private void setupPinGate(Bundle savedInstanceState) {
        pinBackCallback = new OnBackPressedCallback(!pinVerified) {
            @Override
            public void handleOnBackPressed() {
                finish();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, pinBackCallback);

        if (pinVerified) {
            binding.pinLockOverlay.setVisibility(View.GONE);
            return;
        }

        binding.pinLockOverlay.setVisibility(View.VISIBLE);
        if (savedInstanceState != null) {
            binding.pinLockOverlay.setEnteredPin(savedInstanceState.getString(KEY_PIN_BUFFER, ""));
        }
        binding.pinLockOverlay.setOnPinVerifiedListener(this::onPinUnlocked);
    }

    private void onPinUnlocked() {
        pinVerified = true;
        if (pinBackCallback != null) {
            pinBackCallback.setEnabled(false);
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(PREF_PIN_VERIFIED, true)
                .putString(PREF_SAVED_PIN, PickleballGame.REQUIRED_PIN)
                .apply();

        binding.pinLockOverlay.animate()
                .alpha(0f)
                .scaleX(1.04f)
                .scaleY(1.04f)
                .setDuration(220L)
                .withEndAction(() -> {
                    binding.pinLockOverlay.setVisibility(View.GONE);
                    binding.pinLockOverlay.setAlpha(1f);
                    binding.pinLockOverlay.setScaleX(1f);
                    binding.pinLockOverlay.setScaleY(1f);
                })
                .start();

        if (!initialSpoken && !muted) {
            initialSpoken = true;
            audioManager.announceEvent(RallyEvent.NEW_GAME,
                    game.buildRefereeSpeech(RallyEvent.NEW_GAME, teamAName, teamBName));
        }
    }

    private void applyWindowInsets() {
        final int baseStart = binding.rootContainer.getPaddingStart();
        final int baseTop = binding.rootContainer.getPaddingTop();
        final int baseEnd = binding.rootContainer.getPaddingEnd();
        final int baseBottom = binding.rootContainer.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPaddingRelative(
                    baseStart + bars.left,
                    baseTop + bars.top,
                    baseEnd + bars.right,
                    baseBottom + bars.bottom
            );
            return windowInsets;
        });
    }

    private void setupAccessibilityRoles() {
        binding.cardTeamA.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                    @NonNull android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        binding.cardTeamB.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                    @NonNull android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }

    private void setupListeners() {
        binding.cardTeamA.setOnClickListener(v -> handleRallyTap(Team.TEAM_A, binding.cardTeamA));
        binding.cardTeamB.setOnClickListener(v -> handleRallyTap(Team.TEAM_B, binding.cardTeamB));

        binding.cardScoreCall.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            animateSpringPress(binding.cardScoreCall, 0.94f);
            String repeatSpeech = (game.getWinner() != null)
                    ? game.buildRefereeSpeech(RallyEvent.GAME_WON, teamAName, teamBName)
                    : game.buildRefereeSpeech(RallyEvent.POINT_SCORED, teamAName, teamBName);
            audioManager.speakImmediate(repeatSpeech);
        });

        binding.btnSwitchTeams.setOnClickListener(v -> handleSwitchTeams());
        binding.btnUndo.setOnClickListener(v -> handleUndo());
        binding.btnMute.setOnClickListener(v -> toggleMute());
        binding.btnReset.setOnClickListener(v -> showNewGameServerDialog());
        binding.btnNewMatch.setOnClickListener(v -> showNewGameServerDialog());

        binding.btnServeFirstA.setOnClickListener(v -> selectFirstServer(Team.TEAM_A));
        binding.btnServeFirstB.setOnClickListener(v -> selectFirstServer(Team.TEAM_B));

        binding.btnRenameTeamA.setOnClickListener(v -> showCustomizeTeamDialog(Team.TEAM_A, true));
        binding.btnRenameTeamB.setOnClickListener(v -> showCustomizeTeamDialog(Team.TEAM_B, true));
        binding.btnColorTeamA.setOnClickListener(v -> showCustomizeTeamDialog(Team.TEAM_A, false));
        binding.btnColorTeamB.setOnClickListener(v -> showCustomizeTeamDialog(Team.TEAM_B, false));
    }

    private void handleRallyTap(Team rallyWinner, MaterialCardView tappedCard) {
        if (game.getWinner() != null) {
            return;
        }
        Team previousServer = game.getServingTeam();
        RallyEvent event = game.onRallyWon(rallyWinner);
        if (event == null) {
            return;
        }

        tappedCard.performHapticFeedback(
                event == RallyEvent.GAME_WON
                        ? HapticFeedbackConstants.LONG_PRESS
                        : HapticFeedbackConstants.KEYBOARD_TAP
        );
        animateSpringPress(tappedCard, 0.96f);
        animateScoreCallPop();

        lastEventLabel = labelForEvent(event);
        renderState(true, event, previousServer);

        String speech = game.buildRefereeSpeech(event, teamAName, teamBName);
        audioManager.announceEvent(event, speech);
    }

    private void selectFirstServer(Team team) {
        if (game.hasMatchProgress() || game.getWinner() != null) {
            return;
        }
        Team previousServer = game.getServingTeam();
        if (!game.setFirstServer(team)) {
            return;
        }
        View tappedBtn = (team == Team.TEAM_A) ? binding.btnServeFirstA : binding.btnServeFirstB;
        tappedBtn.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        lastEventLabel = "START";
        renderState(true, RallyEvent.SIDE_OUT, previousServer);
        audioManager.announceEvent(RallyEvent.NEW_GAME,
                game.buildRefereeSpeech(RallyEvent.NEW_GAME, teamAName, teamBName));
    }

    private void handleSwitchTeams() {
        if (game.getWinner() != null) {
            return;
        }
        RallyEvent event = game.swapScores();
        if (event == null) {
            return;
        }
        binding.btnSwitchTeams.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        binding.btnSwitchTeams.animate().rotationBy(180f).setDuration(280L).start();
        animateScoreCallPop();

        lastEventLabel = labelForEvent(event);
        renderState(true, RallyEvent.SCORES_SWAPPED, null);
        audioManager.announceEvent(RallyEvent.SCORES_SWAPPED,
                game.buildRefereeSpeech(RallyEvent.SCORES_SWAPPED, teamAName, teamBName));
    }

    private void handleUndo() {
        if (!game.canUndo()) {
            return;
        }
        binding.btnUndo.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        binding.effectsOverlay.clearEffects();
        RallyEvent event = game.undo();
        if (event == null) {
            return;
        }
        lastEventLabel = "UNDO";
        renderState(true, RallyEvent.UNDO, null);
        audioManager.announceEvent(RallyEvent.UNDO,
                game.buildRefereeSpeech(RallyEvent.UNDO, teamAName, teamBName));
    }

    private void toggleMute() {
        muted = !muted;
        audioManager.setMuted(muted);
        binding.btnMute.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        updateMuteButtonUi();
    }

    private void showNewGameServerDialog() {
        String[] choices = {
                teamAName + " Serves First",
                teamBName + " Serves First"
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_select_first_server)
                .setItems(choices, (dialog, which) -> {
                    Team chosen = (which == 1) ? Team.TEAM_B : Team.TEAM_A;
                    resetMatchWithServer(chosen, true);
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void resetMatchWithServer(Team firstServer, boolean announceReset) {
        binding.effectsOverlay.clearEffects();
        game.reset(firstServer);
        lastEventLabel = "START";
        renderState(true, RallyEvent.NEW_GAME, null);
        if (announceReset) {
            audioManager.announceEvent(RallyEvent.NEW_GAME,
                    game.buildRefereeSpeech(RallyEvent.NEW_GAME, teamAName, teamBName));
        }
    }

    private void showCustomizeTeamDialog(Team team, boolean focusNameInput) {
        String currentName = (team == Team.TEAM_A) ? teamAName : teamBName;
        final int[] selectedColor = {(team == Team.TEAM_A) ? teamAColor : teamBColor};
        float density = getResources().getDisplayMetrics().density;

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * density);
        container.setPadding(pad, (int) (12 * density), pad, (int) (8 * density));

        // Live preview header banner
        TextView previewChip = new TextView(this);
        previewChip.setText(currentName);
        previewChip.setTextColor(Color.WHITE);
        previewChip.setTextSize(16f);
        previewChip.setTypeface(null, android.graphics.Typeface.BOLD);
        previewChip.setGravity(Gravity.CENTER);
        previewChip.setPadding(pad, (int) (12 * density), pad, (int) (12 * density));
        GradientDrawable previewBg = new GradientDrawable();
        previewBg.setCornerRadius(16 * density);
        previewBg.setColor(selectedColor[0]);
        previewBg.setStroke((int) (2 * density), 0xFFE6FF2B);
        previewChip.setBackground(previewBg);
        container.addView(previewChip);

        // Team name input
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        input.setText(currentName);
        input.setSelection(currentName.length());
        input.setSingleLine(true);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = (int) (12 * density);
        container.addView(input, inputLp);

        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String text = s.toString().trim();
                previewChip.setText(text.isEmpty() ? currentName : text);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });
        if (!focusNameInput) {
            input.clearFocus();
        }

        // Section label: Preset Swatches
        TextView swatchLabel = new TextView(this);
        swatchLabel.setText("Team Color");
        swatchLabel.setTextSize(13f);
        swatchLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        swatchLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = (int) (14 * density);
        labelLp.bottomMargin = (int) (8 * density);
        container.addView(swatchLabel, labelLp);

        // 2x5 Swatch Grid
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        grid.setRowCount(2);
        final View[] swatchViews = new View[PRESET_COLORS.length];
        int swatchSize = (int) (42 * density);
        int swatchMargin = (int) (5 * density);

        Runnable refreshSwatches = () -> {
            previewBg.setColor(selectedColor[0]);
            for (int i = 0; i < swatchViews.length; i++) {
                boolean isMatch = (PRESET_COLORS[i] == selectedColor[0]);
                GradientDrawable d = new GradientDrawable();
                d.setShape(GradientDrawable.OVAL);
                d.setColor(PRESET_COLORS[i]);
                d.setStroke((int) ((isMatch ? 3.5f : 1.5f) * density),
                        isMatch ? 0xFFE6FF2B : 0x55FFFFFF);
                swatchViews[i].setBackground(d);
                swatchViews[i].setScaleX(isMatch ? 1.08f : 1.0f);
                swatchViews[i].setScaleY(isMatch ? 1.08f : 1.0f);
            }
        };

        for (int i = 0; i < PRESET_COLORS.length; i++) {
            final int colorVal = PRESET_COLORS[i];
            View swatch = new View(this);
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = swatchSize;
            glp.height = swatchSize;
            glp.setMargins(swatchMargin, swatchMargin, swatchMargin, swatchMargin);
            swatch.setLayoutParams(glp);
            swatch.setClickable(true);
            swatch.setFocusable(true);
            swatch.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                selectedColor[0] = colorVal;
                refreshSwatches.run();
            });
            swatchViews[i] = swatch;
            grid.addView(swatch);
        }
        container.addView(grid);
        refreshSwatches.run();

        // Custom Hue Slider
        TextView hueLabel = new TextView(this);
        hueLabel.setText("Custom Color Hue");
        hueLabel.setTextSize(12f);
        hueLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        LinearLayout.LayoutParams hueLabelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hueLabelLp.topMargin = (int) (12 * density);
        container.addView(hueLabel, hueLabelLp);

        SeekBar hueSeekBar = new SeekBar(this);
        hueSeekBar.setMax(360);
        float[] initialHsv = new float[3];
        Color.colorToHSV(selectedColor[0], initialHsv);
        hueSeekBar.setProgress(Math.round(initialHsv[0]));
        hueSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    selectedColor[0] = hueToContrastSafeColor(progress);
                    refreshSwatches.run();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        seekLp.topMargin = (int) (4 * density);
        container.addView(hueSeekBar, seekLp);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_customize_team)
                .setView(container)
                .setPositiveButton(R.string.dialog_save, (dialog, which) -> {
                    String entered = input.getText().toString().trim();
                    if (team == Team.TEAM_A) {
                        if (!entered.isEmpty()) {
                            teamAName = entered;
                        }
                        teamAColor = selectedColor[0];
                    } else {
                        if (!entered.isEmpty()) {
                            teamBName = entered;
                        }
                        teamBColor = selectedColor[0];
                    }
                    saveTeamPreferences();
                    binding.effectsOverlay.setTeamColors(teamAColor, teamBColor);
                    renderState(false, null, null);
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void saveTeamPreferences() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(PREF_TEAM_A_NAME, teamAName)
                .putString(PREF_TEAM_B_NAME, teamBName)
                .putInt(PREF_TEAM_A_COLOR, teamAColor)
                .putInt(PREF_TEAM_B_COLOR, teamBColor)
                .apply();
    }

    private int deriveReceivingColor(int activeColor) {
        float[] hsv = new float[3];
        Color.colorToHSV(activeColor, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.05f);
        hsv[2] = Math.max(0.22f, hsv[2] * 0.72f);
        return Color.HSVToColor(hsv);
    }

    private int hueToContrastSafeColor(float hue) {
        // Keep bright yellow-green hues slightly darker so white text stays crisp
        float value = (hue >= 42f && hue <= 92f) ? 0.56f : 0.86f;
        return Color.HSVToColor(new float[]{hue, 0.84f, value});
    }

    private void renderState(boolean animateChanges, RallyEvent event, Team previousServer) {
        binding.tvTeamAName.setText(teamAName);
        binding.tvTeamBName.setText(teamBName);
        binding.tvTeamAScore.setText(String.valueOf(game.getTeamAScore()));
        binding.tvTeamBScore.setText(String.valueOf(game.getTeamBScore()));
        binding.tvScoreCall.setText(game.getScoreCallDisplay());

        applyColorDot(binding.viewColorDotA, teamAColor);
        applyColorDot(binding.viewColorDotB, teamBColor);

        boolean gamePoint = game.isGamePoint();
        boolean teamAServing = (game.getServingTeam() == Team.TEAM_A);

        // Separate per-team score indicators inside each team card
        updateScoreIndicator(
                binding.tvTeamAScoreBadge,
                binding.scoreMeterA,
                teamAName,
                game.getTeamAScore(),
                (teamAServing && gamePoint) || game.getWinner() == Team.TEAM_A
        );
        updateScoreIndicator(
                binding.tvTeamBScoreBadge,
                binding.scoreMeterB,
                teamBName,
                game.getTeamBScore(),
                (!teamAServing && gamePoint) || game.getWinner() == Team.TEAM_B
        );

        binding.tvLastEventChip.setText(gamePoint ? "GAME POINT" : lastEventLabel);
        binding.tvLastEventChip.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(this,
                        gamePoint ? R.color.game_point_coral : R.color.ink_dark_navy)));
        binding.tvLastEventChip.setTextColor(ContextCompat.getColor(this,
                gamePoint ? R.color.text_primary : R.color.optic_yellow));

        updateTeamCardVisuals(
                binding.cardTeamA, binding.layoutServeA, binding.btnServeFirstA,
                binding.pipA1, binding.pipA2,
                teamAServing, teamAColor, deriveReceivingColor(teamAColor));
        updateTeamCardVisuals(
                binding.cardTeamB, binding.layoutServeB, binding.btnServeFirstB,
                binding.pipB1, binding.pipB2,
                !teamAServing, teamBColor, deriveReceivingColor(teamBColor));

        String servingName = teamAServing ? teamAName : teamBName;
        if (game.getWinner() != null) {
            String winName = (game.getWinner() == Team.TEAM_A) ? teamAName : teamBName;
            binding.tvStatusBanner.setText("FINAL · " + winName + " WINS");
        } else if (gamePoint) {
            binding.tvStatusBanner.setText("GAME POINT · " + servingName + " · Server " + game.getServerNumber());
        } else {
            binding.tvStatusBanner.setText(servingName + " Serving · Server " + game.getServerNumber());
        }

        binding.cardTeamA.setContentDescription(
                teamAName + ", " + game.getTeamAScore() + " points"
                        + (teamAServing ? ", serving, server " + game.getServerNumber() : "")
                        + ". Tap if " + teamAName + " won the rally.");
        binding.cardTeamB.setContentDescription(
                teamBName + ", " + game.getTeamBScore() + " points"
                        + (!teamAServing ? ", serving, server " + game.getServerNumber() : "")
                        + ". Tap if " + teamBName + " won the rally.");

        boolean matchActive = (game.getWinner() == null);
        binding.btnSwitchTeams.setEnabled(matchActive);
        binding.btnSwitchTeams.setAlpha(matchActive ? 1.0f : 0.38f);

        binding.btnUndo.setEnabled(game.canUndo());
        binding.btnUndo.setAlpha(game.canUndo() ? 1.0f : 0.38f);
        updateMuteButtonUi();
        updateGamePointPulse(gamePoint);
        updateWinnerOverlay(animateChanges);

        if (animateChanges && event != null) {
            if (event == RallyEvent.POINT_SCORED || event == RallyEvent.GAME_WON) {
                TextView scoreView = teamAServing ? binding.tvTeamAScore : binding.tvTeamBScore;
                animateScorePop(scoreView);
                triggerPointBurstOnView(scoreView);
            } else if (event == RallyEvent.SIDE_OUT && previousServer != null) {
                View fromCard = (previousServer == Team.TEAM_A) ? binding.cardTeamA : binding.cardTeamB;
                View toCard = (game.getServingTeam() == Team.TEAM_A) ? binding.cardTeamA : binding.cardTeamB;
                triggerSideOutFlight(fromCard, toCard);
            } else if (event == RallyEvent.SCORES_SWAPPED) {
                animateScorePop(binding.tvTeamAScore);
                animateScorePop(binding.tvTeamBScore);
                triggerPointBurstOnView(binding.tvTeamAScore);
                triggerPointBurstOnView(binding.tvTeamBScore);
            }
        }
    }

    private void applyColorDot(View dot, int fillColor) {
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fillColor);
        d.setStroke((int) (1.5f * density), Color.WHITE);
        dot.setBackground(d);
    }

    private void updateScoreIndicator(TextView badgeView, TeamScoreMeterView meterView,
                                      String name, int score, boolean highlightYellow) {
        String label = name.toUpperCase(Locale.US) + " SCORE · "
                + (score <= PickleballGame.WINNING_SCORE ? (score + " / 11") : (score + " PTS"));
        badgeView.setText(label);
        meterView.setScoreState(score, highlightYellow);
    }

    private void updateTeamCardVisuals(MaterialCardView card, View serveBadge, View serveFirstBtn,
                                       View pip1, View pip2,
                                       boolean isServing, int activeColor, int receivingColor) {
        int bgColor = isServing ? activeColor : receivingColor;
        int strokeColor = ContextCompat.getColor(this, isServing ? R.color.optic_yellow : R.color.border_subtle);
        float density = getResources().getDisplayMetrics().density;

        card.setCardBackgroundColor(bgColor);
        card.setStrokeColor(strokeColor);
        card.setStrokeWidth((int) ((isServing ? 3f : 1.5f) * density));
        card.setCardElevation((isServing ? 10f : 3f) * density);

        serveBadge.setVisibility(isServing ? View.VISIBLE : View.INVISIBLE);
        boolean showServeFirst = !isServing && !game.hasMatchProgress() && game.getWinner() == null;
        serveFirstBtn.setVisibility(showServeFirst ? View.VISIBLE : View.GONE);

        if (isServing) {
            pip1.setBackgroundResource(R.drawable.bg_pip_active);
            pip2.setBackgroundResource(game.getServerNumber() == 2
                    ? R.drawable.bg_pip_active
                    : R.drawable.bg_pip_inactive);
        }
    }

    private void updateWinnerOverlay(boolean animateIn) {
        Team winner = game.getWinner();
        if (winner == null) {
            binding.overlayWinner.setVisibility(View.GONE);
            binding.cardTeamA.setEnabled(true);
            binding.cardTeamB.setEnabled(true);
            return;
        }

        binding.cardTeamA.setEnabled(false);
        binding.cardTeamB.setEnabled(false);

        String winnerName = (winner == Team.TEAM_A) ? teamAName : teamBName;
        int winScore = (winner == Team.TEAM_A) ? game.getTeamAScore() : game.getTeamBScore();
        int loseScore = (winner == Team.TEAM_A) ? game.getTeamBScore() : game.getTeamAScore();
        binding.tvWinnerTitle.setText(winnerName + " Wins!");
        binding.tvWinnerSubtitle.setText("Final Score: " + winScore + " – " + loseScore);

        if (binding.overlayWinner.getVisibility() != View.VISIBLE) {
            binding.overlayWinner.setVisibility(View.VISIBLE);
            if (animateIn) {
                binding.overlayWinner.setAlpha(0f);
                binding.overlayWinner.animate().alpha(1f).setDuration(240L).start();
                binding.winnerCard.setScaleX(0.84f);
                binding.winnerCard.setScaleY(0.84f);
                binding.winnerCard.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(380L)
                        .setInterpolator(new OvershootInterpolator(1.3f))
                        .start();
                binding.effectsOverlay.post(() -> binding.effectsOverlay.triggerWinConfetti());
            }
        }
    }

    private void updateMuteButtonUi() {
        binding.btnMute.setImageResource(muted ? R.drawable.ic_volume_off : R.drawable.ic_volume_on);
        binding.btnMute.setAlpha(muted ? 0.65f : 1.0f);
    }

    private void updateGamePointPulse(boolean active) {
        if (active) {
            if (gamePointPulseAnimator == null) {
                View target = (game.getServingTeam() == Team.TEAM_A)
                        ? binding.layoutServeA
                        : binding.layoutServeB;
                gamePointPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
                        target,
                        PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.07f),
                        PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.07f)
                );
                gamePointPulseAnimator.setDuration(550L);
                gamePointPulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
                gamePointPulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
                gamePointPulseAnimator.start();
            }
        } else if (gamePointPulseAnimator != null) {
            gamePointPulseAnimator.cancel();
            gamePointPulseAnimator = null;
            binding.layoutServeA.setScaleX(1f);
            binding.layoutServeA.setScaleY(1f);
            binding.layoutServeB.setScaleX(1f);
            binding.layoutServeB.setScaleY(1f);
        }
    }

    private void animateSpringPress(View target, float pressedScale) {
        target.animate().cancel();
        target.setScaleX(pressedScale);
        target.setScaleY(pressedScale);
        target.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(260L)
                .setInterpolator(new OvershootInterpolator(1.6f))
                .start();
    }

    private void animateScorePop(TextView scoreView) {
        scoreView.animate().cancel();
        scoreView.setScaleX(1.26f);
        scoreView.setScaleY(1.26f);
        scoreView.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(300L)
                .setInterpolator(new OvershootInterpolator(1.4f))
                .start();
    }

    private void animateScoreCallPop() {
        binding.tvScoreCall.animate().cancel();
        binding.tvScoreCall.setScaleX(1.14f);
        binding.tvScoreCall.setScaleY(1.14f);
        binding.tvScoreCall.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(new OvershootInterpolator(1.3f))
                .start();
    }

    private void triggerPointBurstOnView(View target) {
        binding.effectsOverlay.post(() -> {
            Rect rect = new Rect();
            if (target.getGlobalVisibleRect(rect)) {
                Rect overlayRect = new Rect();
                binding.effectsOverlay.getGlobalVisibleRect(overlayRect);
                float cx = rect.exactCenterX() - overlayRect.left;
                float cy = rect.exactCenterY() - overlayRect.top;
                binding.effectsOverlay.triggerPointBurst(cx, cy,
                        ContextCompat.getColor(this, R.color.optic_yellow));
            }
        });
    }

    private void triggerSideOutFlight(View fromView, View toView) {
        binding.effectsOverlay.post(() -> {
            Rect fromRect = new Rect();
            Rect toRect = new Rect();
            Rect overlayRect = new Rect();
            if (fromView.getGlobalVisibleRect(fromRect)
                    && toView.getGlobalVisibleRect(toRect)
                    && binding.effectsOverlay.getGlobalVisibleRect(overlayRect)) {
                float fx = fromRect.exactCenterX() - overlayRect.left;
                float fy = fromRect.exactCenterY() - overlayRect.top;
                float tx = toRect.exactCenterX() - overlayRect.left;
                float ty = toRect.exactCenterY() - overlayRect.top;
                binding.effectsOverlay.triggerSideOutFlight(fx, fy, tx, ty);
            }
        });
    }

    private String labelForEvent(RallyEvent event) {
        if (event == RallyEvent.POINT_SCORED) {
            return "+1 POINT";
        } else if (event == RallyEvent.SECOND_SERVER) {
            return "2ND SERVER";
        } else if (event == RallyEvent.SIDE_OUT) {
            return "SIDE OUT";
        } else if (event == RallyEvent.SCORES_SWAPPED) {
            return "SWAPPED";
        } else if (event == RallyEvent.GAME_WON) {
            return "WINNER";
        } else if (event == RallyEvent.UNDO) {
            return "UNDO";
        }
        return "START";
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putIntArray(KEY_GAME_STATE, game.toSavedStateArray());
        outState.putString(KEY_TEAM_A_NAME, teamAName);
        outState.putString(KEY_TEAM_B_NAME, teamBName);
        outState.putInt(KEY_TEAM_A_COLOR, teamAColor);
        outState.putInt(KEY_TEAM_B_COLOR, teamBColor);
        outState.putInt(KEY_STARTING_SERVER, game.getStartingServer().ordinal());
        outState.putBoolean(KEY_MUTED, muted);
        outState.putString(KEY_LAST_EVENT_LABEL, lastEventLabel);
        outState.putBoolean(KEY_INITIAL_SPOKEN, initialSpoken);
        if (!pinVerified) {
            outState.putString(KEY_PIN_BUFFER, binding.pinLockOverlay.getEnteredPin());
        }
    }

    @Override
    protected void onDestroy() {
        if (gamePointPulseAnimator != null) {
            gamePointPulseAnimator.cancel();
            gamePointPulseAnimator = null;
        }
        if (audioManager != null) {
            audioManager.release();
        }
        super.onDestroy();
    }
}
