package com.github.enerccio.nomd.domain.assistant;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.traits.LLMFunction;
import com.github.enerccio.llm.commons.domain.traits.LLMParam;

import java.util.List;

/** The tool of reading a blood test report: the report as the documents give it, for the user to check and save. */
public interface LabTools {

    /** A result as the report prints it. */
    record ResultRequest(
            @JsonPropertyDescription("The code of the marker from the list of markers, or leave it out when none of "
                    + "them is this test") String marker,
            @JsonPropertyDescription("The test's name as the report prints it") String name,
            @JsonPropertyDescription("The value as a number (a decimal comma becomes a point); leave it out when "
                    + "the result is not a plain number") Double value,
            @JsonPropertyDescription("A result that is not a plain number, as printed, e.g. '<0.5' or 'negative'")
            String text,
            @JsonPropertyDescription("The unit as the report prints it") String unit,
            @JsonPropertyDescription("The lower end of the report's reference range") Double low,
            @JsonPropertyDescription("The upper end of the report's reference range") Double high) {
    }

    @LLMFunction(name = "fill_report", description = "Fills the report with what the documents show, replacing what "
            + "was filled before. The user checks it and saves it. Answers with what was filled or what was wrong.")
    void fillReport(FunctionContinuation continuation,
                    @LLMParam(description = "The day the blood was taken (the sample's date, not the print date), "
                            + "YYYY-MM-DD") String day,
                    @LLMParam(description = "The time the blood was taken, HH:MM", required = false) String time,
                    @LLMParam(description = "The lab's name", required = false) String lab,
                    @LLMParam(description = "Every result of the report, in its order") List<ResultRequest> results);
}
