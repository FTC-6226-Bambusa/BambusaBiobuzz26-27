package org.firstinspires.ftc.teamcode.Bambusa.Config;

/**
 * Every tunable value used by the Limelight (Pi) communication code:
 * {@code Helpers/LimelightConnection}, {@code Helpers/LimelightRecorder},
 * and the Limelight OpModes. Access as
 * {@code Settings.LIMELIGHT.<GROUP>.<FIELD>}, e.g.
 * {@code Settings.LIMELIGHT.NETWORK.LL1_HOST}.
 *
 * <p>Changing a subnet here is only half the job: the Pi's
 * {@code usb-ethernet.service} / {@code udhcpd.conf} and the hub
 * watchdog's MAC table ({@code docs/limelight-usb-watchdog/}) must
 * match. Ports and endpoint paths are defined by the Pi services
 * (camstream.py on :8080, reporter.py on :8090).
 */
public class LimelightSettings {
    public NetworkSettings NETWORK = new NetworkSettings();
    public EndpointSettings ENDPOINTS = new EndpointSettings();
    public JsonSettings JSON = new JsonSettings();
    public PollingSettings POLLING = new PollingSettings();
    public BrightnessSettings BRIGHTNESS = new BrightnessSettings();
    public RecordingSettings RECORDING = new RecordingSettings();
    public BufferSettings BUFFER = new BufferSettings();
    public ThreadSettings THREADS = new ThreadSettings();

    public static class NetworkSettings {
        // Hosts of the two Pi gadgets over USB Ethernet. The hub side
        // of each /28 is one higher in the last octet
        // (10.12.194.2 / 10.12.195.2).
        public String LL1_HOST = "10.12.194.1";
        public String LL2_HOST = "10.12.195.1";
        public String LL1_LABEL = "LL1";
        public String LL2_LABEL = "LL2";

        // HTTP ports, fixed by the Pi services.
        public int CAMERA_PORT = 8080;
        public int REPORTER_PORT = 8090;

        // Short on purpose: a dead Limelight must fail fast so the
        // OpMode can move on to the other one. Downloads override the
        // read timeout because large files trickle over USB.
        public int CONNECT_TIMEOUT_MS = 1500;
        public int READ_TIMEOUT_MS = 3000;
        public int DOWNLOAD_READ_TIMEOUT_MS = 30_000;

        // The two Limelight /28s. Used to recognize which Android
        // Network (if any) belongs to a Limelight.
        public int FIRST_OCTET = 10;
        public int SECOND_OCTET = 12;
        public int LL1_THIRD_OCTET = 194;
        public int LL2_THIRD_OCTET = 195;
    }

    public static class EndpointSettings {
        // Paths on the Pi's HTTP servers, appended to cameraBase()
        // (camstream) or reporterBase() (reporter).
        public String SNAPSHOT = "/snapshot";
        public String REPORT = "/report";
        public String RECORD_START = "/record/start";
        public String RECORD_STOP = "/record/stop";
        public String RECORD_STATUS = "/record/status";
        public String RECORD_CLEAR = "/record/clear";
        public String RECORDINGS_PREFIX = "/recordings/";
    }

    public static class JsonSettings {
        // Keys in the Pi's flat JSON replies / report bodies.
        public String WHITENESS_PERCENT = "whiteness_percent";
        public String SCALED = "scaled";
        public String SEQUENCE = "sequence";
        public String FILE = "file";
        public String FRAMES = "frames";
        public String BYTES = "bytes";
        public String DELETED = "deleted";
        public String FREED_BYTES = "freed_bytes";
    }

    public static class PollingSettings {
        public long PERCENTAGE_CYCLE_INTERVAL_MS = 200L; // fetch/measure at 5 Hz
        public long REPORT_INTERVAL_MS = 500L;           // post reports at 2 Hz
        public long DIAGNOSTICS_INTERVAL_MS = 1000L;     // network dump refresh
        public long STATUS_POLL_INTERVAL_MS = 1000L;     // recording status poll
        public long TELEMETRY_INTERVAL_MS = 50L;         // OpMode loop pacing
        public long IDLE_LOOP_INTERVAL_MS = 200L;        // ClearRecordings wait loop
        public long MIN_CYCLE_SLEEP_MS = 5L;             // never sleep less than this
    }

    public static class BrightnessSettings {
        public int DECODE_SAMPLE_SIZE = 2;        // 640x360 from 1280x720
        public int SAMPLE_STEP = 1;               // use every decoded pixel
        public int WHITE_MIN_BRIGHTNESS = 200;    // brightest channel >= this
        public int WHITE_MAX_CHANNEL_SPREAD = 30; // max - min channel <= this
        public double SCALED_MULTIPLIER = 4.0;    // scaled = whiteness * this
    }

    public static class RecordingSettings {
        public String SAVE_DIR_NAME = "recordings"; // getExternalFilesDir name
        public String FILE_NAME_PREFIX = "rec-";    // hub-side file naming
        public String FILE_NAME_SUFFIX = ".mjpg";
        public String TIMESTAMP_FORMAT = "yyyyMMdd'T'HHmmss'Z'";
    }

    public static class BufferSettings {
        public int READ_CHUNK_BYTES = 16 * 1024;
        public int DOWNLOAD_CHUNK_BYTES = 64 * 1024;
        public int READ_ALL_INITIAL_CAPACITY_BYTES = 256 * 1024;
    }

    public static class ThreadSettings {
        public long JOIN_TIMEOUT_MS = 2000L;
    }
}
