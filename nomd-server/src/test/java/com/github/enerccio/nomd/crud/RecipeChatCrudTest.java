package com.github.enerccio.nomd.crud;

import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import com.github.enerccio.nomd.domain.model.impl.RecipeChat;
import com.github.enerccio.nomd.domain.service.RecipeChatService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeChatCrudTest extends ExtendableCrudContract<RecipeChat> {

    @Autowired
    private RecipeChatService service;

    @Override
    protected OwnedService<RecipeChat, ?> service() {
        return service;
    }

    @Override
    protected RecipeChat newEntity() {
        RecipeChat chat = new RecipeChat();
        chat.setRecipeKey("0b0e6c3c-5d5d-4d2b-9a55-000000000001");
        chat.setMessages(List.of(new RecipeChat.Message("user", "Add 200 g of rice", 1, "2026-12-05T10:00:00Z"),
                new RecipeChat.Message("assistant", "Added the rice.", 0, "2026-12-05T10:00:05Z")));
        return chat;
    }

    @Override
    protected void assertCreated(RecipeChat loaded) {
        assertThat(loaded.getRecipeKey()).isEqualTo("0b0e6c3c-5d5d-4d2b-9a55-000000000001");
        assertThat(loaded.getMessages()).extracting(RecipeChat.Message::text)
                .containsExactly("Add 200 g of rice", "Added the rice.");
        assertThat(loaded.getMessages().getFirst().photos()).isEqualTo(1);
    }

    @Override
    protected void modify(RecipeChat entity) {
        entity.setMessages(List.of(new RecipeChat.Message("user", "Start again", 0, "2026-12-05T11:00:00Z")));
    }

    @Override
    protected void assertModified(RecipeChat loaded) {
        assertThat(loaded.getMessages()).extracting(RecipeChat.Message::text).containsExactly("Start again");
    }
}
