package org.firstinspires.ftc.teamcode.Bambusa.Helpers;
import com.qualcomm.robotcore.hardware.Gamepad;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.teamcode.Bambusa.Subsystems.Controls;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RecordedControls extends Controls {

    public enum Mode {
        RECORD,
        REPLAY
    }

    private static class InputField {
        final Field field;
        final int gamepadIndex;
        final String headerName;
        final boolean isBoolean;

        InputField(Field field, int gamepadIndex) {
            this.field = field;
            this.gamepadIndex = gamepadIndex;
            this.headerName = "g" + gamepadIndex + "." + field.getName();
            this.isBoolean = (field.getType() == boolean.class);
        }
    }

    private final Mode mode;
    private final List<InputField> inputFields = new ArrayList<>();
    private final String[] headers;
    private final List<double[]> frames = new ArrayList<>();
    private final ElapsedTime timer = new ElapsedTime();

    private int replayIndex = 0;
    private int[] replayColumnMap;
    private DataLogger.Session activeSession = null;

    // Record mode constructor
    public RecordedControls(Gamepad g1, Gamepad g2) {
        super(g1, g2);
        this.mode = Mode.RECORD;
        this.headers = initInputFields();
    }

    // Replay mode constructor
    public RecordedControls(String fileName) {
        super(new Gamepad(), new Gamepad());
        this.mode = Mode.REPLAY;
        this.headers = initInputFields();
        load(fileName);
    }

    private String[] initInputFields() {
        List<Field> validFields = new ArrayList<>();
        for (Field f : Gamepad.class.getFields()) {
            int mods = f.getModifiers();
            if (Modifier.isStatic(mods) || Modifier.isFinal(mods)) continue;

            Class<?> type = f.getType();
            if (type == float.class || type == double.class || type == boolean.class) {
                validFields.add(f);
            }
        }

        // Sort alphabetically so the column order is identical every run
        Collections.sort(validFields, Comparator.comparing(Field::getName));

        for (Field f : validFields) {
            inputFields.add(new InputField(f, 1));
        }
        for (Field f : validFields) {
            inputFields.add(new InputField(f, 2));
        }

        String[] cols = new String[inputFields.size() + 1];
        cols[0] = "time";
        for (int i = 0; i < inputFields.size(); i++) {
            cols[i + 1] = inputFields.get(i).headerName;
        }
        return cols;
    }

    // Lifecycle
    public void start() {
        timer.reset();
        replayIndex = 0;
        if (mode == Mode.RECORD) {
            frames.clear();
        }
    }

    // Streams directly to disk during the match instead of waiting until save() is called in stop().
    public void startStreaming(String fileName) {
        if (mode != Mode.RECORD) return;
        stopStreaming();
        activeSession = DataLogger.openSession(fileName, headers);
    }

    public void stopStreaming() {
        if (activeSession != null) {
            activeSession.close();
            activeSession = null;
        }
    }

    // Call once at the start of every loop()
    public void update() {
        if (mode == Mode.RECORD) {
            recordFrame();
        } else {
            replayFrame();
        }
    }

    // Recording
    private void recordFrame() {
        double[] row = new double[inputFields.size() + 1];
        row[0] = timer.seconds();

        for (int i = 0; i < inputFields.size(); i++) {
            InputField item = inputFields.get(i);
            Gamepad gp = (item.gamepadIndex == 1) ? g1 : g2;
            try {
                if (item.isBoolean) {
                    row[i + 1] = item.field.getBoolean(gp) ? 1.0 : 0.0;
                } else if (item.field.getType() == float.class) {
                    row[i + 1] = item.field.getFloat(gp);
                } else {
                    row[i + 1] = item.field.getDouble(gp);
                }
            } catch (IllegalAccessException e) {
                row[i + 1] = 0.0;
            }
        }

        if (activeSession != null) {
            activeSession.writeRow(row);
        } else {
            frames.add(row);
        }
    }

    // Saves all recorded frames to CSV (call in OpMode.stop() if not streaming)
    public boolean save(String fileName) {
        if (mode != Mode.RECORD) return false;
        if (activeSession != null) {
            stopStreaming();
            return true;
        }
        return DataLogger.storeRowsCSV(fileName, headers, frames);
    }

    // Replaying
    public void load(String fileName) {
        frames.clear();
        replayIndex = 0;

        String[] fileHeaders = DataLogger.readHeadersCSV(fileName);
        frames.addAll(DataLogger.readRowsCSV(fileName));

        // Build column map by header name
        // falling back to positional mapping if no headers exist.
        replayColumnMap = new int[inputFields.size()];
        Map<String, Integer> headerToIndex = new HashMap<>();
        boolean hasHeaders = fileHeaders.length > 0 && "time".equals(fileHeaders[0]);

        if (hasHeaders) {
            for (int c = 0; c < fileHeaders.length; c++) {
                headerToIndex.put(fileHeaders[c].trim(), c);
            }
            for (int i = 0; i < inputFields.size(); i++) {
                Integer col = headerToIndex.get(inputFields.get(i).headerName);
                replayColumnMap[i] = (col != null) ? col : -1;
            }
        } else {
            for (int i = 0; i < inputFields.size(); i++) {
                replayColumnMap[i] = i + 1;
            }
        }
    }

    private void replayFrame() {
        if (frames.isEmpty()) return;

        double t = timer.seconds();
        while (replayIndex < frames.size() - 1 && frames.get(replayIndex + 1)[0] <= t) {
            replayIndex++;
        }

        double[] row = frames.get(replayIndex);
        for (int i = 0; i < inputFields.size(); i++) {
            int col = replayColumnMap[i];
            if (col < 0 || col >= row.length) continue;

            InputField item = inputFields.get(i);
            Gamepad gp = (item.gamepadIndex == 1) ? g1 : g2;
            double val = row[col];

            try {
                if (item.isBoolean) {
                    item.field.setBoolean(gp, val > 0.5);
                } else if (item.field.getType() == float.class) {
                    item.field.setFloat(gp, (float) val);
                } else {
                    item.field.setDouble(gp, val);
                }
            } catch (IllegalAccessException ignored) {
            }
        }
    }

    public boolean isReplayFinished() {
        if (mode != Mode.REPLAY || frames.isEmpty()) return true;
        return replayIndex >= frames.size() - 1
                && timer.seconds() >= frames.get(frames.size() - 1)[0];
    }

    public int getFrameCount() {
        return frames.size();
    }
}