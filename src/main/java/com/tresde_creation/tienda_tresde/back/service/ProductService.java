package com.tresde_creation.tienda_tresde.back.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tresde_creation.tienda_tresde.back.dto.ImportProductRequest;
import com.tresde_creation.tienda_tresde.back.dto.ProductCost;
import com.tresde_creation.tienda_tresde.back.dto.ProductRequest;
import com.tresde_creation.tienda_tresde.back.dto.ProductResponse;
import com.tresde_creation.tienda_tresde.back.dto.StockAdjustRequest;
import com.tresde_creation.tienda_tresde.back.dto.AccessoryUse;
import com.tresde_creation.tienda_tresde.back.model.Product;
import com.tresde_creation.tienda_tresde.back.model.ProductAccessory;
import com.tresde_creation.tienda_tresde.back.repository.AccessoryRepository;
import com.tresde_creation.tienda_tresde.back.repository.CategoryRepository;
import com.tresde_creation.tienda_tresde.back.repository.ProductRepository;
import com.tresde_creation.tienda_tresde.back.utils.ApiException;
import com.tresde_creation.tienda_tresde.back.utils.ImageUrls;
import com.tresde_creation.tienda_tresde.back.utils.Slugs;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

@Service
public class ProductService {

	private final ProductRepository products;
	private final CategoryRepository categories;
	private final ImageService images;
	private final Validator validator;
	private final AccessoryRepository accessoryRepo;

	public ProductService(ProductRepository products, CategoryRepository categories, ImageService images,
			Validator validator, AccessoryRepository accessoryRepo) {
		this.products = products;
		this.categories = categories;
		this.images = images;
		this.validator = validator;
		this.accessoryRepo = accessoryRepo;
	}

	// ── Lectura ──

