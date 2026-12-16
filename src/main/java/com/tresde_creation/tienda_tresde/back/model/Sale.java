package com.tresde_creation.tienda_tresde.back.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/** Venta registrada a mano por el administrador. */
@Entity
@Table(name = "sales")
public class Sale {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "product_id")
	private String productId;

	@Column(name = "product_name")
	private String productName;

	@Column(name = "category_slug")
	private String category;

	private String color;
	private int quantity;

	@Column(name = "unit_price")
	private int unitPrice;

	@Column(name = "unit_cost")
	private Double unitCost;

	@Column(name = "unit_filament_cost")
	private Double unitFilamentCost;

	@Column(name = "unit_accessories_cost")
	private Double unitAccessoriesCost;

	@Column(name = "reserve_percent")
	private double reservePercent;

	@Column(name = "stock_discounted")
	private boolean stockDiscounted;

	private String channel;
	private String customer;
	private String note;

	/** Cuadratura en la que se cerró (null = pendiente). */
	@Column(name = "closing_id")
	private Long closingId;

	@Column(name = "sold_at")
	private Instant soldAt;

	/** Usuario que registró la venta (null en ventas antiguas). */
	@Column(name = "sold_by")
	private String soldBy;

	@Column(name = "sold_by_name")
	private String soldByName;

	/** CASH, TRANSFER o CARD (null en ventas antiguas). */
	@Column(name = "payment_method")
	private String paymentMethod;

	/** Une las filas de una misma venta con varios productos (null en ventas antiguas). */
	@Column(name = "order_id")
	private String orderId;

	@Column(name = "created_at")
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		createdAt = Instant.now();
		if (soldAt == null) soldAt = createdAt;
	}

	public Long getId() { return id; }
	public String getProductId() { return productId; }
	public void setProductId(String productId) { this.productId = productId; }
	public String getProductName() { return productName; }
	public void setProductName(String productName) { this.productName = productName; }
	public String getCategory() { return category; }
	public void setCategory(String category) { this.category = category; }
	public String getColor() { return color; }
	public void setColor(String color) { this.color = color; }
	public int getQuantity() { return quantity; }
	public void setQuantity(int quantity) { this.quantity = quantity; }
	public int getUnitPrice() { return unitPrice; }
	public void setUnitPrice(int unitPrice) { this.unitPrice = unitPrice; }
	public Long getClosingId() { return closingId; }
	public void setClosingId(Long closingId) { this.closingId = closingId; }
	public Double getUnitCost() { return unitCost; }
	public void setUnitCost(Double unitCost) { this.unitCost = unitCost; }
	public Double getUnitFilamentCost() { return unitFilamentCost; }
	public Double getUnitAccessoriesCost() { return unitAccessoriesCost; }

	/** Guarda el costo unitario y su desglose (null = el producto no tenía costos). */
	public void setCost(SaleCost c) {
		this.unitCost = c == null ? null : c.total();
		this.unitFilamentCost = c == null ? null : c.filament();
		this.unitAccessoriesCost = c == null ? null : c.accessories();
	}
	public double getReservePercent() { return reservePercent; }
	public void setReservePercent(double reservePercent) { this.reservePercent = reservePercent; }
	public boolean isStockDiscounted() { return stockDiscounted; }
	public void setStockDiscounted(boolean stockDiscounted) { this.stockDiscounted = stockDiscounted; }
	public String getChannel() { return channel; }
	public void setChannel(String channel) { this.channel = channel; }
	public String getCustomer() { return customer; }
	public void setCustomer(String customer) { this.customer = customer; }
	public String getNote() { return note; }
	public void setNote(String note) { this.note = note; }
	public Instant getSoldAt() { return soldAt; }
	public void setSoldAt(Instant soldAt) { this.soldAt = soldAt; }
	public Instant getCreatedAt() { return createdAt; }
	public String getSoldBy() { return soldBy; }
	public String getSoldByName() { return soldByName; }
	public String getPaymentMethod() { return paymentMethod; }
	public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
	public String getOrderId() { return orderId; }
	public void setOrderId(String orderId) { this.orderId = orderId; }

	public void setSoldBy(User user) {
		this.soldBy = user == null ? null : user.getUsername();
		this.soldByName = user == null ? null : user.getName();
	}
}
