package com.logictory.ui;

import com.logictory.auth.UserSession;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.logictory.ui.SwingTestSupport.button;
import static com.logictory.ui.SwingTestSupport.components;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The main menu offers exactly the agreed destinations and routes them to the callbacks. */
class MainMenuPanelTest {

    @Test
    void menuHasTheSevenDestinationsAndNoSchematicsEntry() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            Runnable count = calls::incrementAndGet;
            MainMenuPanel menu = new MainMenuPanel(UserSession.guest(), new MainMenuPanel.Actions(
                    count, count, count, count, count, count, session -> { }));

            List<String> names = components(menu, JButton.class).stream()
                    .map(JButton::getName)
                    .filter(name -> name != null && name.startsWith("menu-"))
                    .toList();
            assertEquals(List.of("menu-theme-toggle", "menu-campaign", "menu-online-levels",
                    "menu-level-editor", "menu-sandbox", "menu-settings", "menu-account", "menu-exit"), names);
            assertTrue(names.stream().noneMatch(name -> name.contains("schematic")));

            for (String name : List.of("menu-campaign", "menu-online-levels", "menu-level-editor",
                    "menu-sandbox", "menu-settings", "menu-theme-toggle")) {
                button(menu, name).doClick();
            }
            assertEquals("Sign In", menu.accountTitle());
        });
        assertEquals(6, calls.get());
    }
}
