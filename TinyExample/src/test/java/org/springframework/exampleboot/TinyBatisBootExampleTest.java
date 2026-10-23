package org.springframework.exampleboot;

import java.sql.DriverManager;
import java.util.UUID;

import org.junit.Test;

import static org.junit.Assert.*;

public class TinyBatisBootExampleTest {
    @Test
    public void mainCommitsOneUserAndRollsBackTheOther() throws Exception {
        String url = "jdbc:h2:mem:example_" + UUID.randomUUID();
        try (var observer = DriverManager.getConnection(url, "sa", "")) {
            TinyBatisBootExample.main(new String[]{
                "--spring.main.web-application-type=none",
                "--tinybatis.enabled=true",
                "--spring.datasource.url=" + url,
                "--spring.datasource.username=sa",
                "--spring.datasource.password="
            });
            try (var statement = observer.createStatement();
                    var result = statement.executeQuery("SELECT name FROM tinyboot_demo_users")) {
                assertTrue(result.next());
                assertEquals("committed", result.getString(1));
                assertFalse("The failed transaction must not leave another row", result.next());
            }
        }
    }
}
