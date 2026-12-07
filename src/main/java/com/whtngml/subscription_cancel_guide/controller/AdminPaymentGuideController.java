package com.whtngml.subscription_cancel_guide.controller;
import com.whtngml.subscription_cancel_guide.domain.*;import com.whtngml.subscription_cancel_guide.dto.PaymentGuideForm;import com.whtngml.subscription_cancel_guide.service.*;import jakarta.validation.Valid;import lombok.RequiredArgsConstructor;import org.springframework.stereotype.Controller;import org.springframework.ui.Model;import org.springframework.validation.BindingResult;import org.springframework.web.bind.WebDataBinder;import org.springframework.web.bind.annotation.*;import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller @RequiredArgsConstructor @RequestMapping("/admin/guides/{id}/payment-guides")
public class AdminPaymentGuideController {
 private final PaymentGuideService service;private final GuideAdminService admin;
 @InitBinder("form") void binder(WebDataBinder b){b.setAutoGrowCollectionLimit(50);}
 @GetMapping public String edit(@PathVariable Long id,Model m){var f=service.form(id);f.getRows().add(new PaymentGuideForm.Row());m.addAttribute("form",f);return page(id,m);}
 @PostMapping public String save(@PathVariable Long id,@Valid @ModelAttribute("form") PaymentGuideForm f,BindingResult errors,Model m,RedirectAttributes redirect){if(errors.hasErrors()||f.getRows().stream().anyMatch(r->!r.empty()&&(r.getTitle()==null||r.getTitle().isBlank()||r.getInstructions()==null||r.getInstructions().isBlank()||r.getVerifiedAt()==null))){m.addAttribute("inputError","경로·안내·확인일을 모두 입력해 주세요.");return page(id,m);}service.save(id,f);redirect.addFlashAttribute("message","결제 경로 안내를 저장했어요.");return "redirect:/admin/guides/"+id+"/payment-guides";}
 private String page(Long id,Model m){m.addAttribute("subscription",admin.getSubscription(id));m.addAttribute("routes",PaymentRoute.values());m.addAttribute("modes",GuideMode.values());m.addAttribute("devices",GuideDevice.values());m.addAttribute("adminMenu","guides");return "admin/payment-guides";}
}
