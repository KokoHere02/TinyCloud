package org.springframework.core.convert.support;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.ClassUtils;

import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.converter.ConvertRegistry;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.converter.ConverterFactory;
import org.springframework.core.convert.converter.GenericConverter;
import org.springframework.core.convert.converter.GenericConverter.ConvertiblePair;

/**
 * @author hch
 * @date 2026/9/10
 */
public class GenericConversionService implements ConversionService, ConvertRegistry {

	private Map<ConvertiblePair, GenericConverter> converters = new HashMap<>();

	@Override
	public boolean canConvert(Class<?> source, Class<?> targetType) {
		GenericConverter converter = getConverter(source, targetType);
		return converter != null;
	}

	private GenericConverter getConverter(Class<?> source, Class<?> targetType) {
		List<Class<?>> sourceCandidates = getHierarchy(source);
		List<Class<?>> targetCandidates = getHierarchy(targetType);
		for (Class<?> sourceCandidate : sourceCandidates) {
			for (Class<?> targetCandidate : targetCandidates) {
				ConvertiblePair convertiblePair = new ConvertiblePair(sourceCandidate, targetCandidate);
				GenericConverter converter = converters.get(convertiblePair);
				if (converter != null) {
					return converter;
				}
			}
		}
		return null;
	}

	private List<Class<?>> getHierarchy(Class<?> source) {
		List<Class<?>> hierarchy = new ArrayList<>();
		source = ClassUtils.primitiveToWrapper(source);
		while (source != null) {
			hierarchy.add(source);
			source = source.getSuperclass();
		}
		return hierarchy;
	}

	@Override
	public <T> T convert(Object source, Class<T> targetType) {
		Class<?> sourceClass = source.getClass();
		sourceClass = ClassUtils.primitiveToWrapper(sourceClass);
		Class<?> conversionTargetType = ClassUtils.primitiveToWrapper(targetType);
		GenericConverter converter = getConverter(sourceClass, conversionTargetType);
		return (T) converter.convert(source, sourceClass, conversionTargetType);
	}

	@Override
	public void addConverter(Converter<?, ?> converter) {
		ConvertiblePair pair = getRequiredTypeInfo(converter);
		ConvertrAdapter adapter = new ConvertrAdapter(pair, (Converter<Object, Object>) converter);
		for (ConvertiblePair type : adapter.getConvertibleTypes()) {
			converters.put(type, adapter);
		}
	}

	@Override
	public void addConvertFactory(ConverterFactory<?, ?> converterFactory) {
		ConvertiblePair convertiblePair = getRequiredTypeInfo(converterFactory);
		ConvertrFactoryAdapter factoryAdapter = new ConvertrFactoryAdapter(convertiblePair, (ConverterFactory<Object, Object>) converterFactory);
		for (ConvertiblePair convertibleType : factoryAdapter.getConvertibleTypes()) {
			converters.put(convertibleType, factoryAdapter);
		}

	}

	@Override
	public void addConverter(GenericConverter genericConverter) {
		for (ConvertiblePair convertibleType : genericConverter.getConvertibleTypes()) {
			converters.put(convertibleType, genericConverter);
		}
	}

	private ConvertiblePair getRequiredTypeInfo(Object object) {
		Class<?> aClass = object.getClass();
		Type[] genericInterfaces = aClass.getGenericInterfaces();
		ParameterizedType parameterizedType = (ParameterizedType) genericInterfaces[0];
		Type[] typeArguments = parameterizedType.getActualTypeArguments();
		Class source = (Class) typeArguments[0];
		Class target = (Class) typeArguments[1];
		return new ConvertiblePair(source, target);
	}

	public final static class ConvertrAdapter implements GenericConverter {

		private final ConvertiblePair typeInfo;

		private final Converter<Object, Object> converter;

		public ConvertrAdapter(ConvertiblePair typeInfo, Converter<Object, Object> converter) {
			this.typeInfo = typeInfo;
			this.converter = converter;
		}

		@Override
		public Set<ConvertiblePair> getConvertibleTypes() {
			return Collections.singleton(typeInfo);
		}

		@Override
		public Object convert(Object source, Class sourceType, Class targetType) {
			return converter.convert(source);
		}
	}

	public final class ConvertrFactoryAdapter implements GenericConverter{

		private final ConvertiblePair typeInfo;

		private final ConverterFactory<Object, Object> convertFactory;

		public ConvertrFactoryAdapter(ConvertiblePair typeInfo, ConverterFactory<Object, Object> convertFactory) {
			this.typeInfo = typeInfo;
			this.convertFactory = convertFactory;
		}

		@Override
		public Set<ConvertiblePair> getConvertibleTypes() {
			return Collections.singleton(typeInfo);
		}

		@Override
		public Object convert(Object source, Class sourceType, Class targetType) {
			return convertFactory.getConverter(targetType).convert(source);
		}

	}

}
