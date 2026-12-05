package com.cubs.ui;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class PlaceholderController {

    @FXML
    private Label titleLabel;

    @FXML
    private Label messageLabel;

    public void setContent(String title, String message) {
        titleLabel.setText(title);
        messageLabel.setText(message);
    }
}
