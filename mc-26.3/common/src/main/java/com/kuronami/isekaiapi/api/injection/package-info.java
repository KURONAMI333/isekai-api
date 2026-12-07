/**
 * Coexistence-layer declarations for existing dimensions: {@link com.kuronami.isekaiapi.api.injection.WorldgenInjection}
 * variants that add surface rules, wrap noise-router fields, replace biomes,
 * or extend a climate table in a dimension that already exists — gated by
 * {@link com.kuronami.isekaiapi.api.injection.LoadPredicate} and registered
 * through {@link com.kuronami.isekaiapi.api.injection.IsekaiInjections}.
 *
 * <p>With no declarations registered, applying this layer is a no-op and
 * vanilla worldgen is left exactly as loaded.
 * @since 3.2.0
 */
package com.kuronami.isekaiapi.api.injection;
