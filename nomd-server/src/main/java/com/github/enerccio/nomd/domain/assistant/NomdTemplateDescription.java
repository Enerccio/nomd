package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.traits.TemplateDescriptionSource;
import com.github.enerccio.nomd.loc.NM_L;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The description of a variable of nomd's prompts, an {@link NM_L} key, shown in the hints of a prompt's field. */
@TemplateDescriptionSource
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface NomdTemplateDescription {

    /** The key of the description. */
    NM_L loc();
}
