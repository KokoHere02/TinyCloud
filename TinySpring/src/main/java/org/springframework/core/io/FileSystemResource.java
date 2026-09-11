package org.springframework.core.io;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * @author hch
 * @date 2026/9/11
 */
public class FileSystemResource implements Resource{

	private final String filePath;

	public FileSystemResource(String filePath) {
		this.filePath = filePath;
	}

	@Override
	public InputStream getInputStream() throws FileNotFoundException {
		try {
			Path path = new File(this.filePath).toPath();
			return Files.newInputStream(path);
		} catch (IOException e) {
			throw new FileNotFoundException(e.getMessage());
		}
	}

}