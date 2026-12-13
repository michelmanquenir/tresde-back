package com.tresde_creation.tienda_tresde.back.dto;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Venta con varios productos (como un carrito): cada línea queda como una venta, todas con el mismo
 * método de pago, canal, cliente, fecha y vendedor. Se guardan todas o ninguna.
 */
public record SaleBatchRequest(
		@NotEmpty(message = "Agrega al menos un producto.")
		@Size(max = 50, message = "Máximo 50 productos por venta.")
		List<@Valid @NotNull Item> items,

		@Size(max = 30, message = "Máximo 30 caracteres.")
		String channel,

		@Size(max = 120, message = "Máximo 120 caracteres.")
		String customer,

		@Size(max = 500, message = "Máximo 500 caracteres.")
		String note,

		/** Fecha de la venta (por defecto, ahora). */
		Instant soldAt,

		/** CASH (efectivo), TRANSFER (transferencia) o CARD (tarjeta). */
		@NotBlank(message = "Elige el método de pago.")
		@Pattern(regexp = "CASH|TRANSFER|CARD", message = "Método de pago no válido.")
		String paymentMethod,

		/** Usuario que hizo la venta (por defecto, quien la registra). Un vendedor siempre se registra a sí mismo. */
		@Size(max = 255, message = "Usuario no válido.")
		String soldBy) {

	public record Item(
			@NotBlank(message = "Elige el producto vendido.")
			String productId,

			@Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Color inválido.")
			String color,

			@NotNull(message = "Indica la cantidad.")
			@Min(value = 1, message = "La cantidad mínima es 1.")
			@Max(value = 10000, message = "Cantidad demasiado grande.")
			Integer quantity,

			@Positive(message = "El precio debe ser mayor a 0.")
			Integer unitPrice) {}

	public SaleRequest toSaleRequest(Item item) {
		return new SaleRequest(item.productId(), item.color(), item.quantity(), item.unitPrice(), channel, customer, note,
				soldAt, paymentMethod, soldBy);
	}
}
