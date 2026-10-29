package org.springframework.context.event;

import org.junit.Test;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;

import static org.junit.Assert.*;

public class SimpleApplicationEventMulticasterTest {

    private final SimpleApplicationEventMulticaster multicaster =
        new SimpleApplicationEventMulticaster();

    @Test public void resolvesListenerWhenAnotherInterfaceComesFirst() {
        OrderedListener listener = new OrderedListener();
        multicaster.addApplicationListener(listener);
        multicaster.multicastEvent(new OtherEvent());
        assertEquals(0, listener.calls);
        multicaster.multicastEvent(new TestEvent());
        assertEquals(1, listener.calls);
    }

    @Test public void resolvesListenerInheritedFromConcreteParent() {
        ChildListener listener = new ChildListener();
        multicaster.addApplicationListener(listener);
        multicaster.multicastEvent(new TestEvent());
        multicaster.multicastEvent(new OtherEvent());
        assertEquals(1, listener.calls);
    }

    @Test public void resolvesTypeVariableThroughGenericSuperclass() {
        TypedListener listener = new TypedListener();
        multicaster.addApplicationListener(listener);
        multicaster.multicastEvent(new TestEvent());
        multicaster.multicastEvent(new OtherEvent());
        assertEquals(1, listener.calls);
    }

    @Test public void resolvesTypeVariableThroughSubinterface() {
        InterfaceListener listener = new InterfaceListener();
        multicaster.addApplicationListener(listener);
        multicaster.multicastEvent(new TestEvent());
        multicaster.multicastEvent(new OtherEvent());
        assertEquals(1, listener.calls);
    }

    @Test public void parentEventListenerAlsoReceivesChildEvents() {
        ParentEventListener listener = new ParentEventListener();
        multicaster.addApplicationListener(listener);
        multicaster.multicastEvent(new TestEvent());
        multicaster.multicastEvent(new ChildEvent());
        multicaster.multicastEvent(new OtherEvent());
        assertEquals(2, listener.calls);
    }

    @Test public void unresolvedGenericTypeReportsListenerClass() {
        GenericListener<TestEvent> listener = new GenericListener<>();
        multicaster.addApplicationListener(listener);
        BeansException failure = assertThrows(BeansException.class,
            () -> multicaster.multicastEvent(new TestEvent()));
        assertTrue(failure.getMessage().contains(GenericListener.class.getName()));
        assertTrue(failure.getMessage().contains("concrete ApplicationListener event type"));
    }

    public static class TestEvent extends ApplicationEvent {
        public TestEvent() { super("test"); }
    }
    public static class ChildEvent extends TestEvent {}
    public static class OtherEvent extends ApplicationEvent {
        public OtherEvent() { super("other"); }
    }

    public static class OrderedListener implements Ordered, ApplicationListener<TestEvent> {
        int calls;
        @Override public int getOrder() { return 0; }
        @Override public void onApplicationEvent(TestEvent event) { calls++; }
    }

    public static class ParentEventListener implements ApplicationListener<TestEvent> {
        int calls;
        @Override public void onApplicationEvent(TestEvent event) { calls++; }
    }
    public static class ChildListener extends ParentEventListener {}

    public static class GenericListener<E extends ApplicationEvent> implements ApplicationListener<E> {
        int calls;
        @Override public void onApplicationEvent(E event) { calls++; }
    }
    public static class TypedListener extends GenericListener<TestEvent> {}

    public interface SpecificListener<E extends ApplicationEvent> extends ApplicationListener<E> {}
    public static class InterfaceListener implements SpecificListener<TestEvent> {
        int calls;
        @Override public void onApplicationEvent(TestEvent event) { calls++; }
    }
}
