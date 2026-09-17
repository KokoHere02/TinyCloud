package org.springframework.core.io;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.apache.commons.io.IOUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;

import static org.junit.Assert.*;

public class ResourceLoaderTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private final DefaultResourceLoader resourceLoader = new DefaultResourceLoader();

    @Test
    public void testResourceLoader() throws Exception {
        Resource resource = resourceLoader.getResource("classpath:core/io/hello.txt");
        assertTrue(resource instanceof ClassPathResource);
        assertEquals("hello world", read(resource));
    }

    @Test
    public void shouldLoadFileSystemResource() throws Exception {
        File file = createResourceFile();
        Resource resource = resourceLoader.getResource(file.getAbsolutePath());
        assertTrue(resource instanceof FileSystemResource);
        assertEquals("hello world", read(resource));
    }

    @Test
    public void shouldLoadUrlResourceWithoutExternalNetwork() throws Exception {
        File file = createResourceFile();
        Resource resource = resourceLoader.getResource(file.toURI().toURL().toExternalForm());
        assertTrue(resource instanceof UrlResource);
        assertEquals("hello world", read(resource));
    }

    @Test
    public void shouldRecognizeHttpsResource() {
        Resource resource = resourceLoader.getResource("https://example.com/hello.txt");
        assertTrue(resource instanceof UrlResource);
    }

    @Test
    public void shouldReportMissingClasspathResource() {
        Resource resource = resourceLoader.getResource("classpath:missing-resource-for-test.txt");
        FileNotFoundException exception = assertThrows(FileNotFoundException.class,
                () -> read(resource));
        assertTrue(exception.getMessage().contains("missing-resource-for-test.txt"));
    }

    @Test
    public void shouldReportMissingFileSystemResource() {
        File missing = new File(temporaryFolder.getRoot(), "missing.txt");
        Resource resource = resourceLoader.getResource(missing.getAbsolutePath());
        assertThrows(FileNotFoundException.class, () -> read(resource));
    }

    private File createResourceFile() throws Exception {
        File file = temporaryFolder.newFile("hello world.txt");
        Files.write(file.toPath(), "hello world".getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private String read(Resource resource) throws Exception {
        try (InputStream inputStream = resource.getInputStream()) {
            return IOUtils.toString(inputStream, StandardCharsets.UTF_8);
        }
    }
}
