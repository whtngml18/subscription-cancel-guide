package com.whtngml.subscription_cancel_guide.ai;

import com.whtngml.subscription_cancel_guide.ai.OpenAiCompatibleStepParser.ChatRequest;
import com.whtngml.subscription_cancel_guide.ai.OpenAiCompatibleStepParser.ChatResponse;
import com.whtngml.subscription_cancel_guide.ai.OpenAiCompatibleStepParser.ImagePart;
import com.whtngml.subscription_cancel_guide.ai.OpenAiCompatibleStepParser.ImageUrl;
import com.whtngml.subscription_cancel_guide.ai.OpenAiCompatibleStepParser.RequestMessage;
import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import com.whtngml.subscription_cancel_guide.mask.MaskBox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * 제보 캡처에서 개인정보가 있는 곳을 AI(기본 Gemini)에게 묻는다.
 * 좌표는 Gemini가 익숙한 box_2d [위, 왼쪽, 아래, 오른쪽] 0~1000 비율로 받아 픽셀로 바꾼다.
 * 답의 내용(좌표·종류)에는 개인정보 위치가 담기므로 로그에 남기지 않는다.
 */
@Slf4j
@Component
public class PrivacyBoxClient {

    private static final int MAX_ATTEMPTS = 2;
    private static final int MAX_TOKENS = 4000;

    static final String FIND_PROMPT = """
            너는 앱 화면 캡처에서 개인정보가 보이는 곳을 찾는다. 찾은 곳은 회색 네모로 가린다.
            찾을 것(kind):
            - NAME: 사람 이름, 닉네임, 아이디, 프로필 이름
            - EMAIL: 이메일 주소
            - PHONE: 전화번호
            - ADDRESS: 주소
            - BIRTH: 생년월일
            - CARD: 카드 번호, 계좌 번호 (끝 4자리만 보여도 포함)
            - PHOTO: 프로필 사진, 사람 얼굴
            - OTHER: 그 밖에 특정 사람을 알아볼 수 있는 정보
            가리지 말 것: 메뉴·버튼 이름, 서비스 이름, 요금제 이름, 가격, 날짜, 앱이 보여 주는 안내 문구.
            확실하지 않으면 가린다. 개인정보가 없으면 boxes를 빈 배열로 둔다.
            JSON 하나만 답한다. 설명을 붙이지 않는다.
            형식: {"boxes":[{"kind":"EMAIL","box_2d":[ymin,xmin,ymax,xmax]}]}
            box_2d는 그림 전체를 0~1000으로 본 비율 좌표(정수)다.
            """;

    static final String CHECK_PROMPT = """
            이 그림은 앱 화면 캡처의 한 부분이다. 여기에 개인정보(사람 이름, 닉네임, 아이디, 이메일, 전화번호,
            주소, 생년월일, 카드·계좌 번호, 프로필 사진, 얼굴)가 조금이라도 보이는지 판단한다.
            메뉴·버튼 이름, 서비스 이름, 요금제 이름, 가격, 날짜는 개인정보가 아니다.
            확실하지 않으면 개인정보가 있다고 답한다.
            JSON 하나만 답한다: {"personal":true} 또는 {"personal":false}
            """;

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final String apiKey;
    private final String model;
    private final boolean trailingSlash;

    @Autowired
    public PrivacyBoxClient(JsonMapper jsonMapper,
                            @Value("${app.ai.base-url}") String baseUrl,
                            @Value("${app.ai.api-key}") String apiKey,
                            @Value("${app.ai.model}") String model,
                            @Value("${app.ai.trailing-slash:false}") boolean trailingSlash) {
        this(createRestClient(baseUrl, apiKey), jsonMapper, apiKey, model, trailingSlash);
    }

    // 테스트에서 가짜 서버에 연결한 RestClient를 넣을 때 쓴다
    PrivacyBoxClient(RestClient restClient, JsonMapper jsonMapper, String apiKey, String model, boolean trailingSlash) {
        this.restClient = restClient;
        this.jsonMapper = jsonMapper;
        this.apiKey = apiKey;
        this.model = model;
        this.trailingSlash = trailingSlash;
    }

