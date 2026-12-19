package com.cubs.masterdata.customer;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface CustomerCodeSettingRepository extends JpaRepository<CustomerCodeSetting, Integer> {

    /**
     * Reads the single settings row with a write lock, so two customers saved at the same moment
     * are issued codes one after the other instead of both seeing the same last code.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CustomerCodeSetting s where s.settingId = 1")
    Optional<CustomerCodeSetting> lock();
}
