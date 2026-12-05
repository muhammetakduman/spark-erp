package com.electrician.tracker.ui.util.theme;

import java.util.List;

import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;

/**
 * The application's stylesheets: one theme file (light or dark, the same
 * variable names with different values) plus app.css, which only uses those
 * variables. Applied to the main window and every dialog; switching the theme
 * swaps the theme file in every open window, without a restart.
 *
 * <p>Touch mode adds a third file on top. It is a layer rather than a
 * variant because it changes sizes, not colours: it has to override whatever
 * app.css said, so it is always last in the list. Everything it does is a
 * number — row heights, control heights, type sizes, how wide a scrollbar is
 * for a finger — so one file covers every screen at once and no screen has to
 * know the mode exists.
 */
public final class Stylesheets {

    private static final String LIGHT_CSS = "/css/theme-light.css";
    private static final String DARK_CSS = "/css/theme-dark.css";
    private static final String APP_CSS = "/css/app.css";
    private static final String TOUCH_CSS = "/css/touch.css";

    private static volatile boolean dark;
    private static volatile boolean touch;

    private Stylesheets() {
    }

    public static void apply(Scene scene) {
        scene.getStylesheets().addAll(urls());
    }

    /** For panes whose scene is created by JavaFX. */
    public static void apply(DialogPane pane) {
        pane.getStylesheets().addAll(urls());
    }

    public static boolean isDark() {
        return dark;
    }

    public static boolean isTouch() {
        return touch;
    }

    /**
     * Turns the roomier, finger-sized sizing on or off in every open window
     * and the ones opened later. The layer is appended, never inserted, so it
     * keeps overriding app.css.
     */
    public static void useTouch(boolean value) {
        if (touch == value) {
            return;
        }
        touch = value;
        String layer = url(TOUCH_CSS);
        for (Window window : List.copyOf(Window.getWindows())) {
            Scene scene = window.getScene();
            if (scene == null) {
                continue;
            }
            if (value) {
                if (!scene.getStylesheets().contains(layer)) {
                    scene.getStylesheets().add(layer);
                }
            } else {
                scene.getStylesheets().remove(layer);
            }
        }
    }

    /** Switches every open window (and the ones opened later) to the dark or light theme. */
    public static void useDark(boolean value) {
        if (dark == value) {
            return;
        }
        String old = themeUrl();
        dark = value;
        String current = themeUrl();
        for (Window window : List.copyOf(Window.getWindows())) {
            Scene scene = window.getScene();
            if (scene != null) {
                scene.getStylesheets().replaceAll(url -> url.equals(old) ? current : url);
            }
        }
    }

    private static List<String> urls() {
        return touch
                ? List.of(themeUrl(), url(APP_CSS), url(TOUCH_CSS))
                : List.of(themeUrl(), url(APP_CSS));
    }

    private static String themeUrl() {
        return url(dark ? DARK_CSS : LIGHT_CSS);
    }

    private static String url(String path) {
        return Stylesheets.class.getResource(path).toExternalForm();
    }
}
