package com.homework.service.product;

import com.homework.entity.Product;
import com.homework.repository.ProductRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The read of the response-state products from the {@code product} table: the
 * {@code ["answer"]} rows (one per answered quiz question) and the {@code ["proof"]} rows
 * (one per habit tick). There is no wire-shaped carrier for these kinds yet — the
 * cross-domain search maps the raw rows itself, so this source hands back the products.
 */
@Component
public class AnswerProofSource {

	private final ProductRepository productRepository;

	private final ProductReads reads;

	public AnswerProofSource(ProductRepository productRepository, ProductReads reads) {
		this.productRepository = productRepository;
		this.reads = reads;
	}

	/** The submitted quiz answers (the {@code ["answer"]} product rows). */
	public List<Product> answers() {
		return productRepository.findByKindContaining(reads.kindJson("answer"));
	}

	/** The habit proofs (the {@code ["proof"]} product rows). */
	public List<Product> proofs() {
		return productRepository.findByKindContaining(reads.kindJson("proof"));
	}

}
