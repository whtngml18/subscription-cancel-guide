package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.GuideCapture;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuideCaptureRepository extends JpaRepository<GuideCapture, Long> {
}
