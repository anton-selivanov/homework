package com.homework.config;

import com.homework.productkinds.ProductTypeRegistry;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/**
 * Boots the product-kinds registry at application start: registers every kind introduced
 * so far so the kind registry is populated in the running app — the product read API's
 * kind-filter validation ({@code ProductService}) and the write-path validators rely on
 * it.
 *
 * <p>
 * {@link ProductTypeRegistry#boot()} is idempotent (register-if-absent), so calling it on
 * every boot is safe; it runs after all singletons are created, before any request can
 * arrive.
 */
@Component
public class ProductKindsBootstrap implements SmartInitializingSingleton {

	@Override
	public void afterSingletonsInstantiated() {
		ProductTypeRegistry.boot();
	}

}
