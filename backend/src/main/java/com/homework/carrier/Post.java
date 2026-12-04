package com.homework.carrier;

/**
 * A plain post — a content base row ({@link ContentBase}) with no ticket. An errand is a
 * ticket over a base row ({@link Errand}); a plain post is the base row on its own. The
 * plain-post surfaces ({@code PostService} / {@code PostMapper} / the post seeders) work
 * in terms of this type; code dealing with a base row generically (errand / occasion /
 * report / comment bases) uses {@link ContentBase}.
 */
public class Post extends ContentBase {

}
