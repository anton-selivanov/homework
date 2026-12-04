package com.homework.carrier;

/**
 * A SIMPLE errand's checklist item — the wire-shaped carrier the 5-table read and write
 * paths materialize: its id (the product UUID the wire navigates by), its owning errand
 * id, its checklist order, text and weight.
 *
 * <p>
 * The checklist row lives as a {@code ["task"]} product. This class survives purely as
 * the wire materializer the enricher maps to {@code ErrandTaskResponse} — a plain POJO,
 * not a JPA entity. Its per-task state (the {@code done} flag and the optional proof post
 * id) is the record model's {@link com.homework.service.errand.TaskState} array, not this
 * row.
 */
public class ErrandTask {

	private java.util.UUID id;

	private java.util.UUID errandId;

	private Integer orderNumber;

	private String text;

	private Integer weight;

	public java.util.UUID getId() {
		return id;
	}

	public void setId(java.util.UUID id) {
		this.id = id;
	}

	public java.util.UUID getErrandId() {
		return errandId;
	}

	public void setErrandId(java.util.UUID errandId) {
		this.errandId = errandId;
	}

	public Integer getOrderNumber() {
		return orderNumber;
	}

	public void setOrderNumber(Integer orderNumber) {
		this.orderNumber = orderNumber;
	}

	public String getText() {
		return text;
	}

	public void setText(String text) {
		this.text = text;
	}

	public Integer getWeight() {
		return weight;
	}

	public void setWeight(Integer weight) {
		this.weight = weight;
	}

}
