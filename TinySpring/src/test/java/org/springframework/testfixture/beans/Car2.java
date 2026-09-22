package org.springframework.testfixture.beans;

import java.time.LocalDate;

/**
 * @author hch
 * @date 2026/9/22
 */
public class Car2 {

	private int price;

	private LocalDate produceDate;

	public Car2() {
	}

	public int getPrice() {
		return price;
	}

	public void setPrice(int price) {
		this.price = price;
	}

	public LocalDate getProduceDate() {
		return produceDate;
	}

	public void setProduceDate(LocalDate produceDate) {
		this.produceDate = produceDate;
	}

}