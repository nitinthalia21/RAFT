package com.smbc.raft.core.data;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;

public class CSVReader {

    public ArrayList<HashMap> csvToHashMap(String csvLocation) {
        ArrayList<HashMap> csvContents = new ArrayList<>();
        String line;

        try (BufferedReader br = new BufferedReader(new FileReader(csvLocation))) {
            // Read the first line (header)
            String headerLine = br.readLine();
            if (headerLine != null) {
                String[] headers = headerLine.split(",");

                // Read the rest of the lines
                while ((line = br.readLine()) != null) {
                    String[] values = line.split(",");
                    if (values.length == headers.length) {
                        HashMap<String, String> csvRow = new HashMap<>();
                        for (int i = 0; i < headers.length; i++) {
                            csvRow.put(headers[i], values[i]);
                        }
                        csvContents.add(csvRow);
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return csvContents;
    }
}
