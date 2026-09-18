package org.springframework.aop;

public class HelloService {
	public String sayHello() {
		System.out.println("hello");
		return "hello";
	}
}