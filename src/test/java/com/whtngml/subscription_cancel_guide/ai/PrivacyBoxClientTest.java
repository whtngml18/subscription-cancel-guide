package com.whtngml.subscription_cancel_guide.ai;

import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import com.whtngml.subscription_cancel_guide.mask.MaskBox;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PrivacyBoxClientTest {

    private static final String URL = "https://ai.test/v1beta/openai/chat/completions";
    private static final byte[] IMAGE = {1, 2, 3};

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private RestClient.Builder builder;
    private MockRestServiceServer server;
    private PrivacyBoxClient client;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder()
                .baseUrl("https://ai.test/v1beta/openai")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer test-key");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new PrivacyBoxClient(builder.build(), jsonMapper, "test-key", "test-model", false);
    }

    private String chatResponse(String content) {
        return jsonMapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of("index", 0, "message", Map.of("role", "assistant", "content", content)))));
    }

    private void answer(String content) {
        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess(chatResponse(content), MediaType.APPLICATION_JSON));
    }

    @Test
    void findBoxesConvertsBox2d() {
        server.expect(once(), requestTo(URL))
                .andExpect(jsonPath("$.messages[1].content[0].image_url.url", startsWith("data:image/jpeg;base64,")))
                .andRespond(withSuccess(chatResponse(
                        "{\"boxes\":[{\"kind\":\"EMAIL\",\"box_2d\":[100,200,150,600]}]}"), MediaType.APPLICATION_JSON));
        List<MaskBox> boxes = client.findBoxes(IMAGE, 500, 1000);
        assertThat(boxes).containsExactly(new MaskBox(100, 100, 200, 50, MaskKind.EMAIL, MaskSource.AI, false));
        server.verify();
    }

    @Test
    void findBoxesEmptyIsSuccess() {
        answer("{\"boxes\":[]}");
        assertThat(client.findBoxes(IMAGE, 500, 1000)).isEmpty();
    }

    @Test
    void rejectsReversedOrOutOfRangeBox() {
        answer("{\"boxes\":[{\"kind\":\"NAME\",\"box_2d\":[150,200,100,600]}]}");
        answer("{\"boxes\":[{\"kind\":\"NAME\",\"box_2d\":[0,0,1001,10]}]}");
        assertThatThrownBy(() -> client.findBoxes(IMAGE, 500, 1000)).isInstanceOf(PrivacyBoxException.class);
        server.verify();
    }

    // 실제 Gemini가 가끔 좌표를 한 겹 더 감싸 답한다 (운영 실패, 이슈 #104)
    @Test
    void acceptsBox2dWrappedOnce() {
        answer("{\"boxes\":[{\"kind\":\"EMAIL\",\"box_2d\":[[100,200,150,600]]}]}");
        assertThat(client.findBoxes(IMAGE, 500, 1000))
                .containsExactly(new MaskBox(100, 100, 200, 50, MaskKind.EMAIL, MaskSource.AI, false));
        server.verify();
    }

    // 감싼 배열 안에 좌표가 둘 이상이거나 숫자가 4개가 아니면 지금처럼 거절한다
    @Test
    void rejectsAmbiguousWrappedBox2d() {
        answer("{\"boxes\":[{\"kind\":\"EMAIL\",\"box_2d\":[[100,200,150,600],[1,2,3,4]]}]}");
        answer("{\"boxes\":[{\"kind\":\"EMAIL\",\"box_2d\":[[100,200,150]]}]}");
        assertThatThrownBy(() -> client.findBoxes(IMAGE, 500, 1000)).isInstanceOf(PrivacyBoxException.class);
        server.verify();
    }

    @Test
    void retriesOnceThenSucceeds() {
        answer("모르겠어요");
        answer("{\"boxes\":[{\"kind\":\"PHONE\",\"box_2d\":[10,10,20,20]}]}");
        assertThat(client.findBoxes(IMAGE, 1000, 1000)).hasSize(1);
        server.verify();
    }

    @Test
    void serverErrorThrows() {
        server.expect(once(), requestTo(URL)).andRespond(withServerError());
        assertThatThrownBy(() -> client.findBoxes(IMAGE, 500, 1000)).isInstanceOf(PrivacyBoxException.class);
    }

    @Test
    void unknownKindBecomesOther() {
        answer("{\"boxes\":[{\"kind\":\"nickname\",\"box_2d\":[10,10,20,20]}]}");
        assertThat(client.findBoxes(IMAGE, 1000, 1000).getFirst().kind()).isEqualTo(MaskKind.OTHER);
    }

    @Test
    void isPersonalOnlyFalseWhenSaysFalse() {
        answer("{\"personal\":false}");
        answer("{\"personal\":true}");
        answer("글");
        server.expect(once(), requestTo(URL)).andRespond(withServerError());
        assertThat(client.isPersonal(IMAGE)).isFalse();
        assertThat(client.isPersonal(IMAGE)).isTrue();
        assertThat(client.isPersonal(IMAGE)).isTrue();
        assertThat(client.isPersonal(IMAGE)).isTrue();
        server.verify();

        PrivacyBoxClient noKey = new PrivacyBoxClient(builder.build(), jsonMapper, "", "test-model", false);
        assertThat(noKey.isAvailable()).isFalse();
        assertThat(noKey.isPersonal(IMAGE)).isTrue();
        assertThatThrownBy(() -> noKey.findBoxes(IMAGE, 10, 10)).isInstanceOf(PrivacyBoxException.class);
    }
}
