package com.cubs.masterdata.companyprofile;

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

/**
 * The company profile — use case CUBS_10.
 *
 * <p>Exactly one profile: CUBS_10 rule "the system keeps exactly one (1) company profile", which
 * the schema enforces with {@code CHECK (company_id = 1)}.</p>
 */
@Service
public class CompanyProfileService {

    /** CUBS_10 constraint: PNG or JPG, at most two megabytes. */
    public static final long MAX_LOGO_BYTES = 2L * 1024 * 1024;

    public record Form(String companyName, String registrationNumber, String address,
                       String phoneNumber, String email) {
    }

    /** A chosen logo file, already read into memory by the file chooser. */
    public record Logo(byte[] data, String filename, String contentType) {
    }

    private final CompanyProfileRepository repository;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public CompanyProfileService(CompanyProfileRepository repository, AuditService audit,
                                 SessionContext session, Clock clock) {
        this.repository = repository;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    /** The profile, or an empty shell when the database has none yet. */
    @Transactional(readOnly = true)
    public CompanyProfile get() {
        return repository.findById(CompanyProfile.SINGLETON_ID).orElseGet(() -> {
            CompanyProfile blank = new CompanyProfile();
            blank.setCompanyId(CompanyProfile.SINGLETON_ID);
            blank.setCompanyName("");
            blank.setRegistrationNumber("");
            blank.setAddress("");
            blank.setPhoneNumber("");
            blank.setEmail("");
            return blank;
        });
    }

    @Transactional
    public CompanyProfile save(Form rawForm, Logo logo) {
        Form form = trim(rawForm);
        validate(form);
        validateLogo(logo);

        CompanyProfile profile = repository.findById(CompanyProfile.SINGLETON_ID)
                .orElseGet(() -> {
                    CompanyProfile created = new CompanyProfile();
                    created.setCompanyId(CompanyProfile.SINGLETON_ID);
                    return created;
                });

        String before = "name=" + profile.getCompanyName()
                + ", registration=" + profile.getRegistrationNumber();

        profile.setCompanyName(form.companyName());
        profile.setRegistrationNumber(form.registrationNumber());
        profile.setAddress(form.address());
        profile.setPhoneNumber(form.phoneNumber());
        profile.setEmail(form.email());

        if (logo != null) {
            profile.setLogoData(logo.data());
            profile.setLogoFilename(logo.filename());
            profile.setLogoContentType(logo.contentType());
        }

        profile.setUpdatedAt(LocalDateTime.now(clock));
        profile.setUpdatedBy(session.require().userId());
        repository.save(profile);

        audit.record(AuditEvent.of(ModuleCode.COMPANY_PROFILE, AuditAction.DOCUMENT_UPDATED)
                .description("Updated the company profile")
                .oldValues(before)
                .newValues("name=" + profile.getCompanyName()
                        + ", registration=" + profile.getRegistrationNumber()));

        return profile;
    }

    /** Removes the stored logo without touching the rest of the profile. */
    @Transactional
    public void clearLogo() {
        CompanyProfile profile = repository.findById(CompanyProfile.SINGLETON_ID).orElse(null);
        if (profile == null) {
            return;
        }
        profile.setLogoData(null);
        profile.setLogoFilename(null);
        profile.setLogoContentType(null);
        profile.setUpdatedAt(LocalDateTime.now(clock));
        profile.setUpdatedBy(session.require().userId());
        repository.save(profile);
    }

    private void validate(Form form) {
        // E-1: "All fields are required".
        if (isBlank(form.companyName()) || isBlank(form.registrationNumber())
                || isBlank(form.address()) || isBlank(form.phoneNumber()) || isBlank(form.email())) {
            throw new CubsException(ErrorCode.COMPANY_INCOMPLETE);
        }
        if (form.companyName().length() > 100) {
            throw new CubsException(ErrorCode.COMPANY_INCOMPLETE,
                    "The company name shall not exceed 100 characters.");
        }
        if (form.address().length() > 250) {
            throw new CubsException(ErrorCode.COMPANY_INCOMPLETE,
                    "The company address shall not exceed 250 characters.");
        }
    }

    private void validateLogo(Logo logo) {
        if (logo == null) {
            return;
        }
        // E-2: "The logo must be a PNG or JPG file and must not exceed 2 MB".
        String type = logo.contentType() == null ? "" : logo.contentType().toLowerCase();
        boolean acceptable = type.equals("image/png") || type.equals("image/jpeg");
        if (!acceptable || logo.data() == null || logo.data().length == 0
                || logo.data().length > MAX_LOGO_BYTES) {
            throw new CubsException(ErrorCode.COMPANY_LOGO_INVALID);
        }
    }

    private static Form trim(Form form) {
        return new Form(trimToNull(form.companyName()), trimToNull(form.registrationNumber()),
                trimToNull(form.address()), trimToNull(form.phoneNumber()), trimToNull(form.email()));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
