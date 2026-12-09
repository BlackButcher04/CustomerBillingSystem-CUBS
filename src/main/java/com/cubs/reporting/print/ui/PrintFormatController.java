package com.cubs.reporting.print.ui;

import com.cubs.core.ui.ModalController;
import com.cubs.reporting.template.ReportTemplate;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.stage.Stage;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Consumer;

/**
 * Asks which format to use before a document is previewed or printed.
 *
 * <p>The same document can have several layouts: the system ones, and the user's own copies. Until
 * now the default was applied without a word, so an operator who had built a format of their own
 * had no way to say "that one, for this customer".</p>
 */
@Component
public class PrintFormatController implements ModalController {

    @FXML private Label titleLabel;
    @FXML private Label documentLabel;
    @FXML private ListView<ReportTemplate> formatList;
    @FXML private Button continueButton;

    private Stage stage;
    private Consumer<ReportTemplate> onChoose;

    @Override
    public void setStage(Stage stage) {
        this.stage = stage;
    }

    /**
     * @param documentName what is being printed, for the heading
     * @param options      the formats available to this user for this document type
     * @param preferredId  the format to preselect, or null for the default
     * @param onChoose     called with the chosen format when Continue is pressed
     */
    public void start(String documentName, List<ReportTemplate> options, Integer preferredId,
                      Consumer<ReportTemplate> onChoose) {
        this.onChoose = onChoose;
        documentLabel.setText(documentName);
        formatList.setItems(FXCollections.observableArrayList(options));
        formatList.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(ReportTemplate template, boolean empty) {
                super.updateItem(template, empty);
                if (empty || template == null) {
                    setText(null);
                    return;
                }
                String scope = template.isSystemScope() ? "System" : "Personal";
                String marker = template.isDefaultTemplate() ? "   (default)" : "";
                setText(template.getTemplateName() + "   -   " + scope + "   -   "
                        + template.getPaperSize() + marker);
            }
        });

        ReportTemplate preselected = options.stream()
                .filter(template -> preferredId != null && preferredId.equals(template.getTemplateId()))
                .findFirst()
                .or(() -> options.stream().filter(ReportTemplate::isDefaultTemplate).findFirst())
                .orElse(options.isEmpty() ? null : options.get(0));
        if (preselected != null) {
            formatList.getSelectionModel().select(preselected);
        }
        continueButton.setDisable(formatList.getSelectionModel().getSelectedItem() == null);
        formatList.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, next) -> continueButton.setDisable(next == null));
        formatList.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                onContinue();
            }
        });
    }

    @FXML
    private void onContinue() {
        ReportTemplate chosen = formatList.getSelectionModel().getSelectedItem();
        if (chosen == null) {
            return;
        }
        // close first: an action that opens a file chooser must not run under this modal
        if (stage != null) {
            stage.close();
        }
        if (onChoose != null) {
            onChoose.accept(chosen);
        }
    }

    @FXML
    private void onCancel() {
        if (stage != null) {
            stage.close();
        }
    }
}
