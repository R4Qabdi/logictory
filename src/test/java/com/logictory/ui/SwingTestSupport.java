package com.logictory.ui;

import javax.swing.JButton;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;

/** Component-tree lookups shared by the Swing UI tests. Panels name their key components for these. */
final class SwingTestSupport {
    private SwingTestSupport() {
    }

    /** Finds the button named {@code name} anywhere under {@code container}. */
    static JButton button(Container container, String name) {
        return find(container, JButton.class, name);
    }

    /** Finds the first component of {@code type} named {@code name}; fails the test if there is none. */
    static <T extends Component> T find(Container container, Class<T> type, String name) {
        for (T component : components(container, type)) {
            if (name.equals(component.getName())) {
                return component;
            }
        }
        throw new IllegalStateException("Missing component: " + name);
    }

    /** All descendants of {@code container} (depth-first, excluding itself) that are instances of {@code type}. */
    static <T extends Component> List<T> components(Container container, Class<T> type) {
        List<T> found = new ArrayList<>();
        collect(container, type, found);
        return found;
    }

    private static <T extends Component> void collect(Container container, Class<T> type, List<T> found) {
        for (Component component : container.getComponents()) {
            if (type.isInstance(component)) {
                found.add(type.cast(component));
            }
            if (component instanceof Container child) {
                collect(child, type, found);
            }
        }
    }
}
