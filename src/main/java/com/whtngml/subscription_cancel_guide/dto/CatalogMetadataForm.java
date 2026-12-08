package com.whtngml.subscription_cancel_guide.dto;

import com.whtngml.subscription_cancel_guide.domain.BillingPeriod;
import com.whtngml.subscription_cancel_guide.domain.SearchAliasType;
import com.whtngml.subscription_cancel_guide.service.CatalogDomain;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;

@Getter @Setter
public class CatalogMetadataForm {
    @Valid @NotNull @Size(max = 50)
    private List<PlanForm> plans = new ArrayList<>();

    @Valid @NotNull @Size(max = 100)
    private List<AliasForm> aliases = new ArrayList<>();

    @Getter @Setter
    public static class PlanForm {
        private Long id;
        @Size(max = 100)
        private String name = "";
        @DecimalMin(value = "0", message = "금액은 0 이상이어야 해요.")
        @DecimalMax("99999999999999999.99")
        @Digits(integer = 17, fraction = 2)
        private BigDecimal amount;
        @Pattern(regexp = "[A-Z]{3}", message = "통화는 KRW, USD처럼 세 글자로 입력해 주세요.")
        private String currency = "KRW";
        private BillingPeriod period = BillingPeriod.MONTHLY;
        @DecimalMin("0") @Digits(integer = 15, fraction = 4)
        private BigDecimal monthlyEquivalentKrw;
        @Size(max = 500)
        @Pattern(regexp = "^$|https?://[^\\s]+", message = "출처는 http 또는 https 주소로 입력해 주세요.")
        private String sourceUrl = "";
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @PastOrPresent
        private LocalDate verifiedAt;
        @Size(max = 1000)
        private String benefits = "";
        private boolean active = true;

        public boolean isEmpty() {
            return id == null && (name == null || name.isBlank()) && amount == null
                    && (sourceUrl == null || sourceUrl.isBlank()) && verifiedAt == null
                    && (benefits == null || benefits.isBlank()) && monthlyEquivalentKrw == null;
        }

        @AssertTrue(message = "상품명, 금액, 결제 주기, 유효한 통화, 공식 출처와 확인일을 모두 입력해 주세요.")
        public boolean isCompleteOrEmpty() {
            if (isEmpty()) return true;
            boolean validCurrency = true;
            try { Currency.getInstance(currency); } catch (IllegalArgumentException | NullPointerException ex) { validCurrency = false; }
            return name != null && !name.isBlank() && amount != null && period != null && validCurrency
                    && sourceUrl != null && !sourceUrl.isBlank() && verifiedAt != null;
        }
    }

    @Getter @Setter
    public static class AliasForm {
        private Long id;
        private SearchAliasType type = SearchAliasType.SERVICE_NAME;
        @Size(max = 250)
        private String value = "";
        /** AI가 제안한 후보 줄인지. 후보는 관리자가 accepted를 체크해야 저장된다 */
        private boolean suggested;
        private boolean accepted;

        public boolean isEmpty() {
            return id == null && (value == null || value.isBlank());
        }

        @AssertTrue(message = "검색 표기와 유형을 확인해 주세요. 사이트 주소는 실제 도메인 형식으로 입력해 주세요.")
        public boolean isCompleteOrEmpty() {
            return isEmpty() || (type != null && value != null && !value.isBlank()
                    && (type != SearchAliasType.DOMAIN || CatalogDomain.host(value) != null));
        }
    }
}

