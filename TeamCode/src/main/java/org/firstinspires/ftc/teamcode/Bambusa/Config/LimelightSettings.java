package org.firstinspires.ftc.teamcode.Bambusa.Config;

/**
 * Every tunable value used by the Limelight (Pi) communication code:
 * {@code Helpers/LLConnection}, {@code Helpers/LimelightRecorder},
 * and the Limelight OpModes. Access as
 * {@code Settings.LIMELIGHT.<GROUP>.<FIELD>}, e.g.
 * {@code Settings.LIMELIGHT.NETWORK.LL1_HOST}.
 *
 * <p>Changing a subnet here is only half the job: the Pi's
 * {@code usb-ethernet.service} / {@code udhcpd.conf} and the hub
 * watchdog's MAC table ({@code docs/limelight-usb-watchdog/}) must
 * match. The Pi serves a single HTTP/1.1 keep-alive server on
 * {@code CAMERA_PORT} (8080); there is no separate reporter port.
 */
public class LimelightSettings {
    public NetworkSettings NETWORK = new NetworkSettings();
    public EndpointSettings ENDPOINTS = new EndpointSettings();
    public JsonSettings JSON = new JsonSettings();
    public PipelineSettings PIPELINE = new PipelineSettings();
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

        // Single HTTP port, fixed by the Pi server. The camera and
        // the recorder/brightness pipelines are all served here.
        public int CAMERA_PORT = 8080;

        // Short on purpose: a dead Limelight must fail fast so the
        // OpMode can move on to the other one. Downloads override the
        // read timeout because large files trickle over USB.
        public int CONNECT_TIMEOUT_MS = 1500;
        public int READ_TIMEOUT_MS = 3000;
        public int DOWNLOAD_READ_TIMEOUT_MS = 30_000;

        // Minimum interval between USB Network re-scans while no
        // Limelight Network is cached (LLConnection throttling).
        // invalidate() always forces an immediate re-scan.
        public long DISCOVERY_THROTTLE_MS = 2000L;

        // The two Limelight /28s. Used to recognize which Android
        // Network (if any) belongs to a Limelight.
        public int FIRST_OCTET = 10;
        public int SECOND_OCTET = 12;
        public int LL1_THIRD_OCTET = 194;
        public int LL2_THIRD_OCTET = 195;
    }

    public static class EndpointSettings {
        // Paths on the Pi's single HTTP server (port 8080), appended
        // to the base URL {@code http://<host>:8080}.
        public String PING = "/ping";
        public String CAMERA_ENABLE = "/camera/enable";
        public String LED_IDENTIFY = "/led/identify";
        public String PIPELINES = "/pipelines";
        public String PIPELINE_SELECT = "/pipeline/select";
        public String PIPELINE_UPDATE = "/pipeline/update";
        public String FILES_PREFIX = "/files/";
    }

    public static class JsonSettings {
        // Keys in the Pi's flat JSON replies.
        public String OK = "ok";
        public String ENABLED = "enabled";
        public String PIPELINE_ID = "pipeline_id";
        public String PIPELINE_NAME = "pipeline_name";
        public String CAMERA_OK = "camera_ok";
        public String ID = "id";
        public String NAME = "name";
        public String ERROR = "error";
        public String PIPELINES = "pipelines";
    }

    public static class PipelineSettings {
        public int BRIGHTNESS_ID = 0;
        public String BRIGHTNESS_NAME = "brightness";
        public int RECORDER_ID = 1;
        public String RECORDER_NAME = "recorder";
    }

    public static class PollingSettings {
        public long PERCENTAGE_CYCLE_INTERVAL_MS = 200L; // fetch/measure at 5 Hz
        public long REPORT_INTERVAL_MS = 500L;           // post reports at 2 Hz
        public long DIAGNOSTICS_INTERVAL_MS = 1000L;     // network dump refresh
        // Recording status poll. The Pis now record autonomously at
        // ~15 fps between "start" and "stop", so the Hub only polls
        // for frame-count Telemetry; 500 ms keeps it snappy at ~0
        // extra Pi cost (one cheap status reply per poll).
        public long STATUS_POLL_INTERVAL_MS = 500L;      // recording status poll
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
