package com.cubs.reporting.template;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReportTemplateSettingRepository extends JpaRepository<ReportTemplateSetting, Integer> {

    List<ReportTemplateSetting> findByTemplateTemplateId(Integer templateId);

    void deleteByTemplateTemplateId(Integer templateId);
}
