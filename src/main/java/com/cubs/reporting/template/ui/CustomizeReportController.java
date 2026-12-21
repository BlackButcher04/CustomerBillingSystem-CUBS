package com.cubs.reporting.template.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.print.DocumentPrinter;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.ui.Dialogs;
import com.cubs.reporting.print.DocumentPrintService;
import com.cubs.core.ui.EnumLabels;
import com.cubs.reporting.template.PaperSize;
import com.cubs.reporting.template.ReportField;
import com.cubs.reporting.template.ReportTemplate;
import com.cubs.reporting.template.ReportTemplateKey;
import com.cubs.reporting.template.ReportTemplateService;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CUBS_14 Customize Report.
 *
 * <p>Editing is deliberately one-way: a system layout can be selected and copied, never changed,
 * which is what "the system default template cannot be deleted, and it is restored only through
 * the Reset option" means in practice.</p>
 */
@Component
public class CustomizeReportController {

    @FXML private ComboBox<ReportTemplateKey> typeField;
    @FXML private ComboBox<ReportTemplate> templateField;
    @FXML private Button setDefaultButton;
    @FXML private Button resetButton;
    @FXML private VBox columnBox;
    @FXML private Label countLabel;
    @FXML private Label formTitle;
    @FXML private Label alertLabel;
    @FXML private TextField nameField;
    @FXML private ComboBox<PaperSize> paperField;
    @FXML private TextArea footerField;
    @FXML private Button saveAsNewButton;
    @FXML private Button saveButton;
    @FXML private Button removeButton;

    private final ReportTemplateService templateService;
    private final DocumentPrintService printService;
    private final DocumentPrinter documentPrinter;
    private final SessionContext session;
    private final Errors errors;

    /** Checkbox per field key, in catalogue order. */
    private final Map<String, CheckBox> columnChecks = new LinkedHashMap<>();

    /** The renderer style of the loaded layout, carried through Save As New and edits. */
    private String loadedLayoutStyle = ReportTemplateService.STYLE_FIELDS;

    /** Header text stored on the loaded layout, kept unchanged when the layout is saved. */
    private String loadedHeaderText = "";

    /** Ordering stored on the loaded layout, kept unchanged when the layout is saved. */
    private ReportTemplateService.Order loadedOrder =
            new ReportTemplateService.Order(null, null, true);

    public CustomizeReportController(ReportTemplateService templateService,
                                     DocumentPrintService printService,
                                     DocumentPrinter documentPrinter,
                                     SessionContext session, Errors errors) {
        this.templateService = templateService;
        this.printService = printService;
        this.documentPrinter = documentPrinter;
        this.session = session;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        typeField.setItems(FXCollections.observableArrayList(ReportTemplateKey.values()));
        typeField.setConverter(EnumLabels.of(ReportTemplateKey::label));
        typeField.valueProperty().addListener((observable, previous, next) -> {
            buildColumns(next);
            reloadTemplates();
        });

        paperField.setItems(FXCollections.observableArrayList(PaperSize.values()));
        paperField.setConverter(EnumLabels.of(PaperSize::label));
        paperField.valueProperty().addListener((observable, previous, next) -> updateCount());

        templateField.setConverter(templateConverter());
        templateField.valueProperty().addListener((observable, previous, next) -> {
            if (next != null) {
                load(next);
            }
        });

        typeField.setValue(ReportTemplateKey.QUOTATION);
    }

    // ------------------------------------------------------------------ loading

    private void buildColumns(ReportTemplateKey type) {
        columnBox.getChildren().clear();
        columnChecks.clear();
        if (type == null) {
            return;
        }
        for (ReportField field : ReportField.catalogue(type)) {
            CheckBox box = new CheckBox(field.label() + (field.required() ? "  (required)" : ""));
            box.setSelected(true);
            box.setDisable(field.required());
            box.selectedProperty().addListener((observable, previous, next) -> updateCount());
            columnChecks.put(field.key(), box);
            columnBox.getChildren().add(box);
        }
        updateCount();
    }

    private void reloadTemplates() {
        ReportTemplateKey type = typeField.getValue();
        if (type == null) {
            return;
        }
        Integer userId = session.current().map(user -> user.userId()).orElse(null);
        List<ReportTemplate> available = templateService.forType(type, userId);

        templateField.setItems(FXCollections.observableArrayList(available));
        ReportTemplate effective = templateService.effective(type, userId);
        templateField.setValue(effective);
        load(effective);
    }

