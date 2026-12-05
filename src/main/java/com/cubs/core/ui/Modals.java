package com.cubs.core.ui;

import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

import java.net.URL;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Opens a screen in a modal window.
 *
 * <p>Used for the transfer dialog (CUBS_13), which the design shows as its own frame rather than
 * a panel on the quotation screen.</p>
 */
@Component
public class Modals {

    private final FxmlLoader loader;

    public Modals(FxmlLoader loader) {
        this.loader = loader;
    }

    /**
     * @param setup receives the controller so the caller can load the record it acts on
     * @return the controller, once the window has been closed
     */
    public <T> T open(Window owner, String fxml, String title, Consumer<T> setup) {
        FxmlLoader.Loaded<T> loaded = loader.load(fxml);

        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.setTitle(title);

        Scene scene = new Scene(loaded.root());
        for (String stylesheet : SceneRouter.STYLESHEETS) {
            URL resource = Objects.requireNonNull(
                    Modals.class.getResource(stylesheet), "No stylesheet at " + stylesheet);
            scene.getStylesheets().add(resource.toExternalForm());
        }
        stage.setScene(scene);

        if (loaded.controller() instanceof ModalController modal) {
            modal.setStage(stage);
        }
        setup.accept(loaded.controller());

        stage.showAndWait();
        return loaded.controller();
    }
}
