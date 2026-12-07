package dev.dhb.lag;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class LagConfigTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void defaultsKeepTaczAndHistoryAmountUsesShooterPing() throws Exception {
        Path file = temp.getRoot().toPath().resolve("lag.json");
        LagSettings settings = LagConfig.read(file);
        assertTrue(Files.isRegularFile(file));
        assertFalse(settings.getNative());
        assertFalse(settings.getPredictOneTick());
        int[] pings = {-1, 0, 49, 50, 150, 299, 300, Integer.MAX_VALUE};
        int[] counts = {0, 0, 0, 1, 3, 5, 6, 6};
        for (int i = 0; i < counts.length; i++) assertEquals(counts[i], settings.historyFor(pings[i]));
    }

    @Test public void customThresholdAndZeroHistoryDoNotDisablePrediction() throws Exception {
        Path file = temp.newFile().toPath();
        Files.writeString(file, "{\"mode\":\"native\",\"maxHistoryTicks\":0,\"fullCompensationPingMs\":100,\"predictOneTick\":true}");
        LagSettings settings = LagConfig.read(file);
        assertTrue(settings.getNative());
        assertTrue(settings.getPredictOneTick());
        assertEquals(0, settings.historyFor(200));
        Files.writeString(file, "{\"maxHistoryTicks\":8,\"fullCompensationPingMs\":100}");
        assertEquals(4, LagConfig.read(file).historyFor(50));
    }

    @Test public void invalidSettingsAreNotSilentlyCoercedOrOverwritten() throws Exception {
        Path file = temp.newFile().toPath();
        for (String invalid : new String[]{"{\"mode\":\"other\"}", "{\"predictOneTick\":\"yes\"}",
                "{\"maxHistoryTicks\":1.25}", "{\"maxHistoryTicks\":-1}", "{\"fullCompensationPingMs\":0}"}) {
            Files.writeString(file, invalid);
            assertThrows(IllegalArgumentException.class, () -> LagConfig.read(file));
            assertEquals(invalid, Files.readString(file));
        }
    }
}
