package in.ironline.persistence;

import in.ironline.model.GymData;
import java.io.IOException;

public interface GymStore {
    GymData load() throws IOException;
    void save(GymData data) throws IOException;
}
