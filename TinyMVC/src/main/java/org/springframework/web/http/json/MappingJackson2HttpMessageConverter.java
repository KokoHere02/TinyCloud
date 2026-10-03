package org.springframework.web.http.json;

import java.io.PushbackInputStream;
import java.lang.reflect.Type;

import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.InvalidDefinitionException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.web.bind.RequestParameterException;
import org.springframework.web.bind.UnsupportedMediaTypeException;
import org.springframework.web.http.HttpMessageConverter;

/**
 * @author hch
 * @date 2026/10/3
 */
public class MappingJackson2HttpMessageConverter implements HttpMessageConverter {

	private final ObjectMapper objectMapper = JsonMapper.builder()
		.findAndAddModules()
		.disable(StreamReadFeature.AUTO_CLOSE_SOURCE)
		.disable(StreamWriteFeature.AUTO_CLOSE_TARGET)
		.build();

	@Override
	public boolean canRead(Type targetType, String contentType) {
		if (targetType == null || contentType == null) {
			return false;
		}
		String mediaType = contentType.split(";", 2)[0].trim();

		return "application/json".equalsIgnoreCase(mediaType);
	}

	@Override
	public Object read(Type targetType, HttpServletRequest request) throws Exception {
		PushbackInputStream input = new PushbackInputStream(
			request.getInputStream(), 1
		);
		int firstByte = input.read();
		if (firstByte == -1) {
			return null;
		}
		input.unread(firstByte);
		if (!canRead(targetType, request.getContentType())) {
			throw new UnsupportedMediaTypeException(
				"Content-Type must be application/json"
			);
		}

		JavaType javaType = objectMapper.getTypeFactory()
			.constructType(targetType);

		try {
			return objectMapper.readValue(input, javaType);
		} catch (InvalidDefinitionException e) {
			// DTO 定义或 Jackson 配置有问题
			throw e;
		} catch (StreamReadException | MismatchedInputException e) {
			// JSON 语法错误，或者输入值与目标类型不匹配
			throw new RequestParameterException(
				"Invalid JSON request body", e
			);
		}
	}

	@Override
	public boolean canWrite(Class<?> valueType, String contentType) {
		if (valueType == null) {
			return false;
		}

		if (contentType != null
			&& !contentType.contains("application/json")) {
			return false;
		}

		return true;
	}

	@Override
	public void write(Object value, HttpServletResponse response) throws Exception {
		response.setContentType("application/json");

		objectMapper.writeValue(
			response.getOutputStream(),
			value
		);
	}

}