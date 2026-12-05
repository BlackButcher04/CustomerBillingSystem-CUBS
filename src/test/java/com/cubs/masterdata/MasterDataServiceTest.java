package com.cubs.masterdata;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.masterdata.companyprofile.CompanyProfileService;
import com.cubs.masterdata.customer.Customer;
import com.cubs.masterdata.customer.CustomerService;
import com.cubs.masterdata.documentnumber.DocumentNumberService;
import com.cubs.masterdata.documentnumber.DocumentType;
import com.cubs.masterdata.documentnumber.ResetPeriod;
import com.cubs.masterdata.paymenttype.PaymentTypeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CUBS_08, CUBS_02 and CUBS_10 validation, against the real schema.
 */
@SpringBootTest
@Transactional
class MasterDataServiceTest {

    @Autowired private PaymentTypeService paymentTypes;
    @Autowired private CustomerService customers;
    @Autowired private CompanyProfileService companyProfile;
    @Autowired private DocumentNumberService documentNumbers;
    @Autowired private SessionContext session;

    @BeforeEach
    void signIn() {
        Map<ModuleCode, AccessRight> rights = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            rights.put(module, AccessRight.ALL);
        }
        session.signIn(SignedInUser.of(1, "admin", "System Administrator", "ADMIN", rights));
    }

    @AfterEach
    void clear() {
        session.clear();
    }

    // ------------------------------------------------------------------ CUBS_08

    @Test
    @DisplayName("Only the customer name is compulsory; a customer without a phone is accepted")
    void customerNameIsTheOnlyRequiredField() {
        Customer created = customers.create(
                new CustomerService.Form("No phone customer", null, null, null, null, null, null));

        assertThat(created.getCustomerName()).isEqualTo("No phone customer");
        assertThat(created.getPhone()).isNull();
    }

    @Test
    @DisplayName("A supplied phone must still be 8 to 15 digits")
    void suppliedPhoneIsStillValidated() {
        assertThatThrownBy(() -> customers.create(
                new CustomerService.Form("Bad phone", null, "12ab", null, null, null, null)))
                .isInstanceOf(CubsException.class);
    }
    @Test
    @DisplayName("E-1: a payment type needs every field")
    void paymentTypeRequiresEveryField() {
        assertThatThrownBy(() -> paymentTypes.create(new PaymentTypeService.Form("CASHX", "", "Note")))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PAYMENT_TYPE_INCOMPLETE);
    }

    @Test
    @DisplayName("E-2: a duplicate payment type code is rejected, case-insensitively")
    void paymentTypeCodeMustBeUnique() {
        assertThatThrownBy(() -> paymentTypes.create(
                new PaymentTypeService.Form("cash", "Cash again", "Duplicate code")))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PAYMENT_TYPE_DUPLICATE);
    }

    @Test
    @DisplayName("A new payment type is stored uppercase and active")
    void paymentTypeIsNormalised() {
        String code = "T" + UUID.randomUUID().toString().substring(0, 5).toUpperCase();

        var created = paymentTypes.create(new PaymentTypeService.Form(code.toLowerCase(), "Test", "Test type"));

        assertThat(created.getCode()).isEqualTo(code);
        assertThat(created.getStatus().isActive()).isTrue();
        assertThat(paymentTypes.active()).anyMatch(type -> type.getCode().equals(code));
    }

    // ------------------------------------------------------------------ CUBS_02

    @Test
    @DisplayName("A customer needs a name; the phone is optional")
    void customerRequiresOnlyAName() {
        assertThatThrownBy(() -> customers.create(
                new CustomerService.Form("   ", null, "0123456789", null, null, null, null)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_INCOMPLETE);

        // The same customer with a name and no phone is accepted.
        Customer created = customers.create(
                new CustomerService.Form("Name only", null, null, null, null, null, null));
        assertThat(created.getPhone()).isNull();
    }

    @Test
    @DisplayName("The phone must be 8 to 15 digits")
    void customerPhoneLength() {
        assertThatThrownBy(() -> customers.create(
                new CustomerService.Form("Short Phone Co", null, "123", null, null, null, null)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_INCOMPLETE);
    }

    @Test
    @DisplayName("E-2: a duplicate customer name is rejected")
    void customerNameMustBeUnique() {
        String name = "Customer " + UUID.randomUUID().toString().substring(0, 8);
        customers.create(new CustomerService.Form(name, null, "0123456789", null, null, null, null));

        assertThatThrownBy(() -> customers.create(
                new CustomerService.Form(name, null, "0123456789", null, null, null, null)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_DUPLICATE);
    }

    @Test
    @DisplayName("Optional customer fields may be left empty")
    void customerOptionalFields() {
        String name = "Optional " + UUID.randomUUID().toString().substring(0, 8);

        var created = customers.create(new CustomerService.Form(name, null, "0123456789",
                null, null, null, null));

        assertThat(created.getCustomerName()).isEqualTo(name);
        assertThat(created.getEmail()).isNull();
        assertThat(created.getAttention()).isNull();
    }

    @Test
    @DisplayName("Deactivating removes a customer from the active list but keeps the record")
    void customerDeactivation() {
        String name = "Deact " + UUID.randomUUID().toString().substring(0, 8);
        var created = customers.create(new CustomerService.Form(name, null, "0123456789",
                null, null, null, null));

        customers.deactivate(created.getCustomerId());

        assertThat(customers.active()).noneMatch(customer -> customer.getCustomerId().equals(created.getCustomerId()));
        assertThat(customers.search(name, null)).hasSize(1);
    }

    // ------------------------------------------------------------------ CUBS_10

    @Test
    @DisplayName("E-1: every company profile field is required")
    void companyProfileRequiresEveryField() {
        assertThatThrownBy(() -> companyProfile.save(
                new CompanyProfileService.Form("", "REG", "Addr", "0123456789", "a@b.c"), null))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.COMPANY_INCOMPLETE);
    }

    @Test
    @DisplayName("E-2: an oversized or wrongly-typed logo is rejected")
    void logoValidation() {
        var form = new CompanyProfileService.Form("Company", "REG-1", "Address", "0123456789", "a@b.c");

        assertThatThrownBy(() -> companyProfile.save(form,
                new CompanyProfileService.Logo(new byte[]{1, 2, 3}, "logo.gif", "image/gif")))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.COMPANY_LOGO_INVALID);

        byte[] tooBig = new byte[(int) CompanyProfileService.MAX_LOGO_BYTES + 1];
        assertThatThrownBy(() -> companyProfile.save(form,
                new CompanyProfileService.Logo(tooBig, "logo.png", "image/png")))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.COMPANY_LOGO_INVALID);
    }

    @Test
    @DisplayName("A valid profile is stored and readable back")
    void companyProfileRoundTrip() {
        var form = new CompanyProfileService.Form("CUBS Sdn Bhd", "202601234567",
                "1 Jalan Test, Kuala Lumpur", "0312345678", "hello@cubs.test");

        companyProfile.save(form, null);

        var stored = companyProfile.get();
        assertThat(stored.getCompanyName()).isEqualTo("CUBS Sdn Bhd");
        assertThat(stored.getRegistrationNumber()).isEqualTo("202601234567");
    }

    // ------------------------------------------------------------------ CUBS_09

    @Test
    @DisplayName("E-2: a format without a running number is rejected by the service")
    void documentNumberFormatValidation() {
        var quotation = documentNumbers.all().stream()
                .filter(setting -> setting.getDocType() == DocumentType.QUOTATION)
                .findFirst()
                .orElseThrow();

        assertThatThrownBy(() -> documentNumbers.update(
                quotation.getSettingId(),
                new DocumentNumberService.Form(DocumentType.QUOTATION, quotation.getDocPrefix(),
                        "QQ-{YYYY}", ResetPeriod.MONTHLY)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.DOCUMENT_NUMBER_FORMAT_INVALID);
    }

    @Test
    @DisplayName("The three seeded formats are valid and preview as expected")
    void seededFormatsPreview() {
        assertThat(documentNumbers.all()).hasSize(3);
        for (var setting : documentNumbers.all()) {
            assertThat(documentNumbers.preview(setting.getDocType()))
                    .as("preview for %s", setting.getDocType())
                    .matches("(QT|CS|PM)-\\d{6}-\\d{4}");
        }
    }
}
