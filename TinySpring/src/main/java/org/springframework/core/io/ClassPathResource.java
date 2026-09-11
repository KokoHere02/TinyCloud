package org.springframework.core.io;

import java.io.FileNotFoundException;
import java.io.InputStream;

/**
 * @author hch
 * @date 2026/9/11
 */
public class ClassPathResource implements Resource {

	private String path;

	public ClassPathResource(String path) {
		this.path = path;
	}

	@Override
	public InputStream getInputStream() throws FileNotFoundException {
		InputStream stream = this.getClass().getClassLoader().getResourceAsStream(path);
		if (stream == null) {
			throw new FileNotFoundException(this.path + " cannot be opened because it does not exist");
		}
		return stream;
	}

}