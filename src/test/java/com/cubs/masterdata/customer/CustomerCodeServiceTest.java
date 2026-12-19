package com.cubs.masterdata.customer;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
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
 * Customer code generation and settings — CUBS_02, against the real schema.
 */
@SpringBootTest
@Transactional
class CustomerCodeServiceTest {

    private static final String DEFAULT_FORMAT = "{PREFIX}-{NAME:1}{SEQ:4}";

    @Autowired private CustomerService customers;
    @Autowired private CustomerCodeService codes;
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

    @Test
    @DisplayName("Seeded settings render 300-{first letter}{sequence}, and the sequence increments per initial")
    void generatedCodesFollowTheDefaultFormat() {
        assertThat(codes.current().getCodePrefix()).isEqualTo("300");
        assertThat(codes.current().getCodeFormat()).isEqualTo(DEFAULT_FORMAT);

        String first = customers.create(form(null, "Alpha " + suffix())).getCustomerCode();
        String second = customers.create(form(null, "Ant " + suffix())).getCustomerCode();
        String other = customers.create(form(null, "Beta " + suffix())).getCustomerCode();

        assertThat(first).matches("300-A\\d{4,}");
        assertThat(second).matches("300-A\\d{4,}");
        assertThat(sequenceOf(second, "300-A")).isEqualTo(sequenceOf(first, "300-A") + 1);
        assertThat(other).matches("300-B\\d{4,}");
    }

    @Test
    @DisplayName("A typed-in code is trimmed and upper-cased, must be unique, and is kept when the customer is edited")
    void manualCodesAreNormalisedUniqueAndImmutable() {
        String code = "M-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Customer created = customers.create(new CustomerService.Form(
                "  " + code.toLowerCase() + "  ", "Mco " + shortSuffix(),
                null, null, null, null, null, null));
        assertThat(created.getCustomerCode()).isEqualTo(code);

        assertThatThrownBy(() -> customers.create(new CustomerService.Form(
                code.toLowerCase(), "Dup " + shortSuffix(),
                null, null, null, null, null, null)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_CODE_DUPLICATE);

        String newName = "Ren " + shortSuffix();
        Customer updated = customers.update(created.getCustomerId(), new CustomerService.Form(
                "IGNORED-CODE", newName, null, null, null, null, null, null));
        assertThat(updated.getCustomerCode()).isEqualTo(code);
        assertThat(customers.search(newName, null)).singleElement()
                .extracting(Customer::getCustomerCode).isEqualTo(code);
    }

    @Test
    @DisplayName("A code over 30 characters is rejected")
    void codeLengthIsValidated() {
        assertThatThrownBy(() -> customers.create(new CustomerService.Form(
                "C".repeat(31), "Long Code Co " + suffix(), null, null, null, null, null, null)))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_CODE_INVALID);
    }

    @Test
    @DisplayName("Generated codes continue after a manually typed code in the same group, and search finds a code")
    void manualCodeIsCountedAndSearchable() {
        codes.update("K9", DEFAULT_FORMAT);

        String manual = "K9-Q0007";
        String manualName = "Quill " + suffix();
        customers.create(new CustomerService.Form(manual, manualName, null, null, null, null, null, null));

        Customer generated = customers.create(form(null, "Quasar " + suffix()));
        assertThat(generated.getCustomerCode()).isEqualTo("K9-Q0008");

        assertThat(customers.search(manual.toLowerCase(), null)).singleElement()
                .extracting(Customer::getCustomerName).isEqualTo(manualName);
    }

    @Test
    @DisplayName("A format change applies only to new customers and never rewinds the sequence")
    void formatChangeAppliesOnlyToNewCustomers() {
        codes.update("K9", "{PREFIX}-{NAME:2}{SEQ:4}");
        String firstCode = customers.create(form(null, "Qubit One " + suffix())).getCustomerCode();
        String firstSeq = firstCode.substring("K9-QU".length());
        assertThat(firstCode).matches("K9-QU\\d{4,}");

        codes.update("K9", "{PREFIX}/{NAME:1}-{SEQ:4}");
        String secondCode = customers.create(form(null, "Qubit Two " + suffix())).getCustomerCode();
        assertThat(secondCode).matches("K9/Q-\\d{4,}");

        codes.update("K9", "{PREFIX}-{NAME:2}{SEQ:4}");
        String thirdCode = customers.create(form(null, "Qubit Three " + suffix())).getCustomerCode();
        assertThat(thirdCode).isEqualTo("K9-QU"
                + String.format("%04d", Integer.parseInt(firstSeq) + 1));
    }

    @Test
    @DisplayName("An unusable prefix or format is rejected and the stored settings stay as they were")
    void invalidSettingsAreRejected() {
        String before = codes.current().getCodeFormat();

        assertThatThrownBy(() -> codes.update("", DEFAULT_FORMAT))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_CODE_INVALID);
        assertThatThrownBy(() -> codes.update("TOOLONGPREFIX", DEFAULT_FORMAT))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_CODE_INVALID);
        assertThatThrownBy(() -> codes.update("300", "{PREFIX}-{NAME:1}"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_CODE_INVALID);
        assertThatThrownBy(() -> codes.update("300", "{PREFIX}-{SEQ:2}"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.CUSTOMER_CODE_INVALID);

        assertThat(codes.current().getCodeFormat()).isEqualTo(before);
        assertThat(codes.current().getCodePrefix()).isEqualTo("300");
    }

    @Test
    @DisplayName("The sample preview uses Testing Company and the next number, or a dash while the format is unusable")
    void samplePreviewUsesTestingCompany() {
        codes.update("300", DEFAULT_FORMAT);

        assertThat(codes.sample("300", DEFAULT_FORMAT)).matches("300-T\\d{4,}");
        assertThat(codes.sample(" 300 ", " {PREFIX}-{NAME:1}{SEQ:4} "))
                .matches("300-T\\d{4,}");
        assertThat(codes.sample("", DEFAULT_FORMAT)).isNull();
        assertThat(codes.sample("300", "{PREFIX}-{NAME:1}")).isNull();
    }

    private static CustomerService.Form form(String code, String name) {
        return new CustomerService.Form(code, name, null, null, null, null, null, null);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** Short enough for the customer search's phone clause (VARCHAR(20), pattern adds two %). */
    private static String shortSuffix() {
        return UUID.randomUUID().toString().substring(0, 6);
    }

    private static int sequenceOf(String code, String group) {
        assertThat(code).startsWith(group);
        return Integer.parseInt(code.substring(group.length()));
    }
}
