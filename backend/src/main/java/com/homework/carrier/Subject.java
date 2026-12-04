package com.homework.carrier;

/**
 * The subject carrier — a plain data carrier (product-primary): it is materialized by
 * {@code ProductSource.subjects()} from the product row (name/description the columns,
 * {@code color} / {@code order} / {@code parent} the product-kinds registry
 * {@code specs}).
 */
public class Subject {

	private java.util.UUID id;

	private String name;

	private String description;

	private String color;

	private Integer orderNumber;

	/**
	 * Parent subject flag: parent subjects (and the posts / occasions / errands / quiz
	 * pools filed under them) are invisible to kids — every user without the parent flag
	 * on their account.
	 */
	private Boolean parent = false;

	public java.util.UUID getId() {
		return id;
	}

	public void setId(java.util.UUID id) {
		this.id = id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public String getColor() {
		return color;
	}

	public void setColor(String color) {
		this.color = color;
	}

	public Integer getOrderNumber() {
		return orderNumber;
	}

	public void setOrderNumber(Integer orderNumber) {
		this.orderNumber = orderNumber;
	}

	public Boolean getParent() {
		return parent;
	}

	public void setParent(Boolean parent) {
		this.parent = parent;
	}

}
