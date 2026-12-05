package com.cubs.shell;

import com.cubs.core.security.ModuleCode;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

/**
 * Stand-in view for modules whose use case has not been built yet.
 *
 * <p>It states which use case implements the module, so a screenshot of any unbuilt screen
 * says what is missing rather than looking like an unfinished feature.</p>
 */
@Component
public class PlaceholderController {

    @FXML private Label eyebrow;
    @FXML private Label title;
    @FXML private Label description;
    @FXML private Label useCase;

    public void show(ModuleCode module) {
        eyebrow.setText(module.section().label().toUpperCase(java.util.Locale.ROOT));
        title.setText(module.label());
        description.setText(module.description());

        String spec = module.useCase();
        useCase.setText(spec == null
                ? "Not defined by the use case specification."
                : "Implemented by use case " + spec + " — scheduled for a later milestone.");
    }
}
