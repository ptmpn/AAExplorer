package com.example.carmedia;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.UiModeManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.view.Display;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.graphics.Typeface;
import java.util.function.IntConsumer;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * A tabbed browser that fills its window. There is no driving detection here: the app is
 * declared as a parked app, and Android Auto decides when it is on screen.
 */
public class MainActivity extends Activity implements Browser.Ui {
    // Company colours, used for highlights only. Surfaces are plain white or dark grey.
    private static final int BLUE = Color.rgb(48, 111, 199);
    private static final int BLUE_ON_DARK = Color.rgb(128, 171, 232);
    private static final int YELLOW = Color.rgb(246, 194, 74);
    private static final int GREEN = Color.rgb(67, 147, 143);
    private static final int RED = Color.rgb(218, 56, 50);

    private static final int[] SIZES = {100, 120, 140, 175, 210};
    private static final String[] SIZE_NAMES = {"Small", "Default", "Large", "XL", "XXL"};
    private static final int DEFAULT_SIZE = 120;
    private static final int[] THEMES = {
            UiModeManager.MODE_NIGHT_AUTO, UiModeManager.MODE_NIGHT_NO,
            UiModeManager.MODE_NIGHT_YES};
    private static final String[] THEME_NAMES = {"Auto", "Light", "Dark"};
    /** The tubes of each style take turns in its colours. */
    private static final int[] CRAYON_COLOURS = {BLUE, GREEN, YELLOW, RED};
    /** Purple, and pink as its lighter shade: both blended from the brand blue and red. */
    private static final int[] NEON_COLOURS = {
            glow(blend(BLUE, RED, 0.45f), 0.75f), glow(blend(BLUE, RED, 0.6f), 0.55f)};
    /** How long every transition takes. */
    private static final int MOTION_MS = 300;
    private static final String HOME = "home";
    private static final String SETTINGS = "settings";
    private static final String[] POSITION_NAMES = {
            "Top left", "Top right", "Bottom left", "Bottom right"};
    private static final String[] LAYOUT_NAMES = {"Floating bar", "Sidebar"};
    private static final String[] AGENT_NAMES = {"Desktop", "Mobile"};
    /** Where the bar of tabs sits beside the page; the numbers are as stored. */
    private static final String[] STRIP_NAMES = {"Left", "Hidden", "Top", "Right", "Bottom"};
    private static final int STRIP_HIDDEN = 0;
    private static final int STRIP_TOP = 1;
    private static final int STRIP_LEFT = 2;
    private static final int STRIP_RIGHT = 3;
    private static final int STRIP_BOTTOM = 4;
    /** The stored numbers in the order of STRIP_NAMES, the default first. */
    private static final int[] STRIPS =
            {STRIP_LEFT, STRIP_HIDDEN, STRIP_TOP, STRIP_RIGHT, STRIP_BOTTOM};
    private static final int FLOATING = 0;
    private static final int SIDE_BAR = 1;
    private static final int[] HIDE_SECONDS = {0, 1, 5, 10, 15, 20};
    private static final String[] HIDE_NAMES = {
            "Never", "After 1 second", "After 5 seconds", "After 10 seconds", "After 15 seconds",
            "After 20 seconds"};
    private static final String[] STYLE_NAMES = {"Glass", "Flat", "Crayon", "Neon"};
    /** What is stored for each name, in the same order. */
    private static final int[] STYLES = {1, 0, 2, 3};
    private static final int CRAYON = 2;
    private static final int NEON = 3;

    /** The back, forward and reload buttons, present in both toolbars. */
    private static final class Nav {
        ImageButton back;
        ImageButton forward;
        ImageButton reload;
    }

    private Browser browser;
    private SharedPreferences prefs;
    private int scale;
    private boolean night;
    private boolean tubes;
    private int[] tubeColours;
    private int surface;
    private int variant;
    private int ink;
    private int muted;
    private int outline;
    private int accent;

    private FrameLayout root;
    /** The toolbar is a side bar on this screen. */
    private boolean rail;
    private int stripAt;
    /** The tabs in the bar, or null when there is no bar. */
    private LinearLayout stripList;
    /** The room the bars take on each side of the page. */
    private final Rect insets = new Rect();
    private Browser.Tab stripShown;
    /** "Close tab" beside a side bar's open tab, and the tab it would close. */
    private PopupWindow closePopup;
    private Browser.Tab closing;
    private int densityDpi;
    /** Between onStart and onStop; a stopped screen must not take the page back. */
    private boolean started;
    private SharedPreferences.OnSharedPreferenceChangeListener settingsListener;
    private BroadcastReceiver carListener;

    private FrameLayout webHolder;
    private ScrollView newTabScroll;
    private LinearLayout newTabPage;
    private ProgressBar progress;
    private View miniBar;
    /** The side bar's chevron, or null with floating buttons. */
    private ImageButton sideToggle;
    private View scrim;
    private LinearLayout popup;
    private final Nav mini = new Nav();
    private final Nav full = new Nav();
    private EditText address;
    private ImageButton star;
    /** The address bar of the tab bar, or of a side bar's popover; null when neither shows. */
    private EditText barAddress;
    private ImageButton barStar;
    /** The open tab in the bar of tabs. */
    private View openChip;
    private LinearLayout tabList;
    private ScrollView screenScroll;
    private LinearLayout screenPage;
    private String screen;
    private View fullscreenView;

