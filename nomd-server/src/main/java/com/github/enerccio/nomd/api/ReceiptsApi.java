package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.nomd.domain.assistant.Documents;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.model.ReceiptLine;
import com.github.enerccio.nomd.domain.model.impl.Receipt;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.service.ReceiptReadingService;
import com.github.enerccio.nomd.domain.service.ReceiptService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Receipts: their photos or PDF read by the language model on the server, the draft the user corrects and confirms on any
 * device, and the texts of the shops that are remembered.
 */
public class ReceiptsApi implements NomdApi.Area {

    private static final int LATEST = 100;

    @Autowired
    private ApiViews views;

    @Autowired
    private ReceiptService receiptService;

    @Autowired
    private ReceiptReadingService readingService;

    @Autowired
    private StockLinkService linkService;

    @Autowired
    private ResourceService resourceService;

    @Override
    public List<ApiRoute> routes() {
        return new Routes("Receipts")
                .getList("/receipts", "The user's receipts, the latest first, without their lines",
                        this::receipts)
                .post("/receipts", "Adds a receipt: the photos of its parts in their order, or a PDF. It is read in the "
                        + "background; the answer comes at once",
                        this::add)
                .getList("/receipts/links", "The foods remembered for the texts of the shops' receipts",
                        this::links)
                .delete("/receipts/links/{link}", "Forgets the food of a shop's text",
                        this::forget)
                .get("/receipts/{receipt}", "A receipt with its lines and what confirming it does",
                        this::receipt)
                .put("/receipts/{receipt}", "Corrects the shop, the day and the rest of a draft (a field left out keeps its "
                        + "value)",
                        this::change)
                .delete("/receipts/{receipt}", "Removes a receipt with its files; the food it added stays",
                        this::remove)
                .post("/receipts/{receipt}/read", "Has the receipt read again; what was corrected on it is lost",
                        this::read)
                .put("/receipts/{receipt}/lines/{line}", "Corrects a line of a draft (a field left out keeps its value)",
                        this::changeLine)
                .post("/receipts/{receipt}/confirm", "Confirms a draft: what was scanned gets its price, the rest waits to be put "
                        + "away; 409 when the receipt was confirmed before, unless again is set",
                        this::confirm)
                .get("/receipts/{receipt}/files/{file}", "A photo of a receipt, or its PDF",
                        this::file)
                .delete("/receipts/{receipt}/files", "Removes the photos or the PDF of a receipt; what was read stays",
                        this::removeFiles)
                .list();
    }

    // --- what the answers say ---

    /** The receipt as lists show it. */
    public JsonObject summary(Receipt receipt) {
        JsonObject json = new JsonObject();
        json.addProperty("id", receipt.getUuid());
        json.addProperty("status", ApiJson.enumName(receipt.getStatus()));
        ApiJson.put(json, "shop", receipt.getShop());
        ApiJson.put(json, "day", receipt.getDay() == null ? null : receipt.getDay().toString());
        ApiJson.put(json, "time", receipt.getTime() == null ? null : receipt.getTime().toString());
        ApiJson.put(json, "total", receipt.getTotal());
        ApiJson.put(json, "discount", receipt.getDiscount());
        ApiJson.put(json, "currency", receipt.getCurrency());
        ApiJson.put(json, "error", receipt.getReadingError());
        return json;
    }

    private JsonObject view(Receipt receipt) throws Exception {
        JsonObject json = summary(receipt);
        ApiJson.put(json, "words", receipt.getWords());
        json.add("files", ApiJson.array(receiptService.files(receipt), ReceiptsApi::file));
        ReceiptService.Plan plan = receiptService.plan(receipt);
        JsonArray lines = new JsonArray();
        for (ReceiptService.Planned planned : plan.lines()) {
            lines.add(line(planned, receipt.isDone()));
        }
        json.add("lines", lines);
        if (!receipt.isDone()) {
            json.add("notPaid", ApiJson.array(plan.notPaid(), ReceiptsApi::scanned));
            ApiJson.put(json, "difference", plan.difference());
            if (plan.repeats() != null) {
                json.add("repeats", repeated(plan.repeats()));
            }
        }
        ApiJson.put(json, "trip", plan.trip() == null ? null : plan.trip().getUuid());
        return json;
    }

