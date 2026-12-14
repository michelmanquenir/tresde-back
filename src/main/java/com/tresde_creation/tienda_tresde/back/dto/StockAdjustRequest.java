package com.tresde_creation.tienda_tresde.back.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Ajuste manual de stock desde el inventario (solo administrador): fija la cantidad exacta de cada producto.
 * Pensado para reiniciar o corregir la mercadería; el flujo normal sigue siendo entregas y ventas.
 */
public record StockAdjustRequest(
		@NotEmpty(message = "Indica al menos un producto.")
		@Size(max = 2000, message = "Demasiados productos en un ajuste.")
		List<@Valid @NotNull Item> items) {

	public record Item(
			@NotBlank(message = "Falta el producto.") String productId,
			@NotNull(message = "Indica la cantidad.")
			@Min(value = 0, message = "El stock no puede ser negativo.")
			@Max(value = 100000, message = "El stock es demasiado grande.") Integer stock) {}
}
