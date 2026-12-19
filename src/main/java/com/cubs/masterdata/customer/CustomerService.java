package com.cubs.masterdata.customer;

import com.cubs.core.domain.RecordStatus;
import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The customer register — use case CUBS_02.
 *
 * <p>CUBS_02 rules: the name is mandatory while the phone, address, billing address,
 * registration number, e-mail and attention are optional; a customer name is unique; and a
 * customer is never deleted while a document refers to it. The in-use check needs the document
 * tables, so for now every removal is a deactivation, which is always safe.</p>
 */
@Service
public class CustomerService {

    public record Form(
            String customerCode,
            String customerName,
            String registrationNo,
            String phone,
            String email,
            String address,
            String billingAddress,
            String attention) {

        /** The original seven-field form: the code is generated when it is left blank. */
        public Form(String customerName, String registrationNo, String phone, String email,
                    String address, String billingAddress, String attention) {
            this(null, customerName, registrationNo, phone, email, address, billingAddress,
                    attention);
        }
    }

    private final CustomerRepository repository;
    private final CustomerCodeService codes;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public CustomerService(CustomerRepository repository, CustomerCodeService codes,
                           AuditService audit, SessionContext session, Clock clock) {
        this.repository = repository;
        this.codes = codes;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Customer> search(String text, RecordStatus status) {
        Specification<Customer> filter = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (text != null && !text.isBlank()) {
                String pattern = "%" + text.trim().toLowerCase() + "%";
                conditions.add(cb.or(
                        cb.like(cb.lower(root.get("customerName")), pattern),
                        cb.like(cb.lower(root.get("customerCode")), pattern),
                        cb.like(cb.lower(root.get("phone")), pattern),
                        cb.like(cb.lower(root.get("attention")), pattern)));
            }
            if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
            }
            return conditions.isEmpty()
                    ? cb.conjunction()
                    : cb.and(conditions.toArray(Predicate[]::new));
        };
        return repository.findAll(filter, Sort.by("customerName"));
    }

    /** Only active customers can be chosen on a new document. */
    @Transactional(readOnly = true)
    public List<Customer> active() {
        return repository.findByStatusOrderByCustomerNameAsc(RecordStatus.ACTIVE);
    }

    @Transactional
    public Customer create(Form rawForm) {
        Form form = trim(rawForm);
        validate(form, null);

        String customerCode = form.customerCode();
        if (customerCode == null) {
            customerCode = codes.nextCode(form.customerName());
        } else if (repository.existsByCustomerCodeIgnoreCase(customerCode)) {
            throw new CubsException(ErrorCode.CUSTOMER_CODE_DUPLICATE);
        }

        Customer customer = new Customer();
        customer.setCustomerCode(customerCode);
        apply(customer, form);
        customer.setStatus(RecordStatus.ACTIVE);
        customer.setCreatedAt(LocalDateTime.now(clock));
        customer.setCreatedBy(session.require().userId());
        repository.save(customer);

        audit.record(AuditEvent.of(ModuleCode.CUSTOMER, AuditAction.DOCUMENT_CREATED)
                .description("Created customer '" + customer.getCustomerName() + "'")
                .newValues("code=" + customer.getCustomerCode()
                        + ", name=" + customer.getCustomerName() + ", phone=" + customer.getPhone()));

        return customer;
    }

    @Transactional
    public Customer update(Integer id, Form rawForm) {
        Form form = trim(rawForm);
        validate(form, id);

        Customer customer = repository.findById(id)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The customer no longer exists."));

        String before = "name=" + customer.getCustomerName() + ", phone=" + customer.getPhone()
                + ", attention=" + customer.getAttention();

        apply(customer, form);
        customer.setUpdatedAt(LocalDateTime.now(clock));
        customer.setUpdatedBy(session.require().userId());
        repository.save(customer);

        audit.record(AuditEvent.of(ModuleCode.CUSTOMER, AuditAction.DOCUMENT_UPDATED)
                .description("Updated customer '" + customer.getCustomerName() + "'")
                .oldValues(before)
                .newValues("name=" + customer.getCustomerName() + ", phone=" + customer.getPhone()
                        + ", attention=" + customer.getAttention()));

        return customer;
    }

    /**
     * CUBS_02 A-2: "the system removes the customer from the active customer list", and the rule
     * says the record is kept for the documents and the audit trail that refer to it.
     */
    @Transactional
    public void deactivate(Integer id) {
        Customer customer = repository.findById(id)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The customer no longer exists."));
        if (customer.getStatus() == RecordStatus.INACTIVE) {
            return;
        }
        customer.setStatus(RecordStatus.INACTIVE);
        customer.setUpdatedAt(LocalDateTime.now(clock));
        customer.setUpdatedBy(session.require().userId());
        repository.save(customer);

        audit.record(AuditEvent.of(ModuleCode.CUSTOMER, AuditAction.DOCUMENT_UPDATED)
                .description("Deactivated customer '" + customer.getCustomerName() + "'")
                .oldValues("status=ACTIVE")
                .newValues("status=INACTIVE"));
    }

    private void apply(Customer customer, Form form) {
        customer.setCustomerName(form.customerName());
        customer.setRegistrationNo(form.registrationNo());
        customer.setPhone(form.phone());
        customer.setEmail(form.email());
        customer.setAddress(form.address());
        customer.setBillingAddress(form.billingAddress());
        customer.setAttention(form.attention());
    }

    private void validate(Form form, Integer editingId) {
        // CUBS_02 E-1 originally required both. The owner made the name the only compulsory
        // field, so the phone is optional while its format still applies when it is given.
        if (isBlank(form.customerName())) {
            throw new CubsException(ErrorCode.CUSTOMER_INCOMPLETE);
        }
        if (form.customerName().length() > 100) {
            throw new CubsException(ErrorCode.CUSTOMER_INCOMPLETE,
                    "The customer name shall not exceed 100 characters.");
        }
        if (form.customerCode() != null && form.customerCode().length() > 30) {
            throw new CubsException(ErrorCode.CUSTOMER_CODE_INVALID,
                    "The customer code shall not exceed 30 characters.");
        }
        if (!isBlank(form.phone()) && !form.phone().matches("\\d{8,15}")) {
            throw new CubsException(ErrorCode.CUSTOMER_INCOMPLETE,
                    "The customer phone shall accept between 8 and 15 digits.");
        }
        if (form.address() != null && form.address().length() > 250) {
            throw new CubsException(ErrorCode.CUSTOMER_INCOMPLETE,
                    "The customer address shall not exceed 250 characters.");
        }
        // E-2: "This customer already exists".
        boolean duplicate = editingId == null
                ? repository.existsByCustomerNameIgnoreCase(form.customerName())
                : repository.existsByCustomerNameIgnoreCaseAndCustomerIdNot(form.customerName(), editingId);
        if (duplicate) {
            throw new CubsException(ErrorCode.CUSTOMER_DUPLICATE);
        }
    }

    private static Form trim(Form form) {
        String code = trimToNull(form.customerCode());
        return new Form(
                code == null ? null : code.toUpperCase(Locale.ROOT),
                trimToNull(form.customerName()),
                trimToNull(form.registrationNo()),
                trimToNull(form.phone()),
                trimToNull(form.email()),
                trimToNull(form.address()),
                trimToNull(form.billingAddress()),
                trimToNull(form.attention()));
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
