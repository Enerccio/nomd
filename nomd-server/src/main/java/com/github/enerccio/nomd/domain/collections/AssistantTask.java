package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * What the user asks a language model for: each may have a model of its own (Settings → Language models), else the
 * default one answers. The names are stored in the user's settings: never rename one.
 */
public enum AssistantTask {

    CHAT(NM_L.LABEL_DIARY_CHAT),
    EVALUATION(NM_L.ENUM_ASSISTANT_TASK_EVALUATION),
    REVIEW(NM_L.LABEL_REVIEWS),
    FOOD_LOG(NM_L.ENUM_ASSISTANT_TASK_FOOD_LOG),
    FOOD_LABELS(NM_L.LABEL_FOODS_FROM_PHOTOS),
    FOOD_FINDER(NM_L.ENUM_ASSISTANT_TASK_FOOD_FINDER),
    RECIPE(NM_L.LABEL_RECIPE_ASSISTANT),
    PLANNER(NM_L.LABEL_COOKING_PLANNER),
    SUGGESTIONS(NM_L.ENUM_ASSISTANT_TASK_SUGGESTIONS),
    FRYING(NM_L.LABEL_FRYING_OIL),
    RECEIPTS(NM_L.LABEL_RECEIPTS),
    STORAGE(NM_L.ENUM_ASSISTANT_TASK_STORAGE),
    NUTRIENTS(NM_L.LABEL_ESTIMATE_VALUES),
    COOKWARE(NM_L.LABEL_KITCHENWARE),
    BLOODWORK(NM_L.LABEL_BLOODWORK);

    private final NM_L label;

    AssistantTask(NM_L label) {
        this.label = label;
    }

    public NM_L getLabel() {
        return label;
    }
}
