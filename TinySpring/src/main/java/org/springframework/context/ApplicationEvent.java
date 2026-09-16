package org.springframework.context;

import java.util.EventObject;

/**
 * @author hch
 * @date 2026/9/16
 */
public abstract class ApplicationEvent extends EventObject {

	public ApplicationEvent(Object source) { super(source);}
}