    private static JsonObject repeated(Receipt receipt) {
        JsonObject json = new JsonObject();
        json.addProperty("id", receipt.getUuid());
        json.addProperty("name", receipt.getName());
        json.addProperty("confirmed", receipt.isDone());
        return json;
    }

    private static JsonObject file(Resource resource) {
        JsonObject json = new JsonObject();
        json.addProperty("id", resource.getUuid());
        ApiJson.put(json, "name", resource.getOriginalName());
        ApiJson.put(json, "type", resource.getMimeType());
        return json;
    }

    private JsonObject line(ReceiptService.Planned planned, boolean done) throws Exception {
        ReceiptLine line = planned.line();
        JsonObject json = new JsonObject();
        json.addProperty("number", line.number());
        ApiJson.put(json, "text", line.text());
        ApiJson.put(json, "name", planned.food() != null ? planned.food().displayName(views.language()) : line.name());
        json.addProperty("kind", ApiJson.enumName(line.kind()));
        json.addProperty("unit", ApiJson.enumName(line.unit()));
        json.addProperty("amount", ApiJson.round(line.amount()));
        ApiJson.put(json, "size", line.size());
        ApiJson.put(json, "price", line.price());
        ApiJson.put(json, "discount", line.discount());
        if (planned.food() != null) {
            json.add("food", views.foodSummary(planned.food()));
        }
        if (line.match() != null) {
            json.addProperty("match", ApiJson.enumName(line.match()));
        }
        json.addProperty("out", line.out());
        if (!done) {
            json.addProperty("effect", ApiJson.enumName(planned.effect()));
            json.addProperty("adds", ApiJson.round(planned.adds()));
        }
        return json;
    }

    private static JsonObject scanned(ReceiptService.Scanned scanned) {
        JsonObject json = new JsonObject();
        json.addProperty("item", scanned.item());
        ApiJson.put(json, "name", scanned.label());
        json.addProperty("unit", ApiJson.enumName(scanned.unit()));
        json.addProperty("amount", ApiJson.round(scanned.amount()));
        return json;
    }

    // --- the calls ---

    private Receipt find(ApiCall call) throws Exception {
        try {
            return receiptService.receipt(call.parameter("receipt"));
        } catch (IllegalArgumentException e) {
            throw new ApiException(404, e.getMessage());
        }
    }

    private ApiResponse answer(Receipt receipt) throws Exception {
        return ApiJson.ok(view(receipt));
    }

    private ApiResponse receipts(ApiCall call) throws Exception {
        readingService.resume();
        return ApiJson.ok(ApiJson.array(receiptService.latest(LATEST), this::summary));
    }

    private ApiResponse receipt(ApiCall call) throws Exception {
        return answer(find(call));
    }

    private ApiResponse add(ApiCall call) throws Exception {
        JsonObject body = ApiJson.body(call);
        List<ReceiptService.NewFile> files = new ArrayList<>();
        for (JsonObject file : ApiJson.objects(body, "files")) {
            byte[] data = ApiJson.bytes(file, "data");
            if (data == null) {
                throw new IllegalArgumentException("A file has no data");
            }
            String name = ApiJson.string(file, "name");
            boolean pdf = Documents.isPdf(data);
            files.add(new ReceiptService.NewFile(name != null && !name.isBlank() ? name.strip()
                    : "receipt-" + (files.size() + 1) + (pdf ? ".pdf" : ".jpg"), pdf ? data : Photos.receipt(data)));
        }
        return answer(readingService.add(files, ApiJson.string(body, "key")));
    }

