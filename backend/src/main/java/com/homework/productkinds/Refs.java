package com.homework.productkinds;

/**
 * The allowed thing-edges on an object's {@code references} list: person-edges are typed,
 * thing-edges are data (D9).
 *
 * @param media whether the object may reference media files (product→media)
 * @param links whether the object may reference external/inline links
 */
public record Refs(boolean media, boolean links) {

	/** No thing-edges allowed. */
	public static Refs noEdges() {
		return new Refs(false, false);
	}

	/** Media references only (product→media, D27). */
	public static Refs mediaOnly() {
		return new Refs(true, false);
	}

	/** Link references only (e.g. the subject→subject hierarchy edge). */
	public static Refs linksOnly() {
		return new Refs(false, true);
	}

	/** Media references plus links. */
	public static Refs mediaAndLinks() {
		return new Refs(true, true);
	}
}
