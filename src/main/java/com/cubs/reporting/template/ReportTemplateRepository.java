package com.cubs.reporting.template;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReportTemplateRepository extends JpaRepository<ReportTemplate, Integer> {

    List<ReportTemplate> findByTemplateKeyOrderByTemplateScopeAscTemplateNameAsc(ReportTemplateKey key);

    /** The layouts a user may pick from: the system ones plus their own. */
    List<ReportTemplate> findByTemplateKeyAndTemplateScopeOrderByTemplateNameAsc(
            ReportTemplateKey key, String scope);

    List<ReportTemplate> findByTemplateKeyAndOwnerUserIdOrderByTemplateNameAsc(
            ReportTemplateKey key, Integer ownerUserId);

    Optional<ReportTemplate> findFirstByTemplateKeyAndTemplateScopeAndDefaultTemplateTrue(
            ReportTemplateKey key, String scope);

    Optional<ReportTemplate> findFirstByTemplateKeyAndOwnerUserIdAndDefaultTemplateTrue(
            ReportTemplateKey key, Integer ownerUserId);

    Optional<ReportTemplate> findByTemplateKeyAndTemplateNameIgnoreCase(
            ReportTemplateKey key, String templateName);

    Optional<ReportTemplate> findByTemplateKeyAndTemplateNameIgnoreCaseAndTemplateIdNot(
            ReportTemplateKey key, String templateName, Integer templateId);

    List<ReportTemplate> findByDefaultTemplateTrue();
}
