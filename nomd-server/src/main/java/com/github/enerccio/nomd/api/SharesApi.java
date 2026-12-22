package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.ShareKind;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodShareService;
import com.github.enerccio.nomd.domain.transfer.SharedFoods;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Foods, recipes and meals offered to other users of the server: offering, looking, accepting, declining. */
public class SharesApi implements NomdApi.Area {

    @Autowired
    private ApiViews views;

    @Autowired
    private FoodShareService shareService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private SettingService settingService;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Sharing")
                .get("/shares", "The offers waiting for the user's answer, what the user offered, and the people they shared"
                        + " with before", this::list)
                .post("/shares", "Offers a food or recipe of the user's, or diary entries as a meal, to another user; a food"
                        + " offered to them before is offered again as it is now", this::offer)
                .get("/shares/{share}", "What accepting an offer to the user would do: its foods, which of them the user has",
                        this::look)
                .post("/shares/{share}/accept", "Accepts an offer: a food or recipe as a new one or onto the user's copy"
                        + " (update), a meal into a day of the diary", this::accept)
                .post("/shares/{share}/decline", "Declines an offer", call -> {
                    shareService.decline(received(call));
                    return ApiJson.done();
                })
                .delete("/shares/{share}", "Takes back an offer of the user's, or an answered one off the list; copies made of"
                        + " it stay", call -> {
                    FoodShare share = shareService.findForUser(call.parameter("share"));
                    if (share == null || share.isDeleted()) {
                        throw new ApiException(404, "No offer " + call.parameter("share"));
                    }
                    shareService.withdraw(share);
                    return ApiJson.done();
                })
                .list();
    }

    private FoodShare received(ApiCall call) throws Exception {
        FoodShare share = shareService.findReceived(call.parameter("share"));
        if (share == null) {
            throw new ApiException(404, "No offer " + call.parameter("share") + " waits for an answer");
        }
        return share;
    }

    private ApiResponse list(ApiCall call) throws Exception {
        JsonObject json = new JsonObject();
        json.add("received", ApiJson.array(shareService.received(), share -> share(share, true)));
        json.add("sent", ApiJson.array(shareService.sent(), share -> share(share, false)));
        json.add("people", ApiJson.array(shareService.people(), SharesApi::person));
        return ApiJson.ok(json);
    }

    private static JsonObject person(FoodShareService.Person person) {
        JsonObject json = new JsonObject();
        json.addProperty("login", person.login());
        json.addProperty("name", person.name());
        return json;
    }

    private JsonObject share(FoodShare share, boolean received) throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("id", share.getUuid());
        json.addProperty("kind", ApiJson.enumName(share.getKind()));
        json.addProperty("status", ApiJson.enumName(share.getStatus()));
        json.addProperty("name", share.getName());
        json.add("person", person(FoodShareService.Person.of(received ? share.getOwner() : share.getRecipient())));
        ApiJson.put(json, "message", share.getMessage());
        json.addProperty("update", share.isUpdate());
        ApiJson.put(json, "sent", instant(share.getSentAt()));
        ApiJson.put(json, "answered", instant(share.getAnsweredAt()));
        if (!received) {
            ApiJson.put(json, "food", share.getSourceUuid());
            json.addProperty("changed", shareService.isChanged(share));
        }
        return json;
    }

    private static String instant(Long millis) {
        return millis == null ? null : Instant.ofEpochMilli(millis).toString();
    }

    private ApiResponse offer(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        String to = ApiJson.requiredString(body, "to");
        String message = ApiJson.string(body, "message");
        String food = ApiJson.string(body, "food");
        List<DiaryEntry> entries = new ArrayList<>();
        for (String id : ApiJson.strings(body, "entries")) {
            DiaryEntry entry = diaryService.findForUser(id);
            if (entry == null || entry.isDeleted()) {
                throw new ApiException(404, "No entry " + id);
            }
            entries.add(entry);
        }
        if ((food == null) == entries.isEmpty()) {
            throw new IllegalArgumentException("Either food or entries is needed");
        }
        try {
            return ApiJson.ok(share(food != null ? shareService.offer(views.ownFood(food), to, message)
                    : shareService.offerMeal(entries, ApiJson.string(body, "name"), to, message), false));
        } catch (FoodShareService.NoSuchUserException e) {
            throw new ApiException(404, e.getMessage());
        }
    }

    private ApiResponse look(ApiCall call) throws Exception {
        FoodShare share = received(call);
        FoodShareService.Look look = shareService.look(share);
        JsonObject json = new JsonObject();
        json.add("share", share(share, true));
        SharedFoods.Item item = look.item();
        json.addProperty("perUnit", item != null && item.perUnit());
        if (item != null) {
            ApiJson.put(json, "brand", item.brand());
            ApiJson.put(json, "unitName", item.unitName());
            ApiJson.put(json, "notes", item.notes());
            ApiJson.put(json, "finalWeight", item.cookedWeight());
        }
        json.add("nutrients", ApiJson.nutrients(look.values(), 1));
        JsonArray parts = new JsonArray();
        for (FoodShareService.Part part : look.parts()) {
            JsonObject line = new JsonObject();
            line.addProperty("name", part.mine() != null ? part.mine().displayName(views.language()) : part.item().name());
            line.addProperty("amount", part.line().base());
            line.addProperty("perUnit", part.item().perUnit());
            ApiJson.put(line, "unitName", part.item().unitName());
            line.addProperty("copied", part.mine() == null);
            parts.add(line);
        }
        json.add("parts", parts);
        json.addProperty("copied", look.created());
        if (look.target() != null) {
            json.add("mine", views.foodSummary(look.target()));
        }
        if (look.same() != null) {
            json.add("same", views.foodSummary(look.same()));
        }
        return ApiJson.ok(json);
    }

    private ApiResponse accept(ApiCall call) throws Exception {
        FoodShare share = received(call);
        JsonObject body = ApiJson.body(call);
        JsonObject json = new JsonObject();
        if (share.getKind() == ShareKind.MEAL) {
            LocalDate day = ApiJson.day(ApiJson.requiredString(body, "day"));
            String group = ApiJson.string(body, "mealGroup");
            shareService.acceptMeal(share, day, group == null ? null
                            : MealGroup.resolve(settingService.getOrCreate(UserSetting.class).getMealGroups(), group),
                    Boolean.TRUE.equals(ApiJson.bool(body, "planned")));
            json.addProperty("day", day.toString());
        } else {
            Food food = shareService.accept(share, Boolean.TRUE.equals(ApiJson.bool(body, "update"))).food();
            json.addProperty("food", food.getUuid());
        }
        return ApiJson.ok(json);
    }
}
