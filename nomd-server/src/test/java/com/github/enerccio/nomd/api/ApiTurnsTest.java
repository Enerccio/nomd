package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A turn sent again with its key (the phone lost the connection) gets the answer of the first, not a second turn. */
class ApiTurnsTest {

    private final AtomicInteger runs = new AtomicInteger();

    private static ApiCall call(long user, String turn, String body) {
        User owner = new User();
        owner.setId(user);
        Map<String, String> query = turn == null ? Map.of() : Map.of("turn", turn);
        return new ApiCall(new ApiRequest("POST", "/api/v1/assistant/log", query, "Bearer x",
                body.getBytes(StandardCharsets.UTF_8)), Map.of(), new ApiKeyService.Principal(null, owner, Set.of()));
    }

    private ApiResponse answer(ApiCall call) {
        return ApiResponse.text(200, "answer " + runs.incrementAndGet());
    }

    private static String text(ApiResponse response) {
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    @Test
    void aRepeatGetsTheKeptAnswer() throws Exception {
        ApiTurns turns = new ApiTurns();
        assertThat(text(turns.answer(call(1, "k1", "{}"), this::answer))).isEqualTo("answer 1");
        assertThat(text(turns.answer(call(1, "k1", "{}"), this::answer))).isEqualTo("answer 1");
        assertThat(runs.get()).isEqualTo(1);
        // another key, body or user is another turn, and no key is never kept
        assertThat(text(turns.answer(call(1, "k2", "{}"), this::answer))).isEqualTo("answer 2");
        assertThat(text(turns.answer(call(1, "k1", "{\"a\": 1}"), this::answer))).isEqualTo("answer 3");
        assertThat(text(turns.answer(call(2, "k1", "{}"), this::answer))).isEqualTo("answer 4");
        assertThat(text(turns.answer(call(1, null, "{}"), this::answer))).isEqualTo("answer 5");
        assertThat(text(turns.answer(call(1, null, "{}"), this::answer))).isEqualTo("answer 6");
    }

    @Test
    void aRepeatWaitsForTheTurnStillRunning() throws Exception {
        ApiTurns turns = new ApiTurns();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<ApiResponse> first = CompletableFuture.supplyAsync(() -> {
            try {
                return turns.answer(call(1, "k", "{}"), c -> {
                    started.countDown();
                    release.await(10, TimeUnit.SECONDS);
                    return answer(c);
                });
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<ApiResponse> repeat = CompletableFuture.supplyAsync(() -> {
            try {
                return turns.answer(call(1, "k", "{}"), this::answer);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(200);
        assertThat(repeat).isNotDone();
        release.countDown();
        assertThat(text(repeat.get(10, TimeUnit.SECONDS))).isEqualTo("answer 1");
        assertThat(text(first.get(10, TimeUnit.SECONDS))).isEqualTo("answer 1");
        assertThat(runs.get()).isEqualTo(1);
    }

    @Test
    void aFailedTurnIsNotKept() throws Exception {
        ApiTurns turns = new ApiTurns();
        assertThatThrownBy(() -> turns.answer(call(1, "k", "{}"), c -> {
            throw new IllegalStateException("No model");
        })).hasMessage("No model");
        assertThat(turns.answer(call(1, "k", "{}"), c -> ApiResponse.error(409, "No model")).status()).isEqualTo(409);
        assertThat(text(turns.answer(call(1, "k", "{}"), this::answer))).isEqualTo("answer 1");
        assertThat(turns.size()).isEqualTo(1);
    }

    @Test
    void oldAnswersAreForgotten() throws Exception {
        long[] now = {0};
        ApiTurns turns = new ApiTurns(() -> now[0]);
        turns.answer(call(1, "old", "{}"), this::answer);
        now[0] = ApiTurns.KEPT.plus(ApiTurns.WAIT).toMillis() + 1;
        turns.answer(call(1, "new", "{}"), this::answer);
        assertThat(turns.size()).isEqualTo(1);
        assertThat(text(turns.answer(call(1, "old", "{}"), this::answer))).isEqualTo("answer 3");
    }
}
