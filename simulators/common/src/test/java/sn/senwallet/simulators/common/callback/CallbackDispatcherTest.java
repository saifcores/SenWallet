package sn.senwallet.simulators.common.callback;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import sn.senwallet.simulators.common.hmac.HmacSigner;

class CallbackDispatcherTest {

    private MockWebServer server;
    private CallbackDispatcher dispatcher;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        for (int i = 0; i < 4; i++) {
            server.enqueue(new MockResponse().setResponseCode(200));
        }
        dispatcher = new CallbackDispatcher(
                RestClient.builder(),
                new HmacSigner("test-secret"),
                server.url("/").toString().replaceAll("/$", ""));
    }

    @AfterEach
    void stop() throws Exception {
        dispatcher.close();
        server.shutdown();
    }

    @Test
    void dispatchOrderedPostsFailureBeforeSuccess() throws Exception {
        dispatcher.dispatchOrdered("/webhooks/mno", "{\"status\":\"failed\"}",
                "{\"status\":\"succeeded\"}", 30L);

        List<String> bodies = new ArrayList<>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (bodies.size() < 2 && System.nanoTime() < deadline) {
            RecordedRequest next = server.takeRequest(50, TimeUnit.MILLISECONDS);
            if (next != null) {
                bodies.add(next.getBody().readUtf8());
            }
        }

        assertThat(bodies).containsExactly(
                "{\"status\":\"failed\"}",
                "{\"status\":\"succeeded\"}");
    }
}
