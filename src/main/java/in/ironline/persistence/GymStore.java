package in.ironline.persistence;

import in.ironline.model.GymData;
import java.io.IOException;
import java.util.Map;

public interface GymStore {
    GymData load() throws IOException;
    void save(GymData data) throws IOException;
    default Map<String, Integer> receiptHighWaterMarks() throws IOException { return Map.of(); }
}
