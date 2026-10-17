package com.smbc.raft.core.pdf;

import com.smbc.raft.steps.Hooks;
import de.redsix.pdfcompare.PdfComparator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Utility class for comparing PDF files using the PdfComparator library.
 * <p>
 * This class supports optional use of an ignore file to exclude specific areas from comparison.
 * It also integrates with test reporting by attaching the expected, actual, and comparison result PDFs
 * to the current test scenario using the {@link Hooks} class.
 */
public class PDFCompare {
    private String ignoreFile = null;

    public void setIgnoreFile(String ignoreFile) { this.ignoreFile = ignoreFile; }

    /**
     * Compares two PDF files and generates a result PDF highlighting the differences.
     * <p>
     * If the PDFs are not equal, the expected, actual, and result PDFs are attached to the test scenario.
     * If they are equal, only the actual PDF is attached.
     */
    public boolean comparePdfFiles(String expectedpdf, String actualpdf, String resultpdf) {
        boolean isEquals;
        try {
            if (this.ignoreFile != null) {

                isEquals = new PdfComparator(expectedpdf, actualpdf).withIgnore(this.ignoreFile).compare().writeTo(resultpdf);
            } else {
                isEquals = new PdfComparator(expectedpdf, actualpdf).compare().writeTo(resultpdf);
            }

            if (!isEquals) {
                Hooks.getScenario().attach(Files.readAllBytes(Path.of(expectedpdf)), "application/pdf", "Expected PDF");
                Hooks.getScenario().attach(Files.readAllBytes(Path.of(actualpdf)), "application/pdf", "Actual PDF");
                Hooks.getScenario().attach(Files.readAllBytes(Path.of(resultpdf + ".pdf")), "application/pdf", "Comparison Result PDF");
            } else {
                Hooks.getScenario().attach(Files.readAllBytes(Path.of(actualpdf)), "application/pdf", "Actual PDF");
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return isEquals;
    }
}
