package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;

import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;

/**
 * The answers of the calls a client sends with a key, {@code ?turn=<key>}: the turns of the language model, which take a
 * minute or more. A phone app that goes to the background loses its connection while the server still works on the turn;
 * when it comes back it sends the same request with the same key, and gets the answer of the turn (kept for
 * {@link #KEPT}), or waits for it when it is still running, instead of starting the turn again. The key counts only for the
 * same user, path and body; a turn that failed is not kept (its repeat runs again).
 */
final class ApiTurns {

    /** How long an answer is kept for a repeat of its turn. */
    static final Duration KEPT = Duration.ofMinutes(15);

    /** The longest a repeat waits for its turn still running. */
    static final Duration WAIT = Duration.ofMinutes(10);

    /** The longest key taken. */
    static final int MAX_KEY = 100;

    private record Turn(CompletableFuture<ApiResponse> answer, long started) {
    }

    private final Map<String, Turn> turns = new ConcurrentHashMap<>();
    private final LongSupplier clock;

    ApiTurns() {
        this(System::currentTimeMillis);
    }

    ApiTurns(LongSupplier clock) {
        this.clock = clock;
    }

    /** The answer of the call: the handler's, or the one of the same turn kept or running. */
    ApiResponse answer(ApiCall call, Routes.Handler handler) throws Exception {
        String key = call.request().query("turn");
        if (key == null || key.isBlank() || call.user() == null) {
            return handler.handle(call);
        }
        if (key.length() > MAX_KEY) {
            throw new IllegalArgumentException("turn is longer than " + MAX_KEY + " characters");
        }
        forgetOld();
        String id = call.user().getId() + " " + call.request().method() + " " + call.request().path() + " " + key + " "
                + digest(call.request().body());
        CompletableFuture<ApiResponse> mine = new CompletableFuture<>();
        Turn turn = turns.putIfAbsent(id, new Turn(mine, clock.getAsLong()));
        if (turn != null) {
            return await(turn.answer());
        }
        try {
            ApiResponse response = handler.handle(call);
            if (response.status() >= 400) {
                turns.remove(id);
            }
            mine.complete(response);
            return response;
        } catch (Exception | Error e) {
            turns.remove(id);
            mine.completeExceptionally(e);
            throw e;
        }
    }

    private static ApiResponse await(CompletableFuture<ApiResponse> answer) throws Exception {
        try {
            return answer.get(WAIT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new ApiException(409, "The turn is still running; ask again later");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        }
    }

    private void forgetOld() {
        long oldest = clock.getAsLong() - KEPT.toMillis() - WAIT.toMillis();
        turns.values().removeIf(turn -> turn.started() < oldest && turn.answer().isDone());
    }

    private static String digest(byte[] body) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(sha.digest(body == null ? new byte[0] : body));
    }

    /** For tests: how many turns are kept. */
    int size() {
        return turns.size();
    }
}
