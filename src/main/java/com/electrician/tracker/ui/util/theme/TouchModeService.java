package com.electrician.tracker.ui.util.theme;

import com.electrician.tracker.service.user.UserPreferenceService;
import org.springframework.stereotype.Component;

/**
 * Touch mode: the same screens with room to put a finger on them, for the
 * tablet the site is followed from.
 *
 * <p>It is a user's choice rather than something guessed from the window size,
 * because guessing gets it wrong in both directions — a desk window dragged
 * narrow is not a tablet, and a docked tablet is still used by hand. Sizing
 * that changes while someone drags a window is also its own kind of annoying.
 *
 * <p>Separate from {@link ThemeService} because it answers a different
 * question: that one picks the colours, this one picks how big everything is.
 */
@Component
public class TouchModeService {

    private final UserPreferenceService preferences;

    public TouchModeService(UserPreferenceService preferences) {
        this.preferences = preferences;
    }

    /** After login, and on the login screen (no user: off). */
    public void applyCurrentUserChoice() {
        Stylesheets.useTouch(preferences.isTouchMode());
    }

    public boolean isEnabled() {
        return Stylesheets.isTouch();
    }

    public void setEnabled(boolean enabled) {
        preferences.setTouchMode(enabled);
        Stylesheets.useTouch(enabled);
    }
}
