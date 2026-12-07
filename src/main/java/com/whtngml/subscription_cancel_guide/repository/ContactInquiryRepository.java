package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.ContactInquiry;
import com.whtngml.subscription_cancel_guide.domain.ContactStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ContactInquiryRepository extends JpaRepository<ContactInquiry, Long> {
    List<ContactInquiry> findAllByOrderByStatusAscCreatedAtAsc();
    Optional<ContactInquiry> findByIdAndOwner_Id(Long id, Long ownerId);
    long countByStatusNot(ContactStatus status);
}