    /** FLOATING or SIDE_BAR. Only floating buttons move, hide and can be swiped away. */
    private int toolbar;
    private boolean barTop;
    private boolean barLeft;
    private int hideSeconds;
    private boolean glass;
    private boolean expanded;
    /** The floating buttons have slid off the edge after being left alone. */
    private boolean miniHidden;
    /** A swipe on the floating buttons put them away; the rest of it must not wake them. */
    private boolean swipedAway;
    private final Runnable hideMini = this::slideMiniAway;
    private float blurRadius;
    private float blurTarget;
    private ValueAnimator blurAnimator;
    /** Tab cards still growing or leaving; the list is not rebuilt under them. */
    private int movingCards;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);

        if (moveToOtherScreen()) return;
        browser = Browser.get(this);
        prefs = getSharedPreferences("ui", MODE_PRIVATE);
        applyNewDefaults();
        scale = prefs.getInt("size", DEFAULT_SIZE);
        densityDpi = getResources().getConfiguration().densityDpi;
        screen = saved == null ? null : saved.getString("screen");
        int position = prefs.getInt("position", 0);
        barTop = position < 2;
        barLeft = position % 2 == 0;
        toolbar = Math.min(prefs.getInt("toolbar", FLOATING), SIDE_BAR);
        rail = toolbar == SIDE_BAR && !isRemote();
        stripAt = isRemote() ? STRIP_HIDDEN : prefs.getInt("strip", STRIP_LEFT);
        if (rail || isRemote()) barTop = barLeft = true;
        hideSeconds = prefs.getInt("hide", 0);
        glass = prefs.getInt("style", 1) == 1;
        pickColours();

        root = new FrameLayout(this);
        root.setBackgroundColor(surface);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
        });

        root.addView(isRemote() ? buildRemote() : buildBrowser(), new FrameLayout.LayoutParams(match(), match()));
        setContentView(root);

        int bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        root.getWindowInsetsController().setSystemBarsAppearance(night ? 0 : bars, bars);

        settingsListener = (changed, key) -> onSettingChanged(key);
        prefs.registerOnSharedPreferenceChangeListener(settingsListener);

        if (isRemote()) browser.watch(this);
        else browser.attach(this, this);
        started = !isRemote();
        onBrowserChanged();
    }

    /** True on the phone while a car is connected: controls only, the page is on the car. */
    boolean isRemote() {
        return false;
    }

    /** Opens the right screen if this is the wrong one for where the app is now. */
    private boolean moveToOtherScreen() {
        boolean onPhone = getDisplay().getDisplayId() == Display.DEFAULT_DISPLAY;
        boolean wanted = onPhone && CarLink.isProjecting(this);
        if (wanted == isRemote()) return false;
        startActivity(new Intent(this, wanted ? RemoteActivity.class : MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
        return true;
    }

    /** Moves existing installs to each new set of defaults once; later choices stick. */
    private void applyNewDefaults() {
        int had = prefs.getInt("defaults", 1);
        if (had >= 3) return;
        SharedPreferences.Editor edit = prefs.edit().putInt("defaults", 3);
        if (had < 2) {
            edit.putInt("style", 1);
            if (prefs.getInt("size", DEFAULT_SIZE) < DEFAULT_SIZE) {
                edit.putInt("size", DEFAULT_SIZE);
            }
        }
        edit.putInt("toolbar", FLOATING).putInt("strip", STRIP_LEFT);
        edit.apply();
    }

    /** Settings can be changed from the phone while the car shows the page. */
    private void onSettingChanged(String key) {
        if ("size".equals(key) || "theme".equals(key) || "style".equals(key) || "toolbar".equals(key)
                || "position".equals(key) || "strip".equals(key) || "restart".equals(key) || "agent".equals(key)) {
            recreate();
        } else if ("scale".equals(key)) {
            // Lays the page out again, without reloading it.
            onBrowserChanged();
        } else if ("hide".equals(key)) {
            hideSeconds = prefs.getInt("hide", 0);
            onBrowserChanged();
        }
    }

    private boolean isNight(Configuration config) {
        return (config.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void pickColours() {
        night = isNight(getResources().getConfiguration());
        surface = night ? Color.rgb(32, 33, 36) : Color.WHITE;
        variant = night ? Color.rgb(53, 54, 58) : Color.rgb(241, 243, 244);
        ink = night ? Color.rgb(232, 234, 237) : Color.rgb(32, 33, 36);
        muted = night ? Color.rgb(154, 160, 166) : Color.rgb(95, 99, 104);
        outline = night ? Color.rgb(95, 99, 104) : Color.rgb(218, 220, 224);
        accent = night ? BLUE_ON_DARK : BLUE;
        int style = prefs.getInt("style", 1);
        tubes = style == CRAYON || style == NEON;
        tubeColours = style == NEON ? NEON_COLOURS : CRAYON_COLOURS;
    }

    private static int blend(int a, int b, float share) {
        return Color.rgb(Math.round(Color.red(a) * share + Color.red(b) * (1 - share)),
                Math.round(Color.green(a) * share + Color.green(b) * (1 - share)),
                Math.round(Color.blue(a) * share + Color.blue(b) * (1 - share)));
    }

    /** The same hue at full brightness, as a lit tube would show it. */
    private static int glow(int colour, float saturation) {
        float[] hsv = new float[3];
        Color.colorToHSV(colour, hsv);
        return Color.HSVToColor(new float[] {hsv[0], saturation, 1});
    }

    private int tubeColour(int turn) {
        return tubeColours[turn % tubeColours.length];
    }

    /** A glowing box in the Crayon and Neon styles, the turn-th colour of the set. */
    private Drawable tube(int turn, int radiusDp) {
        return tube(turn, radiusDp, false);
    }

    /** Neon's edge runs from one of its colours into the other; crayon draws in one at a time. */
    private Drawable tube(int turn, int radiusDp, boolean strong) {
        int from = tubeColour(turn);
        boolean neonStyle = tubeColours == NEON_COLOURS;
        int to = neonStyle ? tubeColour(turn + 1) : from;
        float line = getResources().getDisplayMetrics().density * (strong ? 2.5f : 1.2f);
        // Crayon's halo is narrower and fainter than neon's.
        int halo = raw(neonStyle ? 5 : 3) + (strong ? raw(1) : 0);
        return new NeonShape(from, to, night, dp(radiusDp), line, halo, neonStyle ? 20 : 8);
    }

    /** A filled pill or box; in the tube styles a glowing one instead. */
    private Drawable box(int colour, int radiusDp, int turn) {
        return tubes ? tube(turn, radiusDp) : round(colour, radiusDp);
    }

    /** Rebuilds the screen when light and dark swap; the browser's pages stay loaded. */
    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (isFinishing() || moveToOtherScreen()) return;
        // A new density means the window went to another screen; everything is sized for the old.
        if (isNight(config) != night || config.densityDpi != densityDpi) recreate();
        // A pane made wider or narrower takes a different number of bookmark cards across.
        else if (newTabScroll != null && browser.tab().url.isEmpty()) fillNewTabPage();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("screen", screen);
    }

    /** The page fills the pane; the toolbar floats over it. */
    private View buildBrowser() {
        // Any touch or scroll in the browser brings the floating buttons back.
        FrameLayout frame = new FrameLayout(this) {
            @Override public boolean dispatchTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) swipedAway = false;
                boolean handled = super.dispatchTouchEvent(event);
                if (!swipedAway) wake();
                return handled;
            }

            @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                boolean handled = super.dispatchGenericMotionEvent(event);
                wake();
                return handled;
            }
        };
        frame.setBackgroundColor(surface);

        // A side bar takes its own space, and the page sits beside it.
        int side = 0;
        if (rail) side = dp(56);

        // So does a bar of tabs, on whichever edge it has.
        insets.set(side, 0, 0, 0);
        int across = dp(48);
        int down = dp(52);
        if (stripAt == STRIP_TOP) insets.top = across;
        else if (stripAt == STRIP_BOTTOM) insets.bottom = across;
        else if (stripAt == STRIP_LEFT) insets.left += down;
        else if (stripAt == STRIP_RIGHT) insets.right = down;

        webHolder = fittingHolder();
        frame.addView(webHolder, inPage(match()));

        newTabPage = column();
        newTabScroll = scroller(newTabPage);
        if (tubes && night) newTabScroll.setBackgroundColor(Color.BLACK);
        frame.addView(newTabScroll, inPage(match()));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(ColorStateList.valueOf(accent));
        frame.addView(progress, inPage(dp(3)));

        stripList = null;
        if (stripAt == STRIP_TOP || stripAt == STRIP_BOTTOM) {
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(match(), across,
                    stripAt == STRIP_TOP ? Gravity.TOP : Gravity.BOTTOM);
            p.leftMargin = side;
            frame.addView(buildStrip(false), p);
        } else if (stripAt == STRIP_LEFT || stripAt == STRIP_RIGHT) {
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(down, match(),
                    stripAt == STRIP_LEFT ? Gravity.LEFT : Gravity.RIGHT);
            if (stripAt == STRIP_LEFT) p.leftMargin = side;
            frame.addView(buildStrip(true), p);
        }

        miniBar = null;
        if (!rail) {
            miniBar = buildMiniBar();
            FrameLayout.LayoutParams miniParams = new FrameLayout.LayoutParams(wrap(), wrap(),
                    (barTop ? Gravity.TOP : Gravity.BOTTOM) | (barLeft ? Gravity.LEFT : Gravity.RIGHT));
            miniParams.setMargins(dp(8) + insets.left, dp(8) + insets.top,
                    dp(8) + insets.right, dp(8) + insets.bottom);
            frame.addView(miniBar, miniParams);
        } else {
            frame.addView(buildSideBar(), new FrameLayout.LayoutParams(side, match(), Gravity.LEFT));
        }

        scrim = new View(this);
        // Light, because the blurred page already sets the cards apart.
        scrim.setBackgroundColor(Color.argb(glass ? 30 : 50, 0, 0, 0));
        scrim.setOnClickListener(v -> expand(false));
        // Starts beside the side bar, so that its buttons stay usable while the toolbar is open.
        frame.addView(scrim, inPage(match()));

        popup = buildPopup();
        FrameLayout.LayoutParams popupParams = new FrameLayout.LayoutParams(match(), wrap(),
                (barTop ? Gravity.TOP : Gravity.BOTTOM) | (barLeft ? Gravity.LEFT : Gravity.RIGHT));
        popupParams.setMargins(insets.left, insets.top, insets.right, insets.bottom);
        frame.addView(popup, popupParams);

        screenPage = column();
        screenScroll = scroller(screenPage);
        screenScroll.setClickable(true);
        frame.addView(screenScroll, new FrameLayout.LayoutParams(match(), match()));

        popup.setVisibility(View.GONE);
        scrim.setVisibility(View.GONE);
        if (miniBar != null) miniBar.setVisibility(View.GONE);
        return frame;
    }

    /** The phone's controls while the car shows the page: the open toolbar, full screen. */
    private View buildRemote() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(surface);

        LinearLayout column = column();
        TextView hint = text("Controlling your car screen", 13, muted);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(8), 0, 0);
        column.addView(hint, new LinearLayout.LayoutParams(match(), wrap()));
        popup = buildPopup();
        column.addView(popup, new LinearLayout.LayoutParams(match(), 0, 1));
        frame.addView(column, new FrameLayout.LayoutParams(match(), match()));

        screenPage = column();
        screenScroll = scroller(screenPage);
        screenScroll.setClickable(true);
        frame.addView(screenScroll, new FrameLayout.LayoutParams(match(), match()));
        return frame;
    }

    /** Sizes the page whenever this is laid out. */
    private FrameLayout fittingHolder() {
        return new FrameLayout(this) {
            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                browser.fit(r - l);
            }
        };
    }

    /** Lays a view over the page's own area, clear of the bars. */
    private FrameLayout.LayoutParams inPage(int height) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(match(), height, Gravity.TOP);
        p.setMargins(insets.left, insets.top, insets.right, insets.bottom);
        return p;
    }

    /** Tabs that stay on screen: icon and name in a row, or icons alone down a side. */
    private View buildStrip(boolean vertical) {
        stripShown = null;
        openChip = null;
        barAddress = null;
        barStar = null;
        stripList = new LinearLayout(this);
        stripList.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        stripList.setGravity(vertical ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
        stripList.setPadding(dp(4), dp(4), dp(4), dp(4));
        FrameLayout scroll = vertical ? new ScrollView(this) : new HorizontalScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(stripList, new FrameLayout.LayoutParams(
                vertical ? match() : wrap(), vertical ? wrap() : match()));
        if (vertical) {
            scroll.setBackgroundColor(night ? Color.BLACK : variant);
            return scroll;
        }
        LinearLayout row = new LinearLayout(this);
        row.setBackgroundColor(night ? Color.BLACK : variant);
        // Takes the first focus, so that the address field does not have it from the start.
        row.setFocusableInTouchMode(true);
        View pill = addressBar();
        pill.setBackground(tubes ? tube(0, 20) : round(surface, 20));
        barAddress.setOnFocusChangeListener((v, focused) -> {
            if (!focused) ((EditText) v).setText(browser.tab().url);
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, match(), 2);
        p.setMargins(dp(4), dp(4), 0, dp(4));
        row.addView(pill, p);
        row.addView(scroll, new LinearLayout.LayoutParams(0, match(), 3));
        return row;
    }

    private void closeTab(Browser.Tab tab) {
        int now = browser.tabs.indexOf(tab);
        if (now >= 0) browser.close(now);
    }

    /** A popover beside a side bar's tab: its address bar and star, and Close tab. */
    private void openTabMenu(View chip, Browser.Tab tab) {
        dismissClose();
        LinearLayout card = column();
        card.setPadding(dp(8), dp(8), dp(8), dp(4));
        GradientDrawable shape = round(surface, 16);
        shape.setStroke(raw(1), outline);
        card.setBackground(shape);
        card.setFocusableInTouchMode(true);

        View pill = addressBar();
        pill.setBackground(round(variant, 20));
        card.addView(pill, new LinearLayout.LayoutParams(match(), dp(42)));
        showAddress(barAddress, barStar, tab);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), 0, dp(12), 0);
        ImageView cross = new ImageView(this);
        cross.setImageResource(R.drawable.ic_close);
        cross.setImageTintList(ColorStateList.valueOf(ink));
        row.addView(cross, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView label = text("Close tab", 14, ink);
        label.setPadding(dp(8), 0, 0, 0);
        row.addView(label);
        row.setOnClickListener(v -> {
            dismissClose();
            closeTab(tab);
        });
        card.addView(row, new LinearLayout.LayoutParams(match(), dp(44)));

        int width = Math.min(dp(360), root.getWidth() - insets.left - insets.right - dp(16));
        card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        closing = tab;
        closePopup = new PopupWindow(card, width, card.getMeasuredHeight(), true);
        // A tap anywhere else puts it away.
        closePopup.setOutsideTouchable(true);
        closePopup.setElevation(dp(6));
        closePopup.setInputMethodMode(PopupWindow.INPUT_METHOD_NEEDED);
        closePopup.setOnDismissListener(() -> {
            barAddress = null;
            barStar = null;
        });
        int beside = stripAt == STRIP_LEFT ? chip.getWidth() + dp(4) : -width - dp(4);
        closePopup.showAsDropDown(chip, beside, -chip.getHeight());
    }

    private void dismissClose() {
        if (closePopup != null) closePopup.dismiss();
        closePopup = null;
        closing = null;
    }

    private void fillStrip() {
        if (stripList == null) return;
        // The offer to close goes if some other tab is now the open one.
        if (closing != null && closing != browser.tab()) dismissClose();
        stripList.removeAllViews();
        boolean vertical = stripList.getOrientation() == LinearLayout.VERTICAL;
        for (int i = 0; i < browser.tabs.size(); i++) {
            Browser.Tab tab = browser.tabs.get(i);
            boolean open = i == browser.current;
            String name = tab.url.isEmpty() ? "New tab" : tab.label();
            LinearLayout chip = new LinearLayout(this);
            chip.setGravity(Gravity.CENTER);
            GradientDrawable shape = round(open ? surface : Color.TRANSPARENT, 12);
            if (open) shape.setStroke(dp(2), accent);
            chip.setBackground(tubes ? tube(i, 12, open) : shape);
            chip.setContentDescription(name);
            chip.setOnClickListener(v -> {
                int now = browser.tabs.indexOf(tab);
                if (now < 0) return;
                // A side bar has no room for a button on each tab: the open one offers it.
                if (vertical && now == browser.current) {
                    openTabMenu(v, tab);
                    return;
                }
                expand(false);
                browser.select(now);
            });
            chip.addView(tabBadge(tab, i, 28),
                    new LinearLayout.LayoutParams(cardDp(28), cardDp(28)));
            LinearLayout.LayoutParams p;
            if (vertical) {
                p = new LinearLayout.LayoutParams(match(), dp(44));
                p.bottomMargin = dp(4);
            } else {
                TextView label = cardText(name, 14, ink);
                label.setMaxWidth(dp(120));
                label.setPadding(dp(8), 0, 0, 0);
                chip.addView(label, new LinearLayout.LayoutParams(wrap(), wrap()));
                chip.setPadding(dp(8), 0, dp(2), 0);
                ImageButton close = icon(R.drawable.ic_close, "Close " + name, v -> closeTab(tab));
                close.setPadding(dp(7), dp(7), dp(7), dp(7));
                chip.addView(close, new LinearLayout.LayoutParams(dp(32), match()));
                p = new LinearLayout.LayoutParams(wrap(), match());
                p.rightMargin = dp(4);
            }
            stripList.addView(chip, p);
            if (open) openChip = chip;
            // Brings a newly chosen tab into view, without undoing the user's own scrolling.
            if (open && tab != stripShown) {
                stripShown = tab;
                chip.post(() -> chip.requestRectangleOnScreen(
                        new Rect(0, 0, chip.getWidth(), chip.getHeight()), true));
            }
        }
        ImageButton add = icon(R.drawable.ic_add, "New tab", v -> {
            if (openNewTab()) expand(false);
        });
        stripList.addView(add, new LinearLayout.LayoutParams(dp(40), dp(40)));
    }

    /** The floating buttons stood on end in a strip of their own. */
    private View buildSideBar() {
        LinearLayout bar = column();
        bar.setGravity(Gravity.CENTER_HORIZONTAL);
        bar.setPadding(0, dp(8), 0, dp(8));
        bar.setBackgroundColor(night ? Color.BLACK : variant);
        addButton(bar, R.drawable.ic_home, "Home", v -> openHome());
        addNav(bar, mini);
        // What it opens here is the address bar and the tabs, so it shows a sliding panel.
        sideToggle = addButton(bar, R.drawable.ic_panel, "Address and tabs", v -> expand(!expanded));
        // A bar of tabs does its work.
        if (stripAt != STRIP_HIDDEN) sideToggle.setVisibility(View.GONE);
        // Settings sits apart, at the foot of the bar.
        bar.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        addButton(bar, R.drawable.ic_settings, "Settings", v -> openScreen(SETTINGS));
        // At the largest sizes on a short screen the buttons do not all fit, so it scrolls.
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(bar);
        return scroll;
    }

    private View buildMiniBar() {
        // Swiping up or down on the buttons puts them away at once.
        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        LinearLayout bar = new LinearLayout(this) {
            private float downX;
            private float downY;

            @Override public boolean dispatchTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downX = event.getRawX();
                    downY = event.getRawY();
                } else if (!swipedAway && event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dx = Math.abs(event.getRawX() - downX);
                    float dy = Math.abs(event.getRawY() - downY);
                    if (dy > slop && dy > dx) {
                        swipedAway = true;
                        // So that the button under the finger is not also pressed.
                        MotionEvent cancel = MotionEvent.obtain(event);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                        removeCallbacks(hideMini);
                        slideMiniAway();
                    }
                }
                return swipedAway || super.dispatchTouchEvent(event);
            }
        };
        // Takes the touch on its own padding too, so a swipe can start anywhere on it.
        bar.setClickable(true);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        Drawable shape = panel(surface, 26);
        if (!glass && !tubes) ((GradientDrawable) shape).setStroke(raw(1), outline);
        bar.setBackground(shape);
        bar.setElevation(lift(6));
        // A bar of tabs has the address, so the panel's button gives way to Home and Settings.
        if (stripAt == STRIP_HIDDEN) {
            addNav(bar, mini);
            addButton(bar, R.drawable.ic_expand, "Expand toolbar", v -> expand(true));
        } else {
            addButton(bar, R.drawable.ic_home, "Home", v -> openHome());
            addNav(bar, mini);
            addButton(bar, R.drawable.ic_settings, "Settings", v -> openScreen(SETTINGS));
        }
        return bar;
    }

    private void addNav(LinearLayout bar, Nav nav) {
        nav.back = addButton(bar, R.drawable.ic_back, "Back", v -> {
            WebView web = browser.tab().web;
            if (web != null && web.canGoBack()) web.goBack();
        });
        nav.forward = addButton(bar, R.drawable.ic_forward, "Forward", v -> {
            WebView web = browser.tab().web;
            if (web != null && web.canGoForward()) web.goForward();
        });
        nav.reload = addButton(bar, R.drawable.ic_reload, "Refresh", v -> {
            WebView web = browser.tab().web;
            if (web == null) return;
            if (browser.tab().progress < 100) web.stopLoading();
            else web.reload();
        });
    }

    private ImageButton addButton(LinearLayout bar, int drawable, String description,
            View.OnClickListener onClick) {
        ImageButton button = icon(drawable, description, onClick);
        bar.addView(button, new LinearLayout.LayoutParams(dp(40), dp(40)));
        return button;
    }

    /** Three rows: navigation; home, address and settings; tabs. The side bar has all but the address. */
    private LinearLayout buildPopup() {
        LinearLayout card = column();
        card.setPadding(dp(8), dp(6), dp(8), dp(8));

        // The side bar stays on screen with these, so only floating buttons need them repeated.
        if (!rail) {
            LinearLayout first = new LinearLayout(this);
            addNav(first, full);
            first.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            if (!isRemote()) {
                addButton(first, R.drawable.ic_collapse, "Collapse toolbar", v -> expand(false));
            }
            card.addView(first, new LinearLayout.LayoutParams(match(), wrap()));
        }

        LinearLayout second = new LinearLayout(this);
        second.setGravity(Gravity.CENTER_VERTICAL);
        second.setPadding(0, dp(2), 0, 0);
        if (!rail) {
            addButton(second, R.drawable.ic_home, "Home", v -> openHome());
        }
        second.addView(buildAddress(), new LinearLayout.LayoutParams(0, dp(42), 1));
        if (!rail) {
            addButton(second, R.drawable.ic_settings, "Settings", v -> openScreen(SETTINGS));
        }
        card.addView(second, new LinearLayout.LayoutParams(match(), wrap()));

        // Each tab is its own card. Only this list scrolls, so + below it stays in reach.
        tabList = column();
        tabList.setPadding(dp(6), dp(4), dp(6), dp(4));
        ScrollView tabs = new ScrollView(this);
        tabs.addView(tabList);

        ImageButton add = icon(R.drawable.ic_add, "New tab", v -> {
            if (openNewTab()) expand(false);
        });
        add.setBackground(tubes ? tube(1, 24) : panel(surface, 24));
        add.setElevation(lift(6));

        // Capped, so that on a full-width screen the toolbar stays in its corner.
        LinearLayout all = new LinearLayout(this) {
            @Override protected void onMeasure(int width, int height) {
                int most = dp(480);
                if (MeasureSpec.getSize(width) > most) {
                    width = MeasureSpec.makeMeasureSpec(most, MeasureSpec.EXACTLY);
                }
                super.onMeasure(width, height);
            }
        };
        all.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bar = new LinearLayout.LayoutParams(match(), wrap());
        bar.setMargins(dp(6), dp(barTop ? 6 : 4), dp(6), dp(barTop ? 4 : 6));
        // The weight makes the list, not the button, give way when the tabs do not fit.
        LinearLayout.LayoutParams list = new LinearLayout.LayoutParams(match(), wrap(), 1);
        LinearLayout.LayoutParams plus = new LinearLayout.LayoutParams(dp(48), dp(48));
        plus.gravity = Gravity.CENTER_HORIZONTAL;
        plus.setMargins(0, dp(barTop ? 2 : 8), 0, dp(barTop ? 8 : 2));
        View toolbar = floatingCard(card, 24);
        if (barTop) {
            all.addView(toolbar, bar);
            all.addView(tabs, list);
            all.addView(add, plus);
        } else {
            all.addView(add, plus);
            all.addView(tabs, list);
            all.addView(toolbar, bar);
        }
        return all;
    }

    private View floatingCard(View card, int radius) {
        card.setBackground(panel(surface, radius));
        card.setElevation(lift(6));
        card.setClipToOutline(true);
        // Without this a tap between the buttons falls through and closes the popup.
        card.setClickable(true);
        return card;
    }

    /** The panel's address bar, with its star. */
    private View buildAddress() {
        // The tab bar's own, built before the panel, must be kept.
        EditText stripAddress = barAddress;
        ImageButton stripStar = barStar;
        View pill = addressBar();
        address = barAddress;
        star = barStar;
        barAddress = stripAddress;
        barStar = stripStar;
        return pill;
    }

    /** An address field and bookmark star; they are left in barAddress and barStar. */
    private View addressBar() {
        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER_VERTICAL);

        EditText input = field("Search or type URL",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setBackground(null);
        input.setPadding(dp(16), 0, dp(4), 0);
        input.setSelectAllOnFocus(true);
        input.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setOnEditorActionListener((v, action, event) -> {
            String url = Web.toUrl(input.getText().toString());
            if (url.isEmpty()) return true;
            expand(false);
            hideKeyboard();
            dismissClose();
            browser.open(url);
            return true;
        });
        pill.addView(input, new LinearLayout.LayoutParams(0, match(), 1));

        ImageButton mark = icon(R.drawable.ic_star, "Bookmark this page",
                v -> browser.toggleBookmark());
        pill.addView(mark, new LinearLayout.LayoutParams(dp(40), dp(40)));
        barAddress = input;
        barStar = mark;
        return pill;
    }

    private void expand(boolean open) {
        expand(open, true);
    }

    /** Grows the toolbar out of the floating buttons' corner, or shrinks it back. */
    private void expand(boolean open, boolean animate) {
        if (!open) hideKeyboard();
        // The phone's remote is always open.
        if (isRemote()) return;
        boolean moving = animate && expanded != open && root != null && root.isLaidOut();
        expanded = open;
        popup.animate().cancel();
        scrim.animate().cancel();
        if (open) {
            popup.setVisibility(View.VISIBLE);
            scrim.setVisibility(View.VISIBLE);
            if (moving) {
                popup.setAlpha(0f);
                scrim.setAlpha(0f);
                // The popup has no size until it has been laid out once.
                beforeNextDraw(popup, () -> {
                    if (!expanded) return;
                    setPopupPivot();
                    popup.setScaleX(0.85f);
                    popup.setScaleY(0.85f);
                    popup.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(MOTION_MS)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    scrim.animate().alpha(1f).setDuration(MOTION_MS).start();
                });
            } else {
                popup.setAlpha(1f);
                popup.setScaleX(1f);
                popup.setScaleY(1f);
                scrim.setAlpha(1f);
            }
        } else if (moving) {
            setPopupPivot();
            popup.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setDuration(MOTION_MS)
                    .withEndAction(() -> popup.setVisibility(View.GONE)).start();
            scrim.animate().alpha(0f).setDuration(MOTION_MS)
                    .withEndAction(() -> scrim.setVisibility(View.GONE)).start();
        } else {
            popup.setVisibility(View.GONE);
            scrim.setVisibility(View.GONE);
        }
        updateBlur(moving);
        if (open) removeMini();
        else wake();
    }

    private static void beforeNextDraw(View view, Runnable action) {
        view.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                view.getViewTreeObserver().removeOnPreDrawListener(this);
                action.run();
                return true;
            }
        });
    }

    private void setPopupPivot() {
        popup.setPivotX(barLeft ? 0 : popup.getWidth());
        popup.setPivotY(barTop ? 0 : popup.getHeight());
    }

    private void updateBlur(boolean animate) {
        if (isRemote()) return;
        float target = expanded || glass && screen != null ? dp(12) : 0;
        if (target == blurTarget && (animate || blurAnimator != null)) return;
        blurTarget = target;
        if (blurAnimator != null) blurAnimator.cancel();
        blurAnimator = null;
        if (!animate) {
            setBlur(target);
            return;
        }
        blurAnimator = ValueAnimator.ofFloat(blurRadius, target);
        blurAnimator.setDuration(MOTION_MS);
        blurAnimator.addUpdateListener(a -> setBlur((float) a.getAnimatedValue()));
        blurAnimator.start();
    }

    private void setBlur(float radius) {
        blurRadius = radius;
        RenderEffect blur = radius < 0.5f
                ? null : RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP);
        webHolder.setRenderEffect(blur);
        newTabScroll.setRenderEffect(blur);
    }

    /** Takes the floating buttons away while something else has the screen. */
    private void removeMini() {
        if (miniBar == null) return;
        miniBar.removeCallbacks(hideMini);
        miniBar.animate().cancel();
        miniBar.setVisibility(View.GONE);
        miniHidden = false;
    }

    /** Shows the floating buttons and restarts the wait before they slide away. */
    private void wake() {
        if (miniBar == null) return;
        miniBar.removeCallbacks(hideMini);
        if (expanded || screen != null) return;
        if (miniHidden || miniBar.getVisibility() != View.VISIBLE) {
            miniBar.animate().cancel();
            if (!miniHidden) {
                miniBar.setTranslationY(0);
                miniBar.setAlpha(0f);
            }
            miniHidden = false;
            miniBar.setVisibility(View.VISIBLE);
            miniBar.animate().translationY(0).alpha(1f).setDuration(MOTION_MS)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        if (hideSeconds > 0) miniBar.postDelayed(hideMini, hideSeconds * 1000L);
    }

    private void slideMiniAway() {
        if (miniBar == null || expanded || screen != null) return;
        miniHidden = true;
        float away = miniBar.getHeight() + dp(8) + raw(12) + (barTop ? insets.top : insets.bottom);
        miniBar.animate().cancel();
        miniBar.animate().translationY(barTop ? -away : away).setDuration(MOTION_MS)
                .withEndAction(() -> miniBar.setVisibility(View.INVISIBLE)).start();
    }

    /** Home takes the open tab's place. The phone's remote has no page, so it lays it over. */
    private void openHome() {
        if (isRemote()) {
            openScreen(HOME);
            return;
        }
        expand(false);
        dismissClose();
        screen = null;
        browser.goHome();
    }

    private void openScreen(String name) {
        screen = name;
        expand(false, false);
        removeMini();
        screenScroll.scrollTo(0, 0);
        onBrowserChanged();
    }

    private void closeScreen() {
        screen = null;
        onBrowserChanged();
    }

    private boolean openNewTab() {
        boolean opened = browser.newTab();
        if (!opened) Toast.makeText(this, "Close a tab first", Toast.LENGTH_SHORT).show();
        return opened;
    }

    /** Slides the card out sideways, closes the gap, then closes the tab. */
    private void dismissCard(View card, Browser.Tab tab) {
        LinearLayout.LayoutParams size = (LinearLayout.LayoutParams) card.getLayoutParams();
        int height = size.height;
        int gap = size.bottomMargin;
        card.setEnabled(false);
        movingCards++;
        ValueAnimator leave = ValueAnimator.ofFloat(0f, 1f);
        leave.setDuration(MOTION_MS);
        leave.addUpdateListener(a -> {
            float done = (float) a.getAnimatedValue();
            float slid = Math.min(1f, done / 0.6f);
            float closed = Math.max(0f, (done - 0.4f) / 0.6f);
            card.setTranslationX((barLeft ? -1 : 1) * card.getWidth() * slid);
            card.setAlpha(1f - slid);
            size.height = Math.round(height * (1f - closed));
            size.bottomMargin = Math.round(gap * (1f - closed));
            card.setLayoutParams(size);
        });
        leave.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                movingCards--;
                int index = browser.tabs.indexOf(tab);
                if (index >= 0) browser.close(index);
            }
        });
        leave.start();
    }

    @Override public void onShared() {
        screen = null;
        expand(false, false);
    }

    @Override public void onBrowserChanged() {
        Browser.Tab tab = browser.tab();
        if (!isRemote()) {
            if (started) attachPage();
            webHolder.requestLayout();
            newTabScroll.setVisibility(tab.url.isEmpty() ? View.VISIBLE : View.GONE);
            if (tab.url.isEmpty()) fillNewTabPage();
        }

        showAddress(address, star, tab);
        showAddress(barAddress, barStar, tab);
        fillTabs();
        fillStrip();

        screenScroll.setVisibility(screen == null ? View.GONE : View.VISIBLE);
        // A glass page is see-through, and the side bar behind it would show through its title.
        if (rail) {
            ((View) sideToggle.getParent()).setVisibility(
                    screen == null ? View.VISIBLE : View.INVISIBLE);
        }
        if (screen != null) removeMini();
        // Page updates arrive often; they must not bring back buttons that have hidden.
        else if (!expanded && miniBar != null && miniBar.getVisibility() == View.GONE) wake();
        updateBlur(false);
        if (HOME.equals(screen)) {
            screenHeader("Home");
            fillHome(screenPage, 0);
        }
        else if (SETTINGS.equals(screen)) fillSettings();
        onProgress();
    }

    private void showAddress(EditText field, ImageButton mark, Browser.Tab tab) {
        if (field == null) return;
        if (!field.hasFocus()) field.setText(tab.url);
        boolean saved = browser.isBookmarked(tab.url);
        mark.setImageResource(saved ? R.drawable.ic_star_filled : R.drawable.ic_star);
        mark.setImageTintList(saved ? null : ColorStateList.valueOf(ink));
    }

    @Override public void onProgress() {
        Browser.Tab tab = browser.tab();
        boolean loading = tab.web != null && tab.progress < 100;
        // The phone's remote has no page, so no loading bar either.
        if (progress != null) {
            progress.setProgress(tab.progress);
            progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        for (Nav nav : new Nav[] {mini, full}) {
            // With the side bar, the toolbar has no navigation row of its own.
            if (nav.reload == null) continue;
            nav.reload.setImageResource(loading ? R.drawable.ic_close : R.drawable.ic_reload);
            setUsable(nav.back, tab.web != null && tab.web.canGoBack());
            setUsable(nav.forward, tab.web != null && tab.web.canGoForward());
        }
    }

    private void fillTabs() {
        if (movingCards > 0) return;
        tabList.removeAllViews();
        for (int i = 0; i < browser.tabs.size(); i++) {
            final int index = i;
            Browser.Tab tab = browser.tabs.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(cardDp(12), 0, cardDp(8), 0);
            Drawable shape = panel(surface, 16);
            if (tubes) {
                // The open tab's tube is twice as thick.
                shape = tube(index, 16, index == browser.current);
            } else if (index == browser.current) {
                ((GradientDrawable) shape).setStroke(dp(2), accent);
            }
            card.setBackground(shape);
            card.setElevation(lift(4));
            card.setOnClickListener(v -> {
                int now = browser.tabs.indexOf(tab);
                if (now < 0) return;
                browser.select(now);
                expand(false);
            });

            // Laid out like a bookmark: large icon, name in bold, site underneath.
            card.addView(tabBadge(tab, i, 56), new LinearLayout.LayoutParams(cardDp(56), cardDp(56)));

            LinearLayout info = column();
            info.setPadding(cardDp(16), 0, cardDp(6), 0);
            TextView title = cardText(tab.label(), 18, ink);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            info.addView(title);
            info.addView(cardText(tab.url.isEmpty() ? "Search or type URL" : domain(tab.url),
                    13, muted));
            card.addView(info, new LinearLayout.LayoutParams(0, wrap(), 1));

            ImageButton close = icon(R.drawable.ic_close, "Close tab", v -> {
                v.setEnabled(false);
                dismissCard(card, tab);
            });
            close.setPadding(cardDp(9), cardDp(9), cardDp(9), cardDp(9));
            card.addView(close, new LinearLayout.LayoutParams(cardDp(38), cardDp(38)));

            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(match(), dp(76));
            if (i < browser.tabs.size() - 1) p.bottomMargin = dp(8);
            tabList.addView(card, p);
        }
    }

    /** The tab's picture: its own icon, else as a bookmark would have it. */
    private View tabBadge(Browser.Tab tab, int index, int size) {
        if (tab.icon == null && !tab.url.isEmpty()) {
            return badge(new Web.Bookmark(tab.label(), tab.url), index, size);
        }
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(round(variant, size / 2));
        ImageView image = new ImageView(this);
        if (tab.icon != null) {
            image.setImageBitmap(tab.icon);
        } else {
            image.setImageResource(R.drawable.ic_page);
            image.setImageTintList(ColorStateList.valueOf(muted));
        }
        badge.addView(image, new FrameLayout.LayoutParams(cardDp(size * 3 / 5), cardDp(size * 3 / 5),
                Gravity.CENTER));
        return badge;
    }

    /**
     * Like dp(), for the pictures and buttons on cards. On a narrow screen they stop growing at
     * the default size, or they would leave no room for the names beside them.
     */
    private int cardDp(int value) {
        boolean narrow = getResources().getConfiguration().screenWidthDp < 600;
        return raw(value) * (narrow ? Math.min(scale, DEFAULT_SIZE) : scale) / 100;
    }

    /** A single line that stops growing at Large on a narrow screen, so that it stays whole. */
    private TextView cardText(String value, int sp, int colour) {
        TextView view = oneLine(value, sp, colour);
        if (getResources().getConfiguration().screenWidthDp < 600) {
            view.setTextSize(sp * Math.min(scale, 140) / 100f);
        }
        return view;
    }

    /** The site's icon, or its first letter on a coloured circle. */
    private View badge(Web.Bookmark bookmark, int index, int size) {
        FrameLayout badge = new FrameLayout(this);
        Bitmap bitmap = browser.iconFor(bookmark.url);
        if (bitmap != null) {
            badge.setBackground(round(variant, size));
            ImageView image = new ImageView(this);
            image.setImageBitmap(bitmap);
            badge.addView(image, new FrameLayout.LayoutParams(
                    cardDp(size * 3 / 5), cardDp(size * 3 / 5), Gravity.CENTER));
        } else {
            int[] colours = {RED, BLUE, GREEN, YELLOW};
            badge.setBackground(round(colours[index % colours.length], size));
            String name = name(bookmark);
            TextView letter = text(name.substring(0, name.offsetByCodePoints(0, 1))
                    .toUpperCase(), size * 2 / 5, Color.WHITE);
            letter.setGravity(Gravity.CENTER);
            badge.addView(letter, new FrameLayout.LayoutParams(match(), match()));
        }
        if (tubes) badge.setBackground(tube(index, size / 2));
        badge.setLayoutParams(new LinearLayout.LayoutParams(cardDp(size), cardDp(size)));
        return badge;
    }

    private void fillNewTabPage() {
        newTabPage.removeAllViews();
        newTabPage.setGravity(Gravity.CENTER_HORIZONTAL);
        newTabPage.setPadding(cardDp(8), 0, cardDp(8), cardDp(8));
        // Clear of the floating buttons, where there are any.
        fillHome(newTabPage, rail ? 16 : 68);
    }

    /** The home page: a search box and the bookmarks as big cards, the last one adding more. */
    private void fillHome(LinearLayout page, int top) {
        TextView search = text("Search or type URL", 14, muted);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setPadding(dp(20), 0, dp(20), 0);
        search.setBackground(box(variant, 24, 1));
        search.setOnClickListener(v -> {
            if (screen != null) closeScreen();
            EditText field = address;
            if (stripAt == STRIP_HIDDEN) {
                expand(true);
            } else {
                // A side bar keeps its address bar in the open tab's popover.
                if (barAddress == null && openChip != null) openTabMenu(openChip, browser.tab());
                field = barAddress;
            }
            if (field == null) return;
            field.requestFocus();
            getSystemService(InputMethodManager.class).showSoftInput(field, 0);
        });
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(match(), dp(48));
        searchParams.setMargins(dp(24), dp(top), dp(24), dp(12));
        page.addView(search, searchParams);

        // As many big cards across as fit: two on a phone or a narrow pane, up to four.
        int width = Math.round(getResources().getConfiguration().screenWidthDp
                * getResources().getDisplayMetrics().density);
        int columns = Math.max(2, Math.min(4, width / dp(180)));
        LinearLayout row = null;
        int cards = browser.bookmarks.size() + 1;
        for (int i = 0; i < cards; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                page.addView(row, new LinearLayout.LayoutParams(match(), wrap()));
            }
            View card = i < browser.bookmarks.size()
                    ? bookmarkCard(browser.bookmarks.get(i), i) : addCard(i);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, match(), 1);
            p.setMargins(cardDp(6), cardDp(6), cardDp(6), cardDp(6));
            row.addView(card, p);
        }
        // Keeps the cards of a short last row the same width as the rest.
        for (int i = cards; i % columns != 0; i++) {
            // Every card in a row must fill it, or a LinearLayout gives the row no height.
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, match(), 1);
            p.setMargins(cardDp(6), 0, cardDp(6), 0);
            row.addView(new View(this), p);
        }
    }

    private LinearLayout cardColumn(int index) {
        LinearLayout card = column();
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(cardDp(8), cardDp(16), cardDp(8), cardDp(14));
        card.setBackground(tubes ? tube(index, 16) : panel(variant, 16));
        return card;
    }

    /** A bookmark, with its delete button in the top right corner. */
    private View bookmarkCard(Web.Bookmark bookmark, int index) {
        LinearLayout card = cardColumn(index);
        card.setOnClickListener(v -> openBookmark(bookmark));
        card.addView(badge(bookmark, index, 72));

        TextView label = cardText(name(bookmark), 18, ink);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, cardDp(10), 0, 0);
        card.addView(label, new LinearLayout.LayoutParams(match(), wrap()));
        TextView site = cardText(domain(bookmark.url), 13, muted);
        site.setGravity(Gravity.CENTER);
        card.addView(site, new LinearLayout.LayoutParams(match(), wrap()));

        FrameLayout holder = new FrameLayout(this);
        holder.addView(card, new FrameLayout.LayoutParams(match(), match()));
        ImageButton delete = icon(R.drawable.ic_delete, "Delete " + name(bookmark),
                v -> confirmDelete(bookmark));
        delete.setPadding(cardDp(9), cardDp(9), cardDp(9), cardDp(9));
        // Above the card, which is raised in some styles.
        delete.setElevation(dp(8));
        delete.setOutlineProvider(null);
        holder.addView(delete, new FrameLayout.LayoutParams(
                cardDp(40), cardDp(40), Gravity.TOP | Gravity.RIGHT));
        return holder;
    }

    private View addCard(int index) {
        LinearLayout card = cardColumn(index);
        card.setGravity(Gravity.CENTER);
        card.setOnClickListener(v -> editBookmark(null));
        ImageView plus = new ImageView(this);
        plus.setImageResource(R.drawable.ic_add);
        plus.setImageTintList(ColorStateList.valueOf(ink));
        plus.setBackground(round(variant, 36));
        plus.setPadding(cardDp(20), cardDp(20), cardDp(20), cardDp(20));
        card.addView(plus, new LinearLayout.LayoutParams(cardDp(72), cardDp(72)));
        TextView label = cardText("Add bookmark", 16, ink);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, cardDp(10), 0, 0);
        card.addView(label, new LinearLayout.LayoutParams(match(), wrap()));
        return card;
    }

    private void openBookmark(Web.Bookmark bookmark) {
        screen = null;
        expand(false);
        browser.open(bookmark.url);
    }

    /** Title bar with a close arrow, shared by the bookmarks and settings screens. */
    private LinearLayout screenHeader(String title) {
        screenPage.removeAllViews();
        // The tube styles glow on black; settings keep the theme's own background.
        int behind = tubes && night && !SETTINGS.equals(screen) ? Color.BLACK : surface;
        screenScroll.setBackgroundColor(behind);
        screenPage.setPadding(cardDp(8), cardDp(8), cardDp(8), cardDp(8));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(8));
        addButton(header, R.drawable.ic_back, "Close " + title, v -> closeScreen());
        TextView heading = cardText(title, 20, ink);
        heading.setPadding(dp(8), 0, 0, 0);
        header.addView(heading, new LinearLayout.LayoutParams(0, wrap(), 1));
        screenPage.addView(header, new LinearLayout.LayoutParams(match(), wrap()));
        // Stays at the top while the list scrolls under it, like Chrome's title bar.
        pinHeader(header, screenScroll.getScrollY());
        screenScroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> pinHeader(header, y));
        return header;
    }

    private void pinHeader(View header, int scrolled) {
        int shift = Math.max(0, scrolled - dp(8));
        header.setTranslationY(shift);
        // Solid only while rows pass under it, so that it is no band across a glass page.
        int solid = tubes && night && !SETTINGS.equals(screen) ? Color.BLACK : surface;
        header.setBackgroundColor(shift > 0 ? solid : Color.TRANSPARENT);
        header.setElevation(shift > 0 ? dp(3) : 0);
    }

    /** The site's host name without "www.", or the address itself if it has none. */
    private static String domain(String url) {
        String host = Uri.parse(url).getHost();
        if (host == null) return url;
        return host.startsWith("www.") ? host.substring(4) : host;
    }

    private void editBookmark(Web.Bookmark existing) {
        EditText name = field("Name", InputType.TYPE_CLASS_TEXT);
        EditText url = field("Address",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (existing != null) {
            name.setText(existing.title);
            url.setText(existing.url);
        }
        LinearLayout form = column();
        form.setPadding(dp(20), dp(8), dp(20), 0);
        form.addView(name);
        form.addView(url);
        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Add bookmark" : "Edit bookmark")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> browser.saveBookmark(existing,
                        name.getText().toString(), Web.toUrl(url.getText().toString())))
                .show();
    }

    private void confirmDelete(Web.Bookmark bookmark) {
        new AlertDialog.Builder(this)
                .setTitle("Delete " + name(bookmark) + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete",
                        (dialog, which) -> browser.removeBookmark(bookmark))
                .show();
    }

    /** Laid out as Chrome's settings: sections of rows, each showing its current value. */
    private void fillSettings() {
        screenHeader("Settings");

        settingsHeading("Appearance", false);
        int theme = prefs.getInt("theme", 0);
        choiceRow("Theme", THEME_NAMES, theme, choice -> {
            prefs.edit().putInt("theme", choice).apply();
            getSystemService(UiModeManager.class).setApplicationNightMode(THEMES[choice]);
            onBrowserChanged();
        });
        int pageScale = 0;
        for (int i = 0; i < Web.PAGE_SCALES.length; i++) {
            if (Web.PAGE_SCALES[i] == prefs.getInt("scale", Web.DEFAULT_SCALE)) pageScale = i;
        }
        choiceRow("Page scale", Web.PAGE_SCALE_NAMES, pageScale, choice -> {
            prefs.edit().putInt("scale", Web.PAGE_SCALES[choice]).apply();
        });
        int size = 0;
        for (int i = 0; i < SIZES.length; i++) {
            if (SIZES[i] == prefs.getInt("size", DEFAULT_SIZE)) size = i;
        }
        choiceRow("UI size", SIZE_NAMES, size, choice -> {
            prefs.edit().putInt("size", SIZES[choice]).apply();
        });
        int style = 0;
        for (int i = 0; i < STYLES.length; i++) {
            if (STYLES[i] == prefs.getInt("style", 1)) style = i;
        }
        choiceRow("Style", STYLE_NAMES, style, choice -> {
            prefs.edit().putInt("style", STYLES[choice]).apply();
        });

        settingsHeading("Controls", true);
        choiceRow("Layout", LAYOUT_NAMES, toolbar == FLOATING ? 0 : 1, choice -> {
            prefs.edit().putInt("toolbar", choice == 0 ? FLOATING : SIDE_BAR).apply();
        });
        // The side bar stays put on the left, so these two only apply to floating buttons.
        if (toolbar == FLOATING) {
            choiceRow("Floating bar position", POSITION_NAMES, prefs.getInt("position", 0), choice -> {
                prefs.edit().putInt("position", choice).apply();
            });
            int hide = 0;
            for (int i = 0; i < HIDE_SECONDS.length; i++) {
                if (HIDE_SECONDS[i] == hideSeconds) hide = i;
            }
            choiceRow("Auto hide floating bar", HIDE_NAMES, hide, choice -> {
                prefs.edit().putInt("hide", HIDE_SECONDS[choice]).apply();
            });
        }
        int strip = 0;
        for (int i = 0; i < STRIPS.length; i++) {
            if (STRIPS[i] == prefs.getInt("strip", STRIP_LEFT)) strip = i;
        }
        choiceRow("Tabs position", STRIP_NAMES, strip, choice -> {
            prefs.edit().putInt("strip", STRIPS[choice]).apply();
        });

        settingsHeading("Browser", true);
        int agent = prefs.getInt("agent", 1);
        choiceRow("User agent", AGENT_NAMES, agent, choice -> {
            browser.restart();
            prefs.edit().putInt("agent", choice).apply();
        });
        settingsRow("Restart browser", "Reloads the pages to fit the screen again", v -> {
            browser.restart();
            screen = null;
            // A new number tells every screen, the car's too, to build itself again.
            prefs.edit().putInt("restart", prefs.getInt("restart", 0) + 1).apply();
        });

        settingsHeading("Privacy", true);
        settingsRow("Clear cache", "Cookies stay, so you stay signed in", v -> {
            browser.clearCache();
            Toast.makeText(this, "Cache cleared. You stay signed in.", Toast.LENGTH_SHORT).show();
        });
    }

    private void settingsHeading(String label, boolean divided) {
        if (divided) {
            View line = new View(this);
            line.setBackgroundColor(outline);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(match(), raw(1));
            p.setMargins(0, dp(8), 0, 0);
            screenPage.addView(line, p);
        }
        TextView heading = text(label, 14, accent);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heading.setPadding(dp(10), dp(14), dp(10), dp(4));
        screenPage.addView(heading);
    }

    private void settingsRow(String title, String summary, View.OnClickListener onClick) {
        LinearLayout row = column();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        row.setBackgroundResource(ripple.resourceId);
        row.setOnClickListener(onClick);
        row.addView(text(title, 16, ink));
        row.addView(text(summary, 13, muted));
        screenPage.addView(row, new LinearLayout.LayoutParams(match(), wrap()));
    }

    /** A row that shows the chosen name and opens the others as radio buttons. */
    private void choiceRow(String title, String[] names, int selected, IntConsumer onPick) {
        settingsRow(title, names[selected], row -> {
            RadioGroup options = new RadioGroup(this);
            options.setPadding(dp(18), dp(8), dp(18), 0);
            ScrollView scroll = new ScrollView(this);
            scroll.addView(options);
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setView(scroll)
                    .setNegativeButton("Cancel", null)
                    .create();
            for (int i = 0; i < names.length; i++) {
                final int choice = i;
                RadioButton option = new RadioButton(this);
                option.setId(View.generateViewId());
                option.setText(names[i]);
                option.setTextSize(16 * scale / 100f);
                option.setTextColor(ink);
                option.setButtonTintList(ColorStateList.valueOf(accent));
                option.setPadding(dp(12), 0, 0, 0);
                option.setMinHeight(dp(44));
                options.addView(option, new RadioGroup.LayoutParams(match(), wrap()));
                if (i == selected) options.check(option.getId());
                option.setOnClickListener(v -> {
                    dialog.dismiss();
                    if (choice != selected) onPick.accept(choice);
                });
            }
            dialog.show();
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(accent);
        });
    }

    private TextView chip(String label, boolean selected, View.OnClickListener onClick) {
        TextView chip = text(label, 13,
                selected && !tubes ? (night ? Color.rgb(32, 33, 36) : Color.WHITE) : ink);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(16), 0, dp(16), 0);
        GradientDrawable shape = round(selected ? accent : surface, 18);
        if (!selected) shape.setStroke(raw(1), outline);
        chip.setBackground(tubes ? tube(2, 18) : shape);
        chip.setOnClickListener(onClick);
        return chip;
    }

    private static String name(Web.Bookmark bookmark) {
        return bookmark.title.isEmpty() ? shortUrl(bookmark.url) : bookmark.title;
    }

    private static String shortUrl(String url) {
        return url.replaceFirst("^https://(www\\.)?", "").replaceFirst("/$", "");
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private ScrollView scroller(View child) {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(surface);
        scroll.setFillViewport(true);
        scroll.addView(child);
        return scroll;
    }

    private TextView text(String value, int sp, int colour) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp * scale / 100f);
        view.setTextColor(colour);
        return view;
    }

    private TextView oneLine(String value, int sp, int colour) {
        TextView view = text(value, sp, colour);
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private EditText field(String hint, int type) {
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setHint(hint);
        field.setTextSize(14 * scale / 100f);
        field.setTextColor(ink);
        field.setHintTextColor(muted);
        field.setInputType(type);
        return field;
    }

    private ImageButton icon(int drawable, String description, View.OnClickListener onClick) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(drawable);
        button.setImageTintList(ColorStateList.valueOf(ink));
        button.setContentDescription(description);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setPadding(dp(9), dp(9), dp(9), dp(9));
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        button.setBackgroundResource(ripple.resourceId);
        button.setOnClickListener(onClick);
        return button;
    }

    private static void setUsable(View button, boolean usable) {
        button.setEnabled(usable);
        button.setAlpha(usable ? 1f : 0.35f);
    }

    private GradientDrawable round(int colour, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(colour);
        shape.setCornerRadius(dp(radiusDp));
        return shape;
    }

    private static int withAlpha(int colour, int alpha) {
        return Color.argb(alpha, Color.red(colour), Color.green(colour), Color.blue(colour));
    }

    /** A card's background: solid when flat, a see-through sheen with a bright rim when glass. */
    private Drawable panel(int flat, int radiusDp) {
        if (tubes) return tube(0, radiusDp);
        if (!glass) return round(flat, radiusDp);
        int tone = night ? Color.rgb(48, 50, 56) : Color.WHITE;
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {withAlpha(tone, 215), withAlpha(tone, 150), withAlpha(tone, 185)});
        shape.setCornerRadius(dp(radiusDp + 4));
        // A grey rim in light theme: a white one disappears over white pages.
        shape.setStroke(raw(1), night ? Color.argb(70, 255, 255, 255) : Color.argb(120, 150, 156, 168));
        return shape;
    }

    /** Shadows show through glass as a dirty patch, so glass lies flat. */
    private int lift(int value) {
        return glass || tubes ? 0 : dp(value);
    }

    /** Puts the current tab on screen, loading it the first time. */
    private void attachPage() {
        WebView web = browser.show();
        if (web.getParent() == webHolder) return;
        webHolder.removeAllViews();
        if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
        webHolder.addView(web, new FrameLayout.LayoutParams(match(), match()));
    }

    private void hideKeyboard() {
        if (address == null) return;
        if (barAddress != null) barAddress.clearFocus();
        address.clearFocus();
        getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(address.getWindowToken(), 0);
    }

    /** Full screen video covers the whole app window, map included. */
    @Override public void onEnterFullscreen(View video) {
        dismissClose();
        expand(false, false);
        fullscreenView = video;
        video.setBackgroundColor(Color.BLACK);
        root.addView(video, new FrameLayout.LayoutParams(match(), match()));
    }

    @Override public void onExitFullscreen() {
        if (fullscreenView == null) return;
        root.removeView(fullscreenView);
        fullscreenView = null;
    }

    @Override protected void onStart() {
        super.onStart();
        if (isFinishing()) return;
        // Android Auto says when a car is plugged in or unplugged.
        carListener = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (!isFinishing()) moveToOtherScreen();
            }
        };
        registerReceiver(carListener, new IntentFilter(CarLink.CHANGED), RECEIVER_EXPORTED);
        if (moveToOtherScreen() || isRemote()) return;
        started = true;
        browser.setScreenOn(true);
        onBrowserChanged();
        wake();
    }

    // Android Auto stops the screen when the car moves. The browser's pages are deliberately
    // left running so that sound carries on.
    @Override protected void onStop() {
        dismissClose();
        if (carListener != null) unregisterReceiver(carListener);
        carListener = null;
        started = false;
        if (browser != null && !isRemote()) {
            browser.setScreenOn(false);
            browser.park();
        }
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (miniBar != null) miniBar.removeCallbacks(hideMini);
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(settingsListener);
        if (browser != null) {
            if (isRemote()) browser.unwatch(this);
            else browser.detach(this);
        }
        super.onDestroy();
    }

    /** Buttons that reach the window itself rather than the media session. */
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (!isRemote() && browser != null && browser.mediaKey(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override public void onBackPressed() {
        WebView web = isRemote() ? null : browser.tab().web;
        if (!isRemote() && browser.isFullscreen()) browser.exitFullscreen();
        else if (screen != null) closeScreen();
        else if (expanded) expand(false);
        else if (web != null && web.canGoBack()) web.goBack();
        else moveTaskToBack(true);
    }

    private int raw(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Like raw(), but follows the UI size setting. */
    private int dp(int value) {
        return raw(value) * scale / 100;
    }

    private static int match() { return ViewGroup.LayoutParams.MATCH_PARENT; }

    private static int wrap() { return ViewGroup.LayoutParams.WRAP_CONTENT; }
}
