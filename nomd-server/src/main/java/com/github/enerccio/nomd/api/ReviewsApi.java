package com.github.enerccio.nomd.api;

import com.github.enerccio.nomd.domain.collections.AssistantTask;
import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.ReviewPeriod;
import com.github.enerccio.nomd.domain.model.impl.Review;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryAssistantService;
import com.github.enerccio.nomd.domain.service.ReviewService;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * The language model's reviews of a week, a month or a range of days: listing them, writing one (the request waits for
 * the model, as the evaluation of a day does) and removing one.
 */
public class ReviewsApi implements NomdApi.Area {

    /** How many reviews the list gives. */
    private static final int LISTED = 100;

    private static final DiaryAssistantService.Progress QUIET = (name, arguments) -> { };

    @Autowired
    private DiaryAssistantService assistantService;

    @Autowired
    private ReviewService reviewService;

    @Autowired
    private SettingService settingService;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Reviews")
                .getList("/reviews", "The user's reviews, the latest period first (at most 100)", call ->
                        ApiJson.ok(ApiJson.array(reviewService.latest(LISTED), ReviewsApi::review)))
                .post("/reviews", "Asks the model to review a week, a month or a range of days; answers with the "
                        + "review kept", this::write)
                .get("/reviews/{review}", "A review", call -> ApiJson.ok(review(find(call))))
                .delete("/reviews/{review}", "Moves a review to the trash", call -> {
                    reviewService.delete(find(call), false);
                    return ApiJson.done();
                })
                .list();
    }

    private Review find(ApiCall call) throws Exception {
        Review review = reviewService.findForUser(call.parameter("review"));
        if (review == null || review.isDeleted()) {
            throw new ApiException(404, "No review " + call.parameter("review"));
        }
        return review;
    }

    static JsonObject review(Review review) {
        JsonObject json = new JsonObject();
        json.addProperty("id", review.getUuid());
        json.addProperty("period", ApiJson.enumName(review.getPeriod()));
        json.addProperty("from", review.getFromDay().toString());
        json.addProperty("to", review.getToDay().toString());
        json.addProperty("text", review.getText() == null ? "" : review.getText());
        ApiJson.put(json, "question", review.getQuestion());
        ApiJson.put(json, "model", review.getModel());
        if (review.getCreation() != null) {
            json.addProperty("created", review.getCreation().toInstant().toString());
        }
        return json;
    }

    /**
     * Writes a review: {@code period} week or month with {@code day} any day of it (today when missing), or days with
     * {@code from} and {@code to}; {@code question} what to look at besides.
     */
    private ApiResponse write(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        ReviewPeriod period = ApiJson.enumOf(ReviewPeriod.class, ApiJson.requiredString(body, "period"));
        LocalDate from;
        LocalDate to;
        if (period == ReviewPeriod.DAYS) {
            from = ApiJson.dayOrNull(body, "from");
            to = ApiJson.dayOrNull(body, "to");
            if (from == null || to == null) {
                throw new IllegalArgumentException("A review of days needs from and to");
            }
        } else {
            LocalDate day = ApiJson.dayOrNull(body, "day");
            if (day == null) {
                day = settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
            }
            from = period.start(day);
            to = period.end(day);
        }
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("The last day " + to + " is before the first " + from);
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(from, to) >= DiaryAssistantService.MAX_REVIEW_DAYS) {
            throw new IllegalArgumentException("A review covers at most " + DiaryAssistantService.MAX_REVIEW_DAYS
                    + " days");
        }
        AI ai = assistantService.model(AssistantTask.REVIEW);
        if (ai == null) {
            throw new ApiException(409, "No language model is set up: an administrator adds one in the web");
        }
        Review review = assistantService.review(ai, period, from, to, ApiJson.string(body, "question"), QUIET,
                () -> false);
        return ApiJson.ok(review(review));
    }
}
