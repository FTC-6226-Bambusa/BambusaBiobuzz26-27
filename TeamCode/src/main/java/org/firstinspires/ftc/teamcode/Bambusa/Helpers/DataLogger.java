package org.firstinspires.ftc.teamcode.Bambusa.Helpers;

import android.os.Environment;
import android.util.Log;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DataLogger {
    private static final String TAG = "DataLogger";
    private static final String mainPath = "/FIRST/Data/";

    public static String getFullPath() {
        return Environment.getExternalStorageDirectory().getPath() + mainPath;
    }

    private static File getDataDirectory() {
        File directory = new File(getFullPath());
        if (!directory.exists()) {
            directory.mkdirs();
        }
        return directory;
    }

    private static File getCsvFile(String fileName) {
        if (!fileName.endsWith(".csv")) {
            fileName += ".csv";
        }
        return new File(getDataDirectory(), fileName);
    }

    // WRITING

    // Overwrites file with a single row of numbers (backwards-compatible)
    public static boolean storeNumbersCSV(String fileName, double... numbers) {
        return writeNumbersCSV(fileName, false, numbers);
    }

    // Appends a single row of numbers to an existing file (creates it if missing)
    public static boolean appendNumbersCSV(String fileName, double... numbers) {
        return writeNumbersCSV(fileName, true, numbers);
    }

    private static boolean writeNumbersCSV(String fileName, boolean append, double... numbers) {
        File file = getCsvFile(fileName);
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, append))) {
            writer.write(formatRow(numbers));
            writer.newLine();
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Failed writing to " + file.getName(), e);
            return false;
        }
    }

    // Writes multiple rows at once
    public static boolean storeRowsCSV(String fileName, List<double[]> rows) {
        return storeRowsCSV(fileName, null, rows);
    }

    // Writes optional column headers followed by all rows
    public static boolean storeRowsCSV(String fileName, String[] headers, List<double[]> rows) {
        File file = getCsvFile(fileName);
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, false))) {
            if (headers != null && headers.length > 0) {
                writer.write(String.join(",", headers));
                writer.newLine();
            }
            for (double[] row : rows) {
                writer.write(formatRow(row));
                writer.newLine();
            }
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Failed writing rows to " + file.getName(), e);
            return false;
        }
    }

    private static String formatRow(double[] numbers) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < numbers.length; i++) {
            sb.append(numbers[i]);
            if (i < numbers.length - 1) sb.append(",");
        }
        return sb.toString();
    }

    // STREAMING

    /**
     * Opens a persistent file writer for fast loop-by-loop logging without
     * reopening the file every frame. Always call session.close() in stop().
     */
    public static Session openSession(String fileName, String... headers) {
        return new Session(getCsvFile(fileName), headers);
    }

    public static class Session implements Closeable {
        private BufferedWriter writer;

        private Session(File file, String... headers) {
            try {
                writer = new BufferedWriter(new FileWriter(file, false));
                if (headers != null && headers.length > 0) {
                    writer.write(String.join(",", headers));
                    writer.newLine();
                }
            } catch (IOException e) {
                Log.e(TAG, "Failed to open session for " + file.getName(), e);
                writer = null;
            }
        }

        public void writeRow(double... numbers) {
            if (writer == null) return;
            try {
                writer.write(formatRow(numbers));
                writer.newLine();
            } catch (IOException e) {
                Log.e(TAG, "Failed writing session row", e);
            }
        }

        public void flush() {
            if (writer == null) return;
            try {
                writer.flush();
            } catch (IOException e) {
                Log.e(TAG, "Failed flushing session", e);
            }
        }

        @Override
        public void close() {
            if (writer == null) return;
            try {
                writer.flush();
                writer.close();
            } catch (IOException e) {
                Log.e(TAG, "Failed closing session", e);
            } finally {
                writer = null;
            }
        }
    }

    // READING

    // Reads the raw contents of a specific CSV file (returns null if missing)
    public static String readCSVFile(String fileName) {
        File file = getCsvFile(fileName);
        if (!file.exists()) {
            return null;
        }

        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                content.append(line).append("\n");
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed reading " + file.getName(), e);
        }
        return content.toString();
    }

    /**
     * Reads all numeric rows from a CSV file into a List<double[]>.
     * Automatically skips a non-numeric header row if present.
     */
    public static List<double[]> readRowsCSV(String fileName) {
        List<double[]> rows = new ArrayList<>();
        File file = getCsvFile(fileName);
        if (!file.exists()) {
            return rows;
        }

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                String[] parts = line.split(",");
                try {
                    double[] row = new double[parts.length];
                    for (int i = 0; i < parts.length; i++) {
                        row[i] = Double.parseDouble(parts[i].trim());
                    }
                    rows.add(row);
                } catch (NumberFormatException e) {
                    // Skip header row
                    if (!firstLine) {
                        Log.w(TAG, "Skipping malformed CSV line: " + line);
                    }
                }
                firstLine = false;
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed reading rows from " + file.getName(), e);
        }
        return rows;
    }

    // Reads the first line as column headers (or empty array if missing).
    public static String[] readHeadersCSV(String fileName) {
        File file = getCsvFile(fileName);
        if (!file.exists()) return new String[0];

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line = reader.readLine();
            if (line != null && !line.trim().isEmpty()) {
                return line.trim().split(",");
            }
        } catch (IOException e) {
            Log.e(TAG, "Failed reading headers from " + file.getName(), e);
        }
        return new String[0];
    }

    // FILE MANAGEMENT

    public static boolean fileExists(String fileName) {
        return getCsvFile(fileName).exists();
    }

    public static boolean deleteFile(String fileName) {
        File file = getCsvFile(fileName);
        return file.exists() && file.delete();
    }

    // Returns sorted names of all files in the data directory.
    public static String[] getFileNames() {
        File directory = new File(getFullPath());
        if (!directory.exists() || !directory.isDirectory()) {
            return new String[0];
        }
        String[] files = directory.list();
        if (files == null) {
            return new String[0];
        }
        Arrays.sort(files);
        return files;
    }
}