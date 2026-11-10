package org.tiny.mq.broker;

import java.io.IOException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.fail;

public class BrokerDataLockTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();
    @Test public void excludesOtherOwnersAndCanBeReacquired() throws Exception {
        try (BrokerDataLock first = BrokerDataLock.acquire(directory.getRoot().toPath())) {
            try {
                BrokerDataLock.acquire(directory.getRoot().toPath()).close();
                fail("second lock must fail");
            } catch (IOException expected) { }
        }
        try (BrokerDataLock ignored = BrokerDataLock.acquire(directory.getRoot().toPath())) { }
    }
}
