package com.cubs.masterdata.customer;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Customer code settings and generation — CUBS_02.
 *
 * <p>The code is generated when a customer is added and left blank. The running number is read
 * from the codes already stored, not from a separate counter, so a code typed in by hand is
 * taken into account and a format change never rewinds the sequence onto a code in use. The
 * settings row is locked while a code is chosen; the unique index on {@code customer_code} is
 * the last line of defence against two saves racing each other.</p>
 */
@Service
public class CustomerCodeService {

    public static final int SETTING_ID = 1;
    private static final String SAMPLE_NAME = "Testing Company";

    private final CustomerCodeSettingRepository settings;
    private final CustomerRepository customers;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public CustomerCodeService(CustomerCodeSettingRepository settings,
                               CustomerRepository customers,
                               AuditService audit,
                               SessionContext session,
                               Clock clock) {
        this.settings = settings;
        this.customers = customers;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CustomerCodeSetting current() {
        return settings.findById(SETTING_ID)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED,
                        "The customer code settings are missing."));
    }

    /**
     * Renders the sample for the settings screen, using the sample name "Testing Company" and the
     * number that would be issued next for it. Returns {@code null} when the format is not usable
     * yet, so the screen can show a dash while the administrator types.
     */
    public String sample(String prefix, String format) {
        String cleanPrefix = prefix == null ? "" : prefix.trim().toUpperCase(Locale.ROOT);
        String cleanFormat = format == null ? "" : format.trim();
        if (cleanPrefix.isEmpty() || !CustomerCodeFormat.isValid(cleanFormat)) {
            return null;
        }
        List<String> existing = customers.findAllCodes();
        int next = CustomerCodeFormat.nextSequence(cleanFormat, cleanPrefix, SAMPLE_NAME, existing);
        return CustomerCodeFormat.render(cleanFormat, cleanPrefix, SAMPLE_NAME, next);
    }

    /**
     * Returns the next unused code for a customer. Must run inside the transaction that saves the
     * customer: the settings row stays locked until that save commits.
     */
    @Transactional
    public String nextCode(String customerName) {
        CustomerCodeSetting setting = settings.lock()
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED,
                        "The customer code settings are missing."));
        List<String> existing = customers.findAllCodes();
        int next = CustomerCodeFormat.nextSequence(setting.getCodeFormat(), setting.getCodePrefix(),
                customerName, existing);
        return CustomerCodeFormat.render(setting.getCodeFormat(), setting.getCodePrefix(),
                customerName, next);
    }

    @Transactional
    public CustomerCodeSetting update(String rawPrefix, String rawFormat) {
        String prefix = rawPrefix == null ? null : rawPrefix.trim().toUpperCase(Locale.ROOT);
        String format = rawFormat == null ? null : rawFormat.trim();
        validate(prefix, format);

        CustomerCodeSetting setting = current();
        String before = "prefix=" + setting.getCodePrefix() + ", format=" + setting.getCodeFormat();

        setting.setCodePrefix(prefix);
        setting.setCodeFormat(format);
        setting.setUpdatedAt(LocalDateTime.now(clock));
        setting.setUpdatedBy(session.require().userId());
        settings.save(setting);

        audit.record(AuditEvent.of(ModuleCode.CUSTOMER, AuditAction.DOCUMENT_UPDATED)
                .description("Updated the customer code format")
                .oldValues(before)
                .newValues("prefix=" + prefix + ", format=" + format));

        return setting;
    }

    private static void validate(String prefix, String format) {
        if (prefix == null || prefix.isEmpty()) {
            throw new CubsException(ErrorCode.CUSTOMER_CODE_INVALID, "The prefix is required.");
        }
        if (prefix.length() > 10) {
            throw new CubsException(ErrorCode.CUSTOMER_CODE_INVALID,
                    "The prefix shall not exceed 10 characters.");
        }
        if (format == null || format.isEmpty()) {
            throw new CubsException(ErrorCode.CUSTOMER_CODE_INVALID, "The format is required.");
        }
        List<String> problems = CustomerCodeFormat.validate(format);
        if (!problems.isEmpty()) {
            throw new CubsException(ErrorCode.CUSTOMER_CODE_INVALID, String.join(" ", problems));
        }
    }
}
