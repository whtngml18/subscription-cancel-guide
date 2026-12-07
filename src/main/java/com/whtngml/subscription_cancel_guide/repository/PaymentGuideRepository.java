package com.whtngml.subscription_cancel_guide.repository;
import com.whtngml.subscription_cancel_guide.domain.*; import org.springframework.data.jpa.repository.JpaRepository; import java.util.List;
public interface PaymentGuideRepository extends JpaRepository<PaymentGuide,Long>{
 List<PaymentGuide> findAllBySubscription_IdOrderByRouteAscModeAscIdAsc(Long id);
 List<PaymentGuide> findAllBySubscription_IdAndModeOrderByRouteAscIdAsc(Long id,GuideMode mode);
 void deleteAllBySubscription_Id(Long id);
}
