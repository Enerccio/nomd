package com.github.enerccio.nomd.domain.assistant;

import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

/** What the model reading the dates of bought packages can do: say which waiting item a package is and its date. */
public interface DateTools {

    @LLMFunction(name = "set_date", description = "Gives the date printed on packages of one item of the list. Packages of "
            + "the same item with different dates: one call for each date, with how many of them have it.")
    void setDate(FunctionContinuation continuation,
                 @LLMParam(description = "The item's number in the list") Integer item,
                 @LLMParam(description = "The date as yyyy-MM-dd; a date with only a month and a year is that month's "
                         + "last day") String date,
                 @LLMParam(description = "use_by for a safety date (Use by, Spotřebujte do, Zu verbrauchen bis, À "
                         + "consommer jusqu'au), best_before for a quality date (Best before, Minimální trvanlivost do, "
                         + "Mindestens haltbar bis, À consommer de préférence avant)") String kind,
                 @LLMParam(description = "How many packages the photos show with this date; left out: all of the item",
                         required = false) Integer packages,
                 @LLMParam(description = "How many days it keeps once opened, when the package says so",
                         required = false) Integer daysOpened);
}
