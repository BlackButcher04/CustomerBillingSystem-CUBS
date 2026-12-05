package com.cubs.masterdata.companyprofile.ui;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.Errors;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.masterdata.companyprofile.CompanyProfile;
import com.cubs.masterdata.companyprofile.CompanyProfileService;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.FileChooser;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * CUBS_10 Manage Company Profile.
 *
 * <p>The live header preview exists so the administrator can see exactly what will be printed
 * before saving, which is the point of CUBS_10 step 6.</p>
 */
@Component
public class CompanyProfileController {

    private static final long MAX_LOGO_BYTES = CompanyProfileService.MAX_LOGO_BYTES;

    @FXML private Label alertLabel;
    @FXML private TextField nameField;
    @FXML private TextField registrationField;
    @FXML private TextArea addressField;
    @FXML private TextField phoneField;
    @FXML private TextField emailField;
    @FXML private Label logoLabel;
    @FXML private Button clearLogoButton;
    @FXML private Button saveButton;

    @FXML private ImageView logoPreview;
    @FXML private Label previewName;
    @FXML private Label previewRegistration;
    @FXML private Label previewAddress;
    @FXML private Label previewContact;

    private final CompanyProfileService profileService;
    private final SessionContext session;
    private final Errors errors;

    /** A newly chosen logo, or null while the stored one stays in place. */
    private CompanyProfileService.Logo pendingLogo;
    private boolean clearLogoRequested;

    public CompanyProfileController(CompanyProfileService profileService, SessionContext session, Errors errors) {
        this.profileService = profileService;
        this.session = session;
        this.errors = errors;
    }

    @FXML
    private void initialize() {
        saveButton.setDisable(!session.canEdit(ModuleCode.COMPANY_PROFILE));
        onReload();
    }

    @FXML
    private void onReload() {
        CompanyProfile profile = profileService.get();
        nameField.setText(profile.getCompanyName());
        registrationField.setText(profile.getRegistrationNumber());
        addressField.setText(profile.getAddress());
        phoneField.setText(profile.getPhoneNumber());
        emailField.setText(profile.getEmail());

        pendingLogo = null;
        clearLogoRequested = false;
        logoLabel.setText(profile.getLogoData() == null || profile.getLogoData().length == 0
                ? "No logo stored"
                : profile.getLogoFilename());
        clearLogoButton.setDisable(true);
        showLogo(profile.getLogoData());
        updatePreview();
        hideAlert();
    }

    @FXML
    private void onChooseLogo() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choose the company logo");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("PNG or JPG image", "*.png", "*.jpg", "*.jpeg"),
                new FileChooser.ExtensionFilter("All files", "*.*"));

        File chosen = chooser.showOpenDialog(nameField.getScene() == null
                ? null : nameField.getScene().getWindow());
        if (chosen == null) {
            return;
        }

        try {
            // E-2 checked before the bytes reach the database, with the specification's wording.
            if (chosen.length() > MAX_LOGO_BYTES) {
                showAlert(errors.text("company.logoInvalid"));
                return;
            }
            String contentType = Files.probeContentType(chosen.toPath());
            byte[] data = Files.readAllBytes(chosen.toPath());

            pendingLogo = new CompanyProfileService.Logo(data, chosen.getName(), contentType);
            clearLogoRequested = false;
            logoLabel.setText(chosen.getName());
            clearLogoButton.setDisable(false);
            showLogo(data);
            hideAlert();
        } catch (IOException failure) {
            showAlert("The file could not be read: " + failure.getMessage());
        }
    }

    @FXML
    private void onClearLogo() {
        pendingLogo = null;
        clearLogoRequested = true;
        logoLabel.setText("No logo");
        clearLogoButton.setDisable(true);
        showLogo(null);
    }

    @FXML
    private void onSave() {
        hideAlert();
        try {
            CompanyProfileService.Form form = new CompanyProfileService.Form(
                    nameField.getText(), registrationField.getText(), addressField.getText(),
                    phoneField.getText(), emailField.getText());

            companyProfileSave(form);
            onReload();
        } catch (CubsException failure) {
            showAlert(errors.describe(failure));
        } catch (RuntimeException unexpected) {
            showAlert(errors.text("error.unexpected"));
        }
    }

    private void companyProfileSave(CompanyProfileService.Form form) {
        CompanyProfileService.Logo logo = pendingLogo;
        if (clearLogoRequested) {
            // An empty, valid-looking logo is not what "no logo" means; the service only replaces
            // the stored image when a logo is supplied, so clearing is a separate explicit call.
            profileService.clearLogo();
            logo = null;
        }
        profileService.save(form, logo);
    }

    private void updatePreview() {
        previewName.setText(blankToPlaceholder(nameField.getText(), "Company name"));
        previewRegistration.setText(blankToPlaceholder(registrationField.getText(), "Registration number"));
        previewAddress.setText(blankToPlaceholder(addressField.getText(), "Address"));
        previewContact.setText(
                blankToPlaceholder(phoneField.getText(), "Phone")
                        + "  ·  " + blankToPlaceholder(emailField.getText(), "E-mail"));
    }

    private void showLogo(byte[] data) {
        if (data == null || data.length == 0) {
            logoPreview.setImage(null);
            return;
        }
        logoPreview.setImage(new Image(new ByteArrayInputStream(data)));
    }

    private static String blankToPlaceholder(String value, String placeholder) {
        return value == null || value.isBlank() ? placeholder : value;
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
}
