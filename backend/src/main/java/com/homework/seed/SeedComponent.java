package com.homework.seed;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a class as a first-boot seeding component: a Spring bean that is only created
 * while seeding is explicitly enabled ({@code app.seed.enabled=true}).
 *
 * <p>
 * Per D25 the app launches <b>without</b> seeding — the flag is opt-in; the dev launcher
 * ({@code start.sh}) sets it so the family's dev database still gets the sample accounts
 * and content.
 *
 * <p>
 * The gate is narrowed to the auto-seeding orchestration: only the
 * {@link DataInitializer} boot runner keeps this annotation (that is what "the app
 * launches without seeding" means). The seeders and the flag stamper are plain inert
 * components — created in every environment, invoked only by the boot runner or by the
 * admin's per-seeder surface ({@code SeedService}) — so an admin can run or drop a seeder
 * at runtime without restarting with the flag.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = false)
public @interface SeedComponent {

}
