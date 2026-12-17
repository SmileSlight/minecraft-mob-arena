package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public final class CameraSettingsTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private Path config() {
        return folder.getRoot().toPath().resolve("mobarena-camera.json");
    }

    private JsonObject saved() throws IOException {
        return JsonParser.parseString(Files.readString(config())).getAsJsonObject();
    }

    @Test public void newProfileStartsAtTheWheelLimit() throws IOException {
        CameraSettings.load(config());
        assertEquals(24, CameraSettings.distance, 0);
        assertEquals(CameraSettings.MAX_DISTANCE, saved().get("distance").getAsFloat(), 0);
        assertEquals(3, saved().get("view_version").getAsInt());
        assertEquals(56, CameraSettings.pitch, 0);
        assertEquals(42, CameraSettings.fov, 0);
    }

    @Test public void migrateOldDefaultsOnlyOnce() throws IOException {
        Files.writeString(config(), """
                {"view_version":2,"distance":11,"pitch":45,"moba_fov":44,"edge_pan_speed":18,"other":true}
                """);
        CameraSettings.load(config());
        var json = saved();
        assertEquals(24, json.get("distance").getAsFloat(), 0);
        assertEquals(45, CameraSettings.pitch, 0);
        assertEquals(44, CameraSettings.fov, 0);
        assertEquals(18, CameraSettings.panSpeed, 0);
        assertTrue(json.get("other").getAsBoolean());
        json.addProperty("distance", 11);
        Files.writeString(config(), json.toString());
        CameraSettings.load(config());
        assertEquals(11, CameraSettings.distance, 0);
    }

    @Test public void upgradeLegacyPitchWithoutResettingCustomZoom() throws IOException {
        Files.writeString(config(), """
                {"pitch":45,"distance":16.5}
                """);
        CameraSettings.load(config());
        assertEquals(56, CameraSettings.pitch, 0);
        assertEquals(16.5, saved().get("distance").getAsFloat(), 0);
    }

    @Test public void missingOrInvalidZoomDefaultsToFarAndNumericInputIsBounded() throws IOException {
        for (String setting : new String[]{"{}", "{\"distance\":null}", "{\"distance\":\"bad\"}", "{\"distance\":90}"}) {
            Files.writeString(config(), setting);
            CameraSettings.load(config());
            assertEquals(CameraSettings.MAX_DISTANCE, CameraSettings.distance, 0);
        }
        Files.writeString(config(), "{\"distance\":1}");
        CameraSettings.load(config());
        assertEquals(CameraSettings.MIN_DISTANCE, CameraSettings.distance, 0);
    }
}
