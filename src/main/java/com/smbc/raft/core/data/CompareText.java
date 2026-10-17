package com.smbc.raft.core.data;

import com.github.difflib.text.DiffRow;
import com.github.difflib.text.DiffRowGenerator;
import com.smbc.raft.steps.Hooks;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.testng.Assert.fail;

public class CompareText {

    public void setAdditionalTextDelimiter(String textDelimiter) {
        this.textDelimiter = textDelimiter;
    }

    private String textDelimiter = "";

    public void setIgnoreLines(String ignoreLines) {
        this.ignoreLines.add(ignoreLines);
    }

    private ArrayList<String> ignoreLines = new ArrayList<>();

    public void CompareText(String expMessage, String actMessage) {
        DiffRowGenerator generator = DiffRowGenerator.create().showInlineDiffs(true).inlineDiffByWord(true).oldTag(f -> "").newTag(f -> "").build();
        List<DiffRow> rows = generator.generateDiffRows(splitText(expMessage), splitText(actMessage));
        boolean mismatch = false;
        List<List<String>> actualOutput = new ArrayList<>();
        actualOutput.add(List.of("Expected", "Actual"));
        for (DiffRow row : rows) {
            String expLine = row.getOldLine();
            String actLine = row.getNewLine();
            if (expLine != actLine) {
                boolean ignoreCurrentLine = false;
                for (String ignoreLine : ignoreLines) {
                    if (expLine.startsWith(ignoreLine)) {
                        Hooks.getScenario().log("Ignoring line for comparison : " + expLine);
                        ignoreCurrentLine = true;
                    }
                }
                if (!ignoreCurrentLine) {
                    mismatch = true;
                }
            }
            actualOutput.add(List.of(expLine, actLine));
        }
        Hooks.getScenario().log("Summary of Differences: (*** indicates the difference in the text) \n"
                + DataTable.create(actualOutput, new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH))));
        if (mismatch) {
            fail("There is a mismatch in expected and actual text.");
        }
    }

    private ArrayList<String> splitText(String originalString) {
        // Create a regex pattern using the two delimiters
        String regex = "[" + Pattern.quote(textDelimiter) + "\n" + "]";
        // Split the string using the regex
        String[] parts = originalString.split(regex);
        // Convert the array to an ArrayList
        return new ArrayList<>(Arrays.asList(parts));
    }
}
