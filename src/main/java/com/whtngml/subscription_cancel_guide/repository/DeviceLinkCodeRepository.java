package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.DeviceLinkCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeviceLinkCodeRepository extends JpaRepository<DeviceLinkCode, Long> {
    void deleteAllByOwner(AppUser owner);

    List<DeviceLinkCode> findAllByCodeHash(String codeHash);
}