    private ApiResponse change(ApiCall call) throws Exception {
        Receipt receipt = find(call);
        JsonObject body = ApiJson.body(call);
        LocalDate day = body.has("day") ? ApiJson.dayOrNull(body, "day") : receipt.getDay();
        LocalTime time = receipt.getTime();
        if (body.has("time")) {
            String text = ApiJson.string(body, "time");
            try {
                time = text == null || text.isBlank() ? null : LocalTime.parse(text.strip());
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("time is HH:mm: " + text);
            }
        }
        return answer(receiptService.change(receipt, new ReceiptService.Head(
                body.has("shop") ? ApiJson.string(body, "shop") : receipt.getShop(), day, time,
                body.has("total") ? ApiJson.number(body, "total") : receipt.getTotal(),
                body.has("discount") ? ApiJson.number(body, "discount") : receipt.getDiscount(),
                body.has("currency") ? ApiJson.string(body, "currency") : receipt.getCurrency())));
    }

    private ApiResponse remove(ApiCall call) throws Exception {
        receiptService.delete(find(call), false);
        return ApiJson.done();
    }

    private ApiResponse read(ApiCall call) throws Exception {
        return answer(readingService.read(find(call)));
    }

    private ApiResponse changeLine(ApiCall call) throws Exception {
        Receipt receipt = find(call);
        JsonObject body = ApiJson.body(call);
        String number = call.parameter("line");
        if (!number.matches("\\d{1,4}")) {
            throw new ApiException(404, "No line " + number);
        }
        String food = ApiJson.string(body, "food");
        return answer(receiptService.changeLine(receipt, Integer.parseInt(number), new ReceiptService.LineChange(
                food == null ? null : views.food(food), ApiJson.string(body, "name"),
                ApiJson.enumOf(StockUnit.class, ApiJson.string(body, "unit")), ApiJson.number(body, "amount"),
                ApiJson.number(body, "size"), ApiJson.number(body, "price"), ApiJson.bool(body, "out"))));
    }

    private ApiResponse confirm(ApiCall call) throws Exception {
        Receipt receipt = find(call);
        try {
            return answer(receiptService.confirm(receipt, Boolean.TRUE.equals(ApiJson.bool(ApiJson.body(call), "again"))));
        } catch (ReceiptService.RepeatedReceiptException e) {
            throw new ApiException(409, e.getMessage());
        }
    }

    private ApiResponse file(ApiCall call) throws Exception {
        String uuid = call.parameter("file");
        Resource resource = receiptService.files(find(call)).stream().filter(one -> one.getUuid().equals(uuid)).findFirst()
                .orElseThrow(() -> new ApiException(404, "No file " + uuid + " of the receipt"));
        String type = resource.getMimeType() == null ? "application/octet-stream" : resource.getMimeType();
        return new ApiResponse(200, type, resourceService.getResourceData(resource),
                Map.of("Cache-Control", "private, max-age=300"));
    }

    private ApiResponse removeFiles(ApiCall call) throws Exception {
        return answer(receiptService.removeFiles(find(call)));
    }

    private ApiResponse links(ApiCall call) throws Exception {
        List<JsonObject> list = new ArrayList<>();
        for (StockLink link : linkService.links()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", link.getUuid());
            ApiJson.put(json, "shop", link.getShopName());
            ApiJson.put(json, "text", link.getPrinted());
            json.add("food", views.foodSummary(link.getFood()));
            ApiJson.put(json, "size", link.getSize());
            list.add(json);
        }
        return ApiJson.ok(ApiJson.array(list, one -> one));
    }

    private ApiResponse forget(ApiCall call) throws Exception {
        try {
            linkService.forget(call.parameter("link"));
        } catch (IllegalArgumentException e) {
            throw new ApiException(404, e.getMessage());
        }
        return ApiJson.done();
    }
}
