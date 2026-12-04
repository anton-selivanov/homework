package com.homework.entity;

import jakarta.persistence.*;

/**
 * A media file (image, video, document, …).
 *
 * <p>
 * Ownerless (D27): the reference points the <em>product→media</em> way — the owning
 * product lists the files it uses ({@code product."references"->media}), so one media row
 * may serve several products (M2M), and the file may later live entirely outside the app
 * (D20, the pluggable port). Display order within a product is the order of the product's
 * media list (upload order), so no separate sort-order column is needed.
 */
@Entity
@Table(name = "media")
public class Media {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "url", nullable = false, length = 1000)
	private String url;

	@Column(name = "alt_text", length = 255)
	private String altText;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getUrl() {
		return url;
	}

	public void setUrl(String url) {
		this.url = url;
	}

	public String getAltText() {
		return altText;
	}

	public void setAltText(String altText) {
		this.altText = altText;
	}

}
