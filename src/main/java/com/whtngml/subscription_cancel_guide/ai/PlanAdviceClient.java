package com.whtngml.subscription_cancel_guide.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.whtngml.subscription_cancel_guide.dto.PlanAdviceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;

@Slf4j
@Component
public class PlanAdviceClient {
    private final RestClient client;
    private final JsonMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final boolean trailingSlash;

    public PlanAdviceClient(JsonMapper objectMapper,
                            @Value("${app.ai.base-url}") String baseUrl,
                            @Value("${app.ai.api-key}") String apiKey,
                            @Value("${app.ai.model}") String model,
                            @Value("${app.ai.trailing-slash:false}") boolean trailingSlash) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.model = model;
        this.trailingSlash = trailingSlash;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(35));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey).build();
    }

    public boolean isAvailable() { return apiKey != null && !apiKey.isBlank(); }

    public String advise(PlanAdviceContext context) {
        if (!isAvailable()) return "AI 추천 연결이 아직 설정되지 않았어요. 현재 등록된 요금제와 이용 횟수를 직접 비교해 주세요.";
        String safeContext;
        try {
            safeContext = objectMapper.writeValueAsString(context);
        } catch (JacksonException exception) {
            return "요금제 정보를 분석할 수 없어요. 잠시 뒤 다시 시도해 주세요.";
        }

        AdviceRequest request = new AdviceRequest(model, List.of(
                new AdviceMessage("system", PlanAdviceRules.systemPrompt()),
                new AdviceMessage("user", "분석 입력(JSON): " + safeContext)
        ), 0.1, 900);

        try {
            AdviceResponse response = client.post().uri(trailingSlash ? "/chat/completions/" : "/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON).body(request).retrieve().body(AdviceResponse.class);
            if (response == null || response.choices() == null || response.choices().isEmpty()
                    || response.choices().getFirst().message() == null
                    || response.choices().getFirst().message().content() == null) {
                return "AI가 비교 결과를 만들지 못했어요. 잠시 뒤 다시 시도해 주세요.";
            }
            String answer = response.choices().getFirst().message().content().strip();
            return answer.length() > 1500 ? answer.substring(0, 1500) : answer;
        } catch (RestClientException exception) {
            if (exception instanceof RestClientResponseException httpError) {
                log.warn("요금제 AI 분석 실패 (HTTP {})", httpError.getStatusCode().value());
            } else {
                log.warn("요금제 AI 분석 연결 실패");
            }
            return "AI 분석에 연결하지 못했어요. 이용 정보는 저장돼 있으니 잠시 뒤 다시 시도해 주세요.";
        }
    }

    private record AdviceRequest(String model, List<AdviceMessage> messages, double temperature,
                                 @JsonProperty("max_tokens") int maxTokens) { }
    private record AdviceMessage(String role, String content) { }
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record AdviceResponse(List<AdviceChoice> choices) { }
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record AdviceChoice(AdviceMessage message) { }
}
