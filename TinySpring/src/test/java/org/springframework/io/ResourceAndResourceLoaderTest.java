package org.springframework.io;

import java.io.InputStream;

import org.apache.commons.io.IOUtils;
import org.junit.Assert;
import org.junit.Test;

import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;

public class ResourceAndResourceLoaderTest {

	@Test
	public void testResourceLoader() throws Exception {
		DefaultResourceLoader resourceLoader = new DefaultResourceLoader();

		//加载classpath下的资源
		Resource resource = resourceLoader.getResource("classpath:hello.txt");
		InputStream inputStream = resource.getInputStream();
		String content = IOUtils.toString(inputStream);
		System.out.println(content);
		Assert.assertEquals("hello world", content);

		//加载文件系统资源
		resource = resourceLoader.getResource("src/test/resources/hello.txt");
		Assert.assertTrue(resource instanceof FileSystemResource);
		inputStream = resource.getInputStream();
		content = IOUtils.toString(inputStream);
		System.out.println(content);
		Assert.assertEquals("hello world",content);

		//加载url资源
		resource = resourceLoader.getResource("https://www.baidu.com");
		Assert.assertTrue(resource instanceof UrlResource);
		inputStream = resource.getInputStream();
		content = IOUtils.toString(inputStream);
		System.out.println(content);
	}
}