    private static RestClient createRestClient(String baseUrl, String apiKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(60));
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();
    }

    public boolean isAvailable() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** 캡처 한 장의 개인정보 네모(픽셀). 답을 두 번 다 읽지 못하거나 연결에 실패하면 PrivacyBoxException */
    public List<MaskBox> findBoxes(byte[] jpeg, int width, int height) {
        if (!isAvailable()) throw new PrivacyBoxException("AI 키가 없어요.");
        ChatRequest request = request(FIND_PROMPT, jpeg);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            String content = call(request);
            try {
                return readBoxes(content, width, height);
            } catch (PrivacyBoxException e) {
                // 이유는 정해진 종류(형식·범위·순서 등)만 남긴다. 좌표나 답 내용은 개인정보 위치라 남기지 않는다
                log.warn("개인정보 위치 응답 형식 오류 ({}번째): {}", attempt, e.getMessage());
            }
        }
        throw new PrivacyBoxException("AI 답을 읽지 못했어요.");
    }

    /** 잘라낸 그림에 개인정보가 있는지. "없다"고 분명히 답할 때만 false, 그 밖의 모든 경우는 true */
    public boolean isPersonal(byte[] cropJpeg) {
        if (!isAvailable()) return true;
        try {
            JsonNode root = jsonMapper.readTree(OpenAiCompatibleStepParser.stripCodeFence(call(request(CHECK_PROMPT, cropJpeg))));
            JsonNode personal = root.get("personal");
            return personal == null || !personal.isBoolean() || personal.booleanValue();
        } catch (PrivacyBoxException | JacksonException e) {
            log.warn("개인정보 확인 응답을 읽지 못해 가린 채로 둬요.");
            return true;
        }
    }

    private ChatRequest request(String prompt, byte[] jpeg) {
        String url = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg);
        return new ChatRequest(model, List.of(
                new RequestMessage("system", prompt),
                new RequestMessage("user", List.of(new ImagePart("image_url", new ImageUrl(url))))
        ), 0.0, MAX_TOKENS);
    }

    private String call(ChatRequest request) {
        ChatResponse response;
        try {
            response = restClient.post()
                    .uri(trailingSlash ? "/chat/completions/" : "/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ChatResponse.class);
        } catch (RestClientException e) {
            if (e instanceof RestClientResponseException error) {
                log.warn("개인정보 확인 AI 호출 실패 (HTTP {})", error.getStatusCode().value());
            } else {
                log.warn("개인정보 확인 AI 연결 또는 응답 읽기 실패");
            }
            throw new PrivacyBoxException("AI 서버에 연결하지 못했어요.", e);
        }
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().getFirst().message() == null
                || response.choices().getFirst().message().content() == null) {
            throw new PrivacyBoxException("AI 서버가 빈 응답을 보냈어요.");
        }
        return response.choices().getFirst().message().content();
    }

    // 좌표 하나라도 틀리면 답 전체를 버린다 (일부만 버리면 그 자리의 개인정보가 드러날 수 있다)
    private List<MaskBox> readBoxes(String content, int width, int height) {
        JsonNode boxes;
        try {
            boxes = jsonMapper.readTree(OpenAiCompatibleStepParser.stripCodeFence(content)).get("boxes");
        } catch (JacksonException e) {
            throw new PrivacyBoxException("JSON이 아니에요.", e);
        }
        if (boxes == null || !boxes.isArray()) throw new PrivacyBoxException("boxes가 없어요.");
        List<MaskBox> result = new ArrayList<>();
        for (JsonNode box : boxes) {
            JsonNode coords = box.get("box_2d");
            // Gemini가 가끔 [[ymin,xmin,ymax,xmax]]처럼 한 겹 더 감싸 답한다. 안에 좌표가 하나뿐일 때만 풀어서 읽는다
            if (coords != null && coords.isArray() && coords.size() == 1 && coords.get(0).isArray()) {
                coords = coords.get(0);
            }
            if (coords == null || !coords.isArray() || coords.size() != 4) throw new PrivacyBoxException("좌표 형식 오류");
            int[] values = new int[4];
            for (int i = 0; i < 4; i++) {
                JsonNode value = coords.get(i);
                if (!value.isNumber() || value.doubleValue() < 0 || value.doubleValue() > 1000) {
                    throw new PrivacyBoxException("좌표 범위 오류");
                }
                values[i] = (int) Math.round(value.doubleValue());
            }
            int ymin = values[0], xmin = values[1], ymax = values[2], xmax = values[3];
            if (ymin >= ymax || xmin >= xmax) throw new PrivacyBoxException("좌표 순서 오류");
            int x = (int) Math.floor(xmin * (double) width / 1000);
            int y = (int) Math.floor(ymin * (double) height / 1000);
            int right = (int) Math.ceil(xmax * (double) width / 1000);
            int bottom = (int) Math.ceil(ymax * (double) height / 1000);
            JsonNode kind = box.get("kind");
            result.add(new MaskBox(x, y, Math.max(1, right - x), Math.max(1, bottom - y),
                    MaskKind.fromAi(kind == null || !kind.isString() ? null : kind.stringValue()), MaskSource.AI, false));
        }
        return List.copyOf(result);
    }
}
