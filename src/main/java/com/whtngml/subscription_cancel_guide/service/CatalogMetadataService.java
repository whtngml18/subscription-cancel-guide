package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.*;
import com.whtngml.subscription_cancel_guide.dto.CatalogMetadataForm;
import com.whtngml.subscription_cancel_guide.repository.*;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogMetadataService {
    private final SubscriptionRepository subscriptions;
    private final SubscriptionPlanRepository plans;
    private final ServiceSearchAliasRepository aliases;
    private final Validator validator;

    public Subscription getSubscription(Long id) {
        return subscriptions.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public CatalogMetadataForm getForm(Long id) {
        getSubscription(id);
        CatalogMetadataForm form = new CatalogMetadataForm();
        for (SubscriptionPlan plan : plans.findAllBySubscription_IdOrderById(id)) {
            CatalogMetadataForm.PlanForm row = new CatalogMetadataForm.PlanForm();
            row.setId(plan.getId());
            row.setName(plan.getName());
            row.setAmount(plan.getAmount());
            row.setCurrency(plan.getCurrency());
            row.setPeriod(plan.getPeriod());
            row.setMonthlyEquivalentKrw(plan.getMonthlyEquivalentKrw());
            row.setSourceUrl(plan.getSourceUrl());
            row.setVerifiedAt(plan.getVerifiedAt());
            row.setBenefits(plan.getBenefits());
            row.setActive(plan.isActive());
            form.getPlans().add(row);
        }
        for (ServiceSearchAlias alias : aliases.findAllBySubscription_IdOrderById(id)) {
            CatalogMetadataForm.AliasForm row = new CatalogMetadataForm.AliasForm();
            row.setId(alias.getId());
            row.setType(alias.getType());
            row.setValue(alias.getValue());
            form.getAliases().add(row);
        }
        return form;
    }

    @Transactional
    public void save(Long id, CatalogMetadataForm form) {
        if (!validator.validate(form).isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Subscription subscription = subscriptions.findForCatalogUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Map<Long, SubscriptionPlan> oldPlans = plans.findAllBySubscription_IdOrderById(id).stream()
                .collect(Collectors.toMap(SubscriptionPlan::getId, Function.identity()));
        Map<Long, ServiceSearchAlias> oldAliases = aliases.findAllBySubscription_IdOrderById(id).stream()
                .collect(Collectors.toMap(ServiceSearchAlias::getId, Function.identity()));
        var planIds = new HashSet<Long>();
        for (var row : form.getPlans()) {
            if (row.isEmpty()) continue;
            SubscriptionPlan plan = row.getId() == null ? new SubscriptionPlan(subscription) : oldPlans.get(row.getId());
            if (plan == null || (row.getId() != null && !planIds.add(row.getId()))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            var monthly = row.getMonthlyEquivalentKrw();
            if ("KRW".equals(row.getCurrency())) {
                monthly = row.getPeriod() == BillingPeriod.YEARLY
                        ? row.getAmount().divide(java.math.BigDecimal.valueOf(12), 4, RoundingMode.HALF_UP) : row.getAmount();
            }
            plan.update(row.getName().strip(), row.getAmount(), row.getCurrency(), row.getPeriod(), monthly,
                    row.getSourceUrl().strip(), row.getVerifiedAt(), row.getBenefits(), row.isActive());
            plans.save(plan);
        }
        plans.deleteAll(oldPlans.values().stream().filter(p -> !planIds.contains(p.getId())).toList());
        var aliasIds = new HashSet<Long>();
        var values = new HashSet<String>();
        for (var row : form.getAliases()) {
            if (row.isEmpty() || (row.isSuggested() && !row.isAccepted())) continue;
            ServiceSearchAlias alias = row.getId() == null ? new ServiceSearchAlias(subscription) : oldAliases.get(row.getId());
            if (alias == null || (row.getId() != null && !aliasIds.add(row.getId()))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            String value = row.getType() == SearchAliasType.DOMAIN ? CatalogDomain.host(row.getValue()) : row.getValue().strip();
            if (!values.add(row.getType() + ":" + value.toLowerCase(java.util.Locale.ROOT))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "같은 검색 표기가 중복됐어요.");
            }
            alias.update(row.getType(), value);
            aliases.save(alias);
        }
        aliases.deleteAll(oldAliases.values().stream().filter(a -> !aliasIds.contains(a.getId())).toList());
    }
}