	@Transactional(readOnly = true)
	public List<ProductResponse> listVisible(String category, String query) {
		String q = query == null ? "" : query.trim().toLowerCase();
		return products.findVisibleNewestFirst().stream()
				.filter(p -> category == null || category.isBlank() || p.getCategories().contains(category))
				.filter(p -> q.isEmpty()
						|| p.getName().toLowerCase().contains(q)
						|| p.getDescription().toLowerCase().contains(q))
				.map(this::toPublicResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public ProductResponse getVisible(String id) {
		return products.findByIdAndHiddenFalse(id).map(this::toPublicResponse)
				.orElseThrow(() -> ApiException.notFound("Producto no encontrado."));
	}

	@Transactional(readOnly = true)
	public List<ProductResponse> listAll() {
		Map<Long, Integer> costs = accessoryCosts();
		return products.findAllNewestFirst().stream().map(p -> toResponse(p, costs)).toList();
	}

	@Transactional(readOnly = true)
	public ProductResponse get(String id) {
		return toResponse(find(id));
	}

	// ── Escritura (panel) ──

	@Transactional
	public ProductResponse create(ProductRequest req) {
		Product product = new Product(uniqueId(req.name()));
		apply(product, req);
		return toResponse(products.save(product));
	}

	@Transactional
	public ProductResponse update(String id, ProductRequest req) {
		Product product = find(id);
		List<String> before = List.copyOf(product.getImages());
		apply(product, req);
		deleteUnusedImages(before, product.getImages(), id);
		return toResponse(product);
	}

	@Transactional
	public ProductResponse setHidden(String id, boolean hidden) {
		Product product = find(id);
		product.setHidden(hidden);
		return toResponse(product);
	}

	@Transactional
	public void delete(String id) {
		Product product = find(id);
		List<String> before = List.copyOf(product.getImages());
		products.delete(product);
		deleteUnusedImages(before, List.of(), id);
	}

	/**
	 * Fija el stock exacto de varios productos (ajuste o reinicio de mercadería desde el inventario).
	 * Todo o nada: si un producto no existe no se cambia ninguno.
	 */
	@Transactional
	public List<ProductResponse> adjustStock(StockAdjustRequest request) {
		Map<String, Integer> wanted = new LinkedHashMap<>();
		for (StockAdjustRequest.Item item : request.items()) {
			if (wanted.put(item.productId(), item.stock()) != null)
				throw ApiException.badRequest("El producto \"" + item.productId() + "\" viene repetido.");
		}
		List<Product> found = products.findAllById(wanted.keySet());
		if (found.size() != wanted.size()) {
			Set<String> existing = new HashSet<>();
			found.forEach(p -> existing.add(p.getId()));
			String missing = wanted.keySet().stream().filter(id -> !existing.contains(id)).findFirst().orElse("");
			throw ApiException.notFound("Producto no encontrado: " + missing);
		}
		found.forEach(p -> p.setStock(wanted.get(p.getId())));
		return found.stream().map(this::toResponse).toList();
	}

	/** Reemplaza todo el catálogo (para importar un respaldo JSON exportado desde el panel). */
	@Transactional
	public List<ProductResponse> replaceAll(List<ImportProductRequest> items) {
		if (items == null || items.isEmpty()) throw ApiException.badRequest("El archivo no contiene productos.");
		validateImport(items);

		List<Product> current = products.findAll();
		Set<String> oldImages = new HashSet<>();
		current.forEach(p -> oldImages.addAll(p.getImages()));
		products.deleteAll(current);
		products.flush();

		Set<String> usedIds = new HashSet<>();
		List<Product> saved = new ArrayList<>();
		for (ImportProductRequest item : items) {
			String base = Slugs.slugify(item.id() != null && !item.id().isBlank() ? item.id() : item.name());
			String id = base;
			for (int n = 2; usedIds.contains(id); n++) id = base + "-" + n;
			usedIds.add(id);
			Product product = new Product(id);
			product.setRating(item.rating());
			apply(product, item.toProductRequest());
			product.setStock(item.stock() == null ? 0 : item.stock()); // restaurar un respaldo conserva su stock
			saved.add(products.save(product));
		}

		Set<String> newImages = new HashSet<>();
		saved.forEach(p -> newImages.addAll(p.getImages()));
		oldImages.stream().filter(url -> !newImages.contains(url)).forEach(images::deleteByUrl);
		return saved.stream().map(this::toResponse).toList();
	}

	// ── Internos ──

	private void validateImport(List<ImportProductRequest> items) {
		for (int i = 0; i < items.size(); i++) {
			ImportProductRequest item = items.get(i);
			Set<ConstraintViolation<ProductRequest>> violations = validator.validate(item.toProductRequest());
			if (!violations.isEmpty()) {
				ConstraintViolation<ProductRequest> v = violations.iterator().next();
				String label = item.name() != null ? "\"" + item.name() + "\"" : "#" + (i + 1);
				throw ApiException.badRequest("Producto " + label + ": " + v.getPropertyPath() + " - " + v.getMessage());
			}
		}
	}

	private Product find(String id) {
		return products.findById(id).orElseThrow(() -> ApiException.notFound("Producto no encontrado."));
	}

	private void apply(Product p, ProductRequest req) {
		List<String> cats = categoriesOf(req);
		if (req.oldPrice() != null && req.oldPrice() <= req.price()) {
			throw ApiException.badRequest("El precio anterior debe ser mayor al precio actual.");
		}
		p.setName(req.name().trim());
		p.setCategories(cats);
		p.setPrice(req.price());
		p.setOldPrice(req.oldPrice());
		p.setDescription(req.description().trim());
		p.setMaterial(req.material());
		p.setHeightCm(req.heightCm());
		p.setPrintHours(req.printHours());
		p.setColors(req.colors().stream().map(String::toLowerCase).toList());
		p.setImages(req.images() == null ? List.of() : req.images().stream().map(images::normalizeUrl).toList());
		p.setNew(Boolean.TRUE.equals(req.isNew()));
		p.setBestSeller(Boolean.TRUE.equals(req.bestSeller()));
		p.setHidden(Boolean.TRUE.equals(req.hidden()));
		// El stock no se toca aquí: solo cambia con entregas aceptadas y ventas (un producto nuevo parte en 0)
		ProductCost cost = req.cost();
		p.setGrams(cost == null ? null : cost.grams());
		p.setBatchHours(cost == null ? null : cost.batchHours());
		p.setBatchPieces(cost == null ? null : cost.batchPieces());
		p.setAccessories(accessoriesOf(cost));
	}

	/** Categorías elegidas (sin repetir, en el orden recibido); valida que existan. */
	private List<String> categoriesOf(ProductRequest req) {
		List<String> raw = req.categories() != null && !req.categories().isEmpty() ? req.categories()
				: req.category() == null ? List.of() : List.of(req.category());
		List<String> cats = raw.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList();
		if (cats.isEmpty()) {
			String msg = "Elige al menos una categoría.";
			throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, msg, Map.of("categories", msg));
		}
		for (String slug : cats) {
			if (!categories.existsById(slug)) throw ApiException.badRequest("La categoría \"" + slug + "\" no existe.");
		}
		return cats;
	}

	/** Borra las fotos subidas que dejaron de usarse (y que ningún otro producto usa). */
	private void deleteUnusedImages(List<String> before, List<String> after, String productId) {
		for (String url : before) {
			if (after.contains(url) || products.isImageUsedByOther(url, productId)) continue;
			images.deleteByUrl(url);
		}
	}

	private String uniqueId(String name) {
		String base = Slugs.slugify(name);
		String id = base;
		for (int n = 2; products.existsById(id); n++) id = base + "-" + n;
		return id;
	}

	/** Para el panel: incluye los datos de costo. */
	private ProductResponse toResponse(Product p) {
		return toResponse(p, accessoryCosts());
	}

	private ProductResponse toResponse(Product p, Map<Long, Integer> accessoryCosts) {
		List<AccessoryUse> uses = p.getAccessories().stream()
				.map(a -> new AccessoryUse(a.getAccessoryId(), a.getQuantity())).toList();
		return toResponse(p, new ProductCost(p.getGrams(), p.getBatchHours(), p.getBatchPieces(), uses,
				AccessoryService.costOf(p, accessoryCosts)));
	}

	/** Para la tienda: sin datos de costo (el campo "cost" no aparece en el JSON). */
	private ProductResponse toPublicResponse(Product p) {
		return toResponse(p, (ProductCost) null);
	}

	private ProductResponse toResponse(Product p, ProductCost cost) {
		return new ProductResponse(
				p.getId(), p.getName(), p.getCategory(), p.getCategories(), p.getPrice(), p.getOldPrice(), p.getDescription(),
				p.getMaterial(), List.copyOf(p.getColors()),
				p.getImages().stream().map(ImageUrls::absolute).toList(),
				p.getHeightCm(), p.isNew(), p.isBestSeller(), p.isHidden(), p.getRating(), p.getPrintHours(), p.getStock(),
				p.getCreatedAt(), p.getUpdatedAt(), cost);
	}

	/** Accesorios del formulario: valida que existan y junta los repetidos sumando la cantidad. */
	private List<ProductAccessory> accessoriesOf(ProductCost cost) {
		if (cost == null || cost.accessories() == null) return List.of();
		Map<Long, Integer> merged = new LinkedHashMap<>();
		for (AccessoryUse use : cost.accessories()) {
			if (!accessoryRepo.existsById(use.accessoryId())) {
				throw ApiException.badRequest("El accesorio #" + use.accessoryId() + " no existe.");
			}
			merged.merge(use.accessoryId(), use.quantity(), Integer::sum);
		}
		return merged.entrySet().stream().map(e -> new ProductAccessory(e.getKey(), e.getValue())).toList();
	}

	private Map<Long, Integer> accessoryCosts() {
		Map<Long, Integer> map = new java.util.HashMap<>();
		accessoryRepo.findAll().forEach(a -> map.put(a.getId(), a.getCost()));
		return map;
	}
}