    private void load(ReportTemplate template) {
        hideAlert();
        formTitle.setText(template.getTemplateName() + (template.isSystemScope() ? " (system)" : ""));
        nameField.setText(template.getTemplateName());
        paperField.setValue(template.getPaperSize());
        loadedHeaderText = template.getHeaderText() == null ? "" : template.getHeaderText();
        footerField.setText(template.getFooterText());
        loadedLayoutStyle = templateService.layoutStyleOf(template);

        List<String> printed = templateService.printedFields(template);
        columnChecks.forEach((key, box) -> box.setSelected(printed.contains(key)));

        boolean editable = !template.isSystemScope()
                && template.getOwnerUserId() != null
                && template.getOwnerUserId().equals(session.current().map(u -> u.userId()).orElse(null));
        saveButton.setDisable(!editable || !session.canEdit(ModuleCode.REPORT_TEMPLATE));
        saveAsNewButton.setDisable(!session.canAdd(ModuleCode.REPORT_TEMPLATE));
        setDefaultButton.setDisable(!session.isAdmin());
        resetButton.setDisable(!session.canEdit(ModuleCode.REPORT_TEMPLATE));
        removeButton.setDisable(!editable || !session.canDelete(ModuleCode.REPORT_TEMPLATE));

        loadedOrder = templateService.orderOf(template);

        updateCount();
    }

    private void updateCount() {
        int selected = selectedKeys().size();
        PaperSize paper = paperField.getValue();
        countLabel.setText(paper == null
                ? selected + " selected"
                : selected + " of " + paper.maxColumns() + " allowed on " + paper.label());
    }

    // ------------------------------------------------------------------ actions


    /**
     * CUBS_14 A-1: previews the layout currently selected in the template picker.
     *
     * <p>Rendered with the same engine that prints that layout — including the simple trade
     * layouts — against sample data, then shown in the application's own preview window, the same
     * window the Sales screens use.</p>
     */
    @FXML
    private void onPreview() {
        hideAlert();
        ReportTemplate selected = templateField.getValue();
        if (selected == null) {
            showAlert("Choose a template to preview.");
            return;
        }
        try {
            documentPrinter.preview(printService.previewTemplate(selected.getTemplateId()));
        } catch (Exception failure) {
            showAlert("The preview could not be shown: " + failure.getMessage());
        }
    }
    @FXML
    private void onSaveAsNew() {
        hideAlert();
        try {
            ReportTemplate created = templateService.saveAsNew(typeField.getValue(), form());
            reloadTemplates();
            templateField.setValue(created);
            Dialogs.info(owner(), "Template saved",
                    "'" + created.getTemplateName() + "' is now available for " + created.getTemplateKey().label() + ".");
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onSave() {
        hideAlert();
        ReportTemplate selected = templateField.getValue();
        if (selected == null) {
            return;
        }
        try {
            templateService.save(selected.getTemplateId(), form());
            reloadTemplates();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onRemove() {
        hideAlert();
        ReportTemplate selected = templateField.getValue();
        if (selected == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Remove template",
                "Remove '" + selected.getTemplateName() + "'? This cannot be undone.")) {
            return;
        }
        try {
            templateService.remove(selected.getTemplateId());
            reloadTemplates();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    @FXML
    private void onReset() {
        ReportTemplateKey type = typeField.getValue();
        Integer userId = session.current().map(user -> user.userId()).orElse(null);
        if (type == null || userId == null) {
            return;
        }
        if (!Dialogs.confirm(owner(), "Reset to default",
                "Remove your own layouts for " + type.label() + " and go back to the system layout?")) {
            return;
        }
        try {
            templateService.resetToSystemDefault(type, userId);
            reloadTemplates();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        }
    }

    @FXML
    private void onSetDefault() {
        hideAlert();
        ReportTemplate selected = templateField.getValue();
        if (selected == null) {
            return;
        }
        try {
            templateService.setAsDefault(selected.getTemplateId());
            reloadTemplates();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        }
    }

    // ------------------------------------------------------------------ helpers

    private ReportTemplateService.Form form() {
        return new ReportTemplateService.Form(
                nameField.getText(), paperField.getValue(), loadedHeaderText,
                footerField.getText(), selectedKeys(),
                loadedOrder.groupField(),
                loadedOrder.sortField(),
                loadedOrder.sortAscending(),
                loadedLayoutStyle);
    }

    private List<String> selectedKeys() {
        List<String> keys = new ArrayList<>();
        columnChecks.forEach((key, box) -> {
            if (box.isSelected()) {
                keys.add(key);
            }
        });
        return keys;
    }

    private StringConverter<ReportTemplate> templateConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(ReportTemplate template) {
                if (template == null) {
                    return "";
                }
                return template.getTemplateName() + (template.isSystemScope() ? "  · system" : "");
            }

            @Override
            public ReportTemplate fromString(String text) {
                return null;
            }
        };
    }

    private void showAlert(String message) {
        alertLabel.setText(message);
        alertLabel.setVisible(true);
        alertLabel.setManaged(true);
    }

    private void hideAlert() {
        alertLabel.setVisible(false);
        alertLabel.setManaged(false);
        alertLabel.setText("");
    }

    private Window owner() {
        return typeField.getScene() == null ? null : typeField.getScene().getWindow();
    }
}
