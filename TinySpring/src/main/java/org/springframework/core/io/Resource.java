package org.springframework.core.io;

import java.io.FileNotFoundException;
import java.io.InputStream;

/**
 * @author hch
 * @date 2026/9/11
 */
public interface Resource {

	InputStream getInputStream() throws FileNotFoundException;
}
