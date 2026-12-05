package com.electrician.tracker.ui.util.theme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.electrician.tracker.repository.settings.SettingRepository;
import com.electrician.tracker.service.TestAccess;
import com.electrician.tracker.service.settings.SettingService;
import com.electrician.tracker.service.user.UserPreferenceService;
import javafx.scene.control.TableColumn;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Touch mode: the sizing a tablet needs, and the two things a stylesheet
 * cannot reach — the height a table reserves per row, and the columns a
 * narrow screen is better off without.
 */
class TouchModeTest {

    private UserPreferenceService preferences;

    @BeforeEach
    void setUp() {
        // A setting table that remembers what is written to it.
        Map<String, String> stored = new HashMap<>();
        SettingRepository repository = mock(SettingRepository.class);
        SettingService settings = new SettingService(repository) {
            @Override
            public Optional<String> getValue(String key) {
                return Optional.ofNullable(stored.get(key));
            }

            @Override
            public void setValue(String key, String value) {
                stored.put(key, value);
            }
        };
        preferences = new UserPreferenceService(settings, TestAccess.admin());
        Stylesheets.useTouch(false);
    }

    @AfterEach
    void tearDown() {
        // Static, so a test that left it on would change the next one's answers.
        Stylesheets.useTouch(false);
    }

    @Test
    void touchModeIsOffUntilSomebodyAsksForIt() {
        assertThat(preferences.isTouchMode()).isFalse();
    }

    @Test
    void theChoiceIsRememberedPerUser() {
        preferences.setTouchMode(true);
        assertThat(preferences.isTouchMode()).isTrue();

        preferences.setTouchMode(false);
        assertThat(preferences.isTouchMode()).isFalse();
    }

    @Test
    void withoutALoggedInUserNothingIsStoredAndTheDefaultHolds() {
        UserPreferenceService noSession = new UserPreferenceService(
                new SettingService(mock(SettingRepository.class)), noUser());

        noSession.setTouchMode(true);

        assertThat(noSession.isTouchMode()).isFalse();
    }

    @Test
    void aRowKeepsItsDesignedHeightUntilTouchModeIsOn() {
        assertThat(TouchMetrics.rowHeight(28)).isEqualTo(28);
        assertThat(TouchMetrics.headerHeight(40)).isEqualTo(40);

        Stylesheets.useTouch(true);

        // 44 is what touch.css draws a row at; the two have to agree.
        assertThat(TouchMetrics.rowHeight(28)).isEqualTo(44);
        assertThat(TouchMetrics.headerHeight(40)).isEqualTo(48);
    }

    @Test
    void aScreenAlreadyRoomierThanAFingertipIsNeverShrunk() {
        Stylesheets.useTouch(true);

        assertThat(TouchMetrics.rowHeight(60)).isEqualTo(60);
        assertThat(TouchMetrics.headerHeight(70)).isEqualTo(70);
    }

    @Test
    void secondaryColumnsSurviveOnADeskAndGoOnATablet() {
        TableColumn<Object, Object> average = new TableColumn<>("Ortalama yevmiye");
        TableColumn<Object, Object> workedDays = new TableColumn<>("Çalıştığı günler");

        TouchMetrics.hideSecondaryOnTouch(average, workedDays);
        assertThat(average.isVisible()).isTrue();
        assertThat(workedDays.isVisible()).isTrue();

        Stylesheets.useTouch(true);
        TouchMetrics.hideSecondaryOnTouch(average, workedDays);

        assertThat(average.isVisible()).isFalse();
        assertThat(workedDays.isVisible()).isFalse();
    }

    @Test
    void theLayerIsOnlyListedWhileTheModeIsOn() {
        assertThat(Stylesheets.isTouch()).isFalse();

        Stylesheets.useTouch(true);
        assertThat(Stylesheets.isTouch()).isTrue();

        Stylesheets.useTouch(false);
        assertThat(Stylesheets.isTouch()).isFalse();
    }

    /** The login screen: no session, so every preference falls back. */
    private static com.electrician.tracker.service.user.AccessControl noUser() {
        com.electrician.tracker.service.user.AccessControl access =
                mock(com.electrician.tracker.service.user.AccessControl.class);
        when(access.currentUser()).thenReturn(Optional.empty());
        return access;
    }
}
