package org.springframework.core.io;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;

/**
 * @author hch
 * @date 2026/9/11
 */
public class UrlResource implements Resource{

	private final URL url;

	public UrlResource(URL url) {
		this.url = url;
	}

	@Override
	public InputStream getInputStream() {
		try {
			URLConnection con = this.url.openConnection();
			return con.getInputStream();
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

}