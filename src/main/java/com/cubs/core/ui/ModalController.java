package com.cubs.core.ui;

import javafx.stage.Stage;

/**
 * A controller that lives in a modal window and needs its stage in order to close itself.
 */
public interface ModalController {

    void setStage(Stage stage);
}
