package com.whtngml.subscription_cancel_guide.dto;
import com.whtngml.subscription_cancel_guide.domain.*; import jakarta.validation.Valid; import jakarta.validation.constraints.*; import lombok.Getter;import lombok.Setter;import org.springframework.format.annotation.DateTimeFormat;import java.time.LocalDate;import java.util.*;
@Getter @Setter public class PaymentGuideForm {
 @Valid @NotNull @Size(max=49) private List<Row> rows=new ArrayList<>();
 @Getter @Setter public static class Row {
  private Long id; private PaymentRoute route=PaymentRoute.WEBSITE; private GuideMode mode=GuideMode.CANCEL;
  private GuideDevice device=GuideDevice.ANY;
  @Size(max=100) private String title=""; @Size(max=4000) private String instructions=""; @Size(max=1500) private String caution="";
  @Size(max=500) @Pattern(regexp="^$|https?://[^\\s]+",message="공식 링크는 http 또는 https 주소로 입력해 주세요.") private String officialUrl="";
  @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) @PastOrPresent private LocalDate verifiedAt;
  public boolean empty(){return id==null&&(title==null||title.isBlank())&&(instructions==null||instructions.isBlank())&&(officialUrl==null||officialUrl.isBlank())&&verifiedAt==null;}
  @AssertTrue(message="경로·안내·확인일을 모두 입력해 주세요.") public boolean completeOrEmpty(){return empty()||(route!=null&&mode!=null&&device!=null&&title!=null&&!title.isBlank()&&instructions!=null&&!instructions.isBlank()&&verifiedAt!=null);}
 }
}
