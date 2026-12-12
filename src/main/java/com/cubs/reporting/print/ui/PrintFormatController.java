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

/**
 * Asks which format to use before a document is previewed or printed.
 *
 * <p>The same document can have several layouts: the system ones, and the user's own copies. Until
 * now the default was applied without a word, so an operator who had built a format of their own
 * had no way to say "that one, for this customer".</p>
 *
 * <p>It only <em>records</em> the choice and closes. It deliberately does not run the action: the
 * caller reads {@link #chosen()} once {@code Modals.open} has returned. Running the action from
 * here — even after closing the stage — happened while this window's {@code showAndWait} loop was
 * still unwinding, and every file chooser, print dialog and message box it opened came up blank or
 * ignored input. The preview's Print button, which passes through no such window, always worked,
 * which is what identified the cause.</p>
 */
@Component
public class PrintFormatController implements ModalController {

    @FXML private Label titleLabel;
    @FXML private Label documentLabel;
    @FXML private ListView<ReportTemplate> formatList;
    @FXML private Button continueButton;

    private Stage stage;
    private ReportTemplate chosen;

    @Override
    public void setStage(Stage stage) {
        this.stage = stage;
    }

    /** The format the operator chose, or null when the dialog was cancelled or not shown. */
    public ReportTemplate chosen() {
        return chosen;
    }

    /**
     * @param documentName what is being printed, for the heading
     * @param options      the formats available to this user for this document type
     * @param preferredId  the format to preselect, or null for the default
     */
    public void start(String documentName, List<ReportTemplate> options, Integer preferredId) {
        this.chosen = null;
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
        ReportTemplate selection = formatList.getSelectionModel().getSelectedItem();
        if (selection == null) {
            return;
        }
        chosen = selection;
        if (stage != null) {
            stage.close();
        }
    }

    @FXML
    private void onCancel() {
        chosen = null;
        if (stage != null) {
            stage.close();
        }
    }
}
