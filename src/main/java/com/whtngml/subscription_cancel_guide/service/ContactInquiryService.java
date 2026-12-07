package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.ContactCategory;
import com.whtngml.subscription_cancel_guide.domain.ContactInquiry;
import com.whtngml.subscription_cancel_guide.domain.ContactStatus;
import com.whtngml.subscription_cancel_guide.dto.ContactInquiryForm;
import com.whtngml.subscription_cancel_guide.dto.ServiceReportForm;
import com.whtngml.subscription_cancel_guide.repository.ContactInquiryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.List;

@Service @RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContactInquiryService {
    private final ContactInquiryRepository inquiries;

    @Transactional
    public void submit(AppUser owner, ContactInquiryForm form) {
        if (form.getCategory() == ContactCategory.ACCOUNT && owner == null) {
            throw new IllegalArgumentException("계정·알림 문의는 로그인 후 접수할 수 있어요.");
        }
        inquiries.save(new ContactInquiry(owner, form.getCategory(), form.getReplyEmail().strip(),
                form.getSubject().strip(), form.getMessage().strip()));
    }

    @Transactional
    public void submitServiceReport(AppUser owner, ServiceReportForm form) {
        String name = form.getServiceName().strip();
        StringBuilder message = new StringBuilder("서비스 이름: ").append(name);
        if (form.getOfficialUrl() != null && !form.getOfficialUrl().isBlank()) {
            message.append("\n공식 사이트: ").append(form.getOfficialUrl().strip());
        }
        if (form.getDetails() != null && !form.getDetails().isBlank()) {
            message.append("\n\n추가 설명\n").append(form.getDetails().strip());
        }
        inquiries.save(new ContactInquiry(owner, ContactCategory.SITE, form.getReplyEmail().strip(),
                "[서비스 제보] " + name, message.toString()));
    }

    public List<ContactInquiry> all() { return inquiries.findAllByOrderByStatusAscCreatedAtAsc(); }
    public long openCount() { return inquiries.countByStatusNot(ContactStatus.COMPLETED); }
    public ContactInquiry get(Long id) { return inquiries.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)); }
    @Transactional public void setStatus(Long id, ContactStatus status) { get(id).changeStatus(status); }
}
