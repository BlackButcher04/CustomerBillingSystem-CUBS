package com.cubs.core.ui;

import com.cubs.core.security.ModuleCode;
import javafx.scene.Node;

import java.util.function.Consumer;

/**
 * The frame that hosts every workspace.
 *
 * <p>Declared as an interface so the navigation dependency points inward: the router knows
 * how to drive a shell, and the shell knows nothing about the router. That keeps the shell
 * testable on its own and lets an alternative frame (a kiosk layout, for instance) be
 * swapped in without touching navigation.</p>
 */
public interface ShellView {

    /** Registers what the sidebar does when a module is chosen. */
    void onNavigate(Consumer<ModuleCode> handler);

    /** Sets the topbar title and subtitle for the active module. */
    void setPageHeader(String title, String subtitle);

    /** Replaces the workspace below the topbar. */
    void setContent(Node node);

    /** Marks the active module in the sidebar. */
    void highlight(ModuleCode module);
}
