package com.homework.productkinds;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import java.lang.annotation.ElementType;

/**
 * Marks a specs record component as <em>required by its kind</em> — per-kind requiredness
 * (D17: "requiredness is per-kind … enforced by the backend (def)").
 *
 * <p>
 * The rules live on the spec record itself — the record is the schema (principle 3) — and
 * {@link SpecValidator} is the single reader: an absent or {@code null} required field is
 * a violation.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER })
public @interface SpecRequired {

